package m.co.rh.id.a_personal_stuff.app;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Window;
import android.view.WindowManager;

import androidx.activity.BackEventCompat;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.color.DynamicColors;

import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.base.R;
import m.co.rh.id.a_personal_stuff.base.provider.RxProviderModule;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavBackEvent;
import m.co.rh.id.anavigator.component.NavOnRouteChangedListener;
import m.co.rh.id.aprovider.Provider;

public class MainActivity extends AppCompatActivity {

    private Provider mProvider;
    private RxDisposer mRxDisposer;
    private SettingsSharedPreferences mSettingsSharedPreferences;
    private AppNotificationHandler mAppNotificationHandler;
    private BehaviorSubject<Boolean> mRebuildUi;
    private INavigator mNavigator;
    private NavOnRouteChangedListener mRouteChangedListener;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        // Edge-to-edge on every supported API (mirrors the a-jarwis pattern):
        // the window stops auto-fitting the system bars and insets are
        // consumed at the content root below, so NO view deeper in the
        // hierarchy — including appcompat's decor-level selection
        // contextual action bar — ever receives raw insets that would pad
        // and crush it (the api36 half-cut CAB root cause).
        EdgeToEdge.enable(this);
        mProvider = Provider.createProvider(this, new RxProviderModule());
        mRxDisposer = mProvider.get(RxDisposer.class);
        mSettingsSharedPreferences = BaseApplication.of(this).getProvider()
                .get(SettingsSharedPreferences.class);
        mAppNotificationHandler = BaseApplication.of(this).getProvider()
                .get(AppNotificationHandler.class);
        mRebuildUi = BehaviorSubject.create();
        // apply Material You dynamic colors before super.onCreate installs
        // the theme; gated on both the user setting and device support
        if (mSettingsSharedPreferences.isDynamicColorsEnabled()
                && DynamicColors.isDynamicColorAvailable()) {
            getTheme().applyStyle(R.style.Theme_Apersonalstuff_Overlay_DynamicColors, true);
        }
        // rebuild UI is expensive and error prone, avoid spam rebuild (especially due to day and night mode)
        mRxDisposer
                .add("onCreate_rebuildUI", mRebuildUi.debounce(100, TimeUnit.MILLISECONDS)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(aBoolean -> {
                            if (aBoolean) {
                                applyStatusBarIconAppearance();
                                // mirrors the onCreate applyStyle gate: the overrides are
                                // skipped only when dynamic colors are actually active
                                boolean dynamicColorsActive = mSettingsSharedPreferences.isDynamicColorsEnabled()
                                        && DynamicColors.isDynamicColorAvailable();
                                if (dynamicColorsActive) {
                                    // the activity handles uiMode config changes without recreation,
                                    // so re-apply the overlay to re-resolve its DayNight variant
                                    // (light/dark) for the new configuration before views rebuild
                                    getTheme().applyStyle(R.style.Theme_Apersonalstuff_Overlay_DynamicColors, true);
                                    // the window background drawable was instantiated under the previous
                                    // configuration and is never re-created by applyStyle, so re-resolve
                                    // it explicitly (the legacy branch below does the same via daynight_*)
                                    TypedValue windowBackground = new TypedValue();
                                    getTheme().resolveAttribute(android.R.attr.windowBackground, windowBackground, true);
                                    if (windowBackground.type >= TypedValue.TYPE_FIRST_COLOR_INT
                                            && windowBackground.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                                        getWindow().setBackgroundDrawable(new ColorDrawable(windowBackground.data));
                                    } else if (windowBackground.resourceId != 0) {
                                        getWindow().setBackgroundDrawableResource(windowBackground.resourceId);
                                    }
                                } else {
                                    // Switching to night mode didn't update window background for some reason?
                                    // seemed to occur on android 8 and below
                                    getWindow().setBackgroundDrawableResource(R.color.daynight_white_black);
                                    getWindow().setStatusBarColor(ContextCompat.getColor(this, R.color.daynight_status_bar_color));
                                }
                                BaseApplication.of(this).getNavigator(this).reBuildAllRoute();
                                // reBuildAllRoute re-installs the activity content view while the
                                // activity is running; the new hierarchy misses the initial inset
                                // dispatch, so request one explicitly or content lays out under the
                                // transparent status bar on Android 15+ (enforced edge-to-edge)
                                getWindow().getDecorView().requestApplyInsets();
                            }
                        })
                );
        mRxDisposer.add("onCreate_onSelectedThemeChanged",
                mSettingsSharedPreferences.getSelectedThemeFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(AppCompatDelegate::setDefaultNightMode));

        // the navigator is built synchronously in NavigatorProvider's
        // constructor, so it is non-null here (still before super.onCreate,
        // matching the provider resolution above)
        mNavigator = BaseApplication.of(this).getNavigator(this);
        // Predictive-back wiring: ONE callback registered once for the whole
        // activity lifetime (the dispatcher removes it on destroy). The
        // gesture commit (or legacy button press) rides the legacy
        // navigator.onBackPressed() - no separate commit path - while the
        // progress/cancel events are forwarded so pages can animate the
        // gesture. Requires the manifest opt-in
        // android:enableOnBackInvokedCallback="true" (API 33+).
        final OnBackPressedCallback callback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // pops the route or forwards to the current page's
                // NavOnBackPressed
                mNavigator.onBackPressed();
            }

            @Override
            public void handleOnBackStarted(@NonNull BackEventCompat backEvent) {
                mNavigator.onBackStarted(toNavBackEvent(backEvent));
            }

            @Override
            public void handleOnBackProgressed(@NonNull BackEventCompat backEvent) {
                mNavigator.onBackProgressed(toNavBackEvent(backEvent));
            }

            @Override
            public void handleOnBackCancelled() {
                mNavigator.onBackCancelled();
            }

            // NOTE: gesture-event forwarding is safe on all supported
            // a-navigator versions: v0.0.76+ contains the fix (lazy
            // speculative-pop arming). Background: Android 16 (API 36)
            // dispatches synthetic predictive-back gesture events for plain
            // button/keycode back presses; forwarding them arms the
            // navigator's speculative-pop path whose commit animation used to
            // freeze the popped view over the revealed page
            // (fixed in a-navigator v0.0.76).
        };
        getOnBackPressedDispatcher().addCallback(this, callback);
        // the single enabled-state sync point: fires on every push/pop AND
        // once after a saved-state restore (previous == null, the navigator
        // announces restores); the immediate sync below covers the initial
        // window before that restore announcement arrives
        mRouteChangedListener = (previous, current) ->
                callback.setEnabled(mNavigator.shouldInterceptBack());
        mNavigator.addOnRouteChangedListener(mRouteChangedListener);
        callback.setEnabled(mNavigator.shouldInterceptBack());
        mAppNotificationHandler.processNotification(getIntent());
        super.onCreate(savedInstanceState);
        applyStatusBarIconAppearance();
        // EdgeToEdge.enable repaints the system bars with transparent
        // scrims on every API; on pre-35 windows those colors still render,
        // so restore the theme's opaque bars to keep them looking exactly
        // like the pre-edge-to-edge builds. API 35+ enforces edge-to-edge
        // and ignores both setters, so that path skips the restore.
        if (Build.VERSION.SDK_INT < 35) {
            // restores the themed status strip on 21-22: EdgeToEdgeApi21 sets
            // FLAG_TRANSLUCENT_STATUS, which overrides statusBarColor there
            // (23+ renders statusBarColor natively)
            if (Build.VERSION.SDK_INT < 23) {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            }
            TypedValue systemBarColor = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.statusBarColor,
                    systemBarColor, true)
                    && systemBarColor.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && systemBarColor.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                getWindow().setStatusBarColor(systemBarColor.data);
            }
            if (getTheme().resolveAttribute(android.R.attr.navigationBarColor,
                    systemBarColor, true)
                    && systemBarColor.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && systemBarColor.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                getWindow().setNavigationBarColor(systemBarColor.data);
            }
        }
        // Single inset consumption point: pad the content root by the
        // system-bar insets and CONSUME them, so no page view (nor the
        // appcompat selection action bar) ever applies its own inset
        // padding. Applies on every re-dispatch (rotation, fold).
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(android.R.id.content), (contentView, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            contentView.setPadding(systemBars.left, systemBars.top,
                    systemBars.right, systemBars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        mAppNotificationHandler.processNotification(intent);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // this is required to let navigator handle onActivityResult
        BaseApplication.of(this).getNavigator(this).onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        BaseApplication.of(this).getNavigator(this).onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // using AppCompatDelegate.setDefaultNightMode trigger this method
        // but not triggering Application.onConfigurationChanged
        mRebuildUi.onNext(true);
    }

    private void applyStatusBarIconAppearance() {
        // theme attrs like windowLightStatusBar are only read when the decor
        // view is first created; the activity switches day/night without
        // recreation, so re-assert the icon appearance for the new mode
        boolean isLightMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        Window window = getWindow();
        WindowCompat.getInsetsController(window, window.getDecorView())
                .setAppearanceLightStatusBars(isLightMode);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // load-bearing leak guard: the navigator is application-scoped
        // (registered in NavigatorProvider) and outlives this activity, so
        // the route-changed listener must not retain it. Removed BEFORE the
        // provider disposal below.
        if (mRouteChangedListener != null) {
            mNavigator.removeOnRouteChangedListener(mRouteChangedListener);
            mRouteChangedListener = null;
        }
        mProvider.dispose();
        mProvider = null;
        mRebuildUi.onComplete();
        mRebuildUi = null;
    }

    private static NavBackEvent toNavBackEvent(BackEventCompat backEvent) {
        return new NavBackEvent(
                backEvent.getTouchX(),
                backEvent.getTouchY(),
                backEvent.getProgress());
    }
}