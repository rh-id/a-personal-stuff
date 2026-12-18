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
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.provider.RxProviderModule;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavBackEvent;
import m.co.rh.id.anavigator.component.NavOnRouteChangedListener;
import m.co.rh.id.aprovider.Provider;

public class MainActivity extends AppCompatActivity {

    private Provider mProvider;
    private RxDisposer mRxDisposer;
    private SettingsSharedPreferences mSettingsSharedPreferences;
    private AppNotificationHandler mAppNotificationHandler;
    private AppLockManager mAppLockManager;
    private BehaviorSubject<Boolean> mRebuildUi;
    private INavigator mNavigator;
    private NavOnRouteChangedListener mRouteChangedListener;
    private NavOnRouteChangedListener mLockGateListener;
    // guards the lock-gate listener against firing after the onDestroy
    // cleanup removed it from the navigator
    private boolean mDestroyed;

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
        mAppLockManager = BaseApplication.of(this).getProvider()
                .get(AppLockManager.class);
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
        // Lock gate, entry point 2 of 3 — the SNAPSHOT-RESTORE engagement
        // (HomePage.initState handles the cold start, onResume handles the
        // background/screen-off return). The navigator announces a saved-state
        // restore exactly once through the route-changed listeners with
        // previous == null; any relaunch with a surviving route stack
        // (process death, force-stop, recents swipe-away) lands HERE: the
        // lock page is pushed OVER the restored stack and popped back onto
        // it after a successful authentication. Restored HomePage instances
        // skip initState, so this listener — and not the page — owns this
        // path. shouldEngageLock() consults the device-unlock grace so a
        // relaunch right after unlocking the phone skips the prompt.
        mLockGateListener = (previous, current) -> {
            if (mDestroyed) {
                return;
            }
            // RESTORE-announcement-only: previous == null announces either a
            // saved-state restore or the very first initial-route push. The
            // initial push lands on SPLASH — the lock must never be pushed
            // over the splash (SplashPage's delayed replace() swaps the TOP
            // route and would discard it); HomePage.initState owns the
            // cold-start engagement instead. Later route changes are
            // deliberately NOT re-judged here: every engagement point
            // (HomePage.initState, the onResume return path) already
            // consulted the device-unlock grace BEFORE pushing, so
            // re-judging their route changes here would only duplicate the
            // decision and re-enter this listener mid-push.
            String currentRouteName = current == null ? null : current.getRouteName();
            if (previous != null || Routes.SPLASH_PAGE.equals(currentRouteName)) {
                return;
            }
            AppLockManager appLockManager = mAppLockManager;
            if (appLockManager == null) {
                return;
            }
            if (!appLockManager.shouldEngageLock()) {
                // Trust-veto (device-unlock grace) or feature-disabled: the
                // session is trusted on EVERY veto path — mark it unlocked
                // unconditionally (a restore relaunch whose veto arrives
                // while NO lock page is present would otherwise leave the
                // manager locked with FLAG_SECURE held and intents stashed
                // forever). This announcement is dispatched asynchronously
                // (main-thread handler post), so it lands AFTER onResume —
                // which already held FLAG_SECURE because a fresh process
                // starts locked; clear it here or screencaps stay black
                // until the next pause/resume cycle. If a stale lock page
                // from a previous session still sits on top (snapshot ended
                // in APP_LOCK_PAGE), remove it — leaving it shows a dead
                // lock page whose only exit is the manual Unlock button
                // (dismissStaleLockPage is internally top-route guarded; the
                // pop fires this listener re-entrantly; the next pass
                // early-returns and terminates). flushStashedIntents
                // delivers launch/notification intents stashed by
                // handleIncomingIntent, which runs before super.onCreate
                // while the fresh manager is still locked — no LockPage
                // exists on this path to drain them.
                appLockManager.markUnlocked();
                // undo the FLAG_SECURE onResume held against the still-
                // locked fresh manager before this async veto arrived
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                dismissStaleLockPage();
                flushStashedIntents();
                return;
            }
            pushLockOverStack();
        };
        mNavigator.addOnRouteChangedListener(mLockGateListener);
        handleIncomingIntent(getIntent());
        super.onCreate(savedInstanceState);
        // recents masking: on API 33+ the system's overview screenshot of
        // this activity is suppressed while the app lock is enabled. The
        // flow REPLAYS the current value on subscribe (covers the cold
        // start) and every mid-session toggle re-applies it immediately —
        // the old one-shot onCreate read went stale when the lock was
        // enabled mid-session
        mRxDisposer.add("onCreate_onAppLockEnabledChanged",
                mSettingsSharedPreferences.getAppLockEnabledFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(appLockEnabled -> {
                            if (Build.VERSION.SDK_INT >= 33) {
                                setRecentsScreenshotEnabled(!appLockEnabled);
                            }
                        }));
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
        handleIncomingIntent(intent);
    }

    /**
     * Notification-tap entry funnel (cold-start intent and onNewIntent):
     * while the app lock is enforced the intent is STASHED instead of
     * processed, because {@code processNotification} feeds the queue subjects
     * that HomePage subscribes to with "push regardless of current page"
     * observers — replaying them under the lock screen would surface the
     * item behind the lock. LockPage drains and replays the stashed intents
     * right after a successful unlock.
     */
    private void handleIncomingIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        AppLockManager appLockManager = mAppLockManager;
        if (appLockManager != null && appLockManager.isLocked()) {
            appLockManager.stashPendingIntent(intent);
            return;
        }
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

    @Override
    protected void onResume() {
        super.onResume();
        // Lock engagement, entry point 3 of 3 (HomePage.initState handles the
        // cold start, the route-changed gate listener handles snapshot
        // restores): the BACKGROUND-RETURN path re-locks here. Route changes
        // do not fire on an app switch, so consumeBackgroundedReturn() is
        // what distinguishes a return from a cold start (cold start returns
        // false, so this never races the asynchronous snapshot restore). The
        // LOCK DECISION is made HERE via the grace-consulting
        // shouldEngageLock(): a return re-locks only when the screen turned
        // off while away (the application-scope ACTION_SCREEN_OFF receiver
        // in MainApplication already invalidated the session unlock via
        // markLocked) — backgrounding with the screen still on never
        // re-locks, the session unlock stands. Like the other entry points
        // this path now consults the device-unlock grace (issue #30
        // rework): returning right after unlocking the phone skips the app
        // prompt — the chosen device-trust model, eliminating the double
        // prompt. The top-route guard inside pushLockOverStack skips when
        // the lock page is already showing (e.g. the locked app itself was
        // backgrounded).
        boolean fromBackground = false;
        if (mAppLockManager != null) {
            fromBackground = mAppLockManager.consumeBackgroundedReturn();
            if (fromBackground) {
                if (mAppLockManager.shouldEngageLock()) {
                    // engagement records MODE_OVERLAY + pushes over the
                    // current stack (top-route guarded)
                    pushLockOverStack();
                } else {
                    // Trust veto (device-unlock grace) or feature disabled:
                    // the session is trusted for this return. Mirror the
                    // restore-gate listener's / HomePage's veto branch:
                    // mark the session unlocked, drop a stale lock page if
                    // one is somehow on top, and flush intents stashed
                    // while the (now skipped) lock was up.
                    mAppLockManager.markUnlocked();
                    dismissStaleLockPage();
                    flushStashedIntents();
                }
            }
        }
        // FLAG_SECURE: HELD while the lock is enforced — clearing it on
        // every resume (the old code) opened a capture window during every
        // timed re-lock transition and left the locked-resumed state
        // unmasked (reviewer P1-3). Unblock only when actually unlocked,
        // which is also when stashed notification intents flush: the
        // device-unlock grace can skip engagement AFTER onCreate already
        // stashed an intent, and no LockPage exists on that path to drain
        // them (reviewer P1-1).
        if (mAppLockManager != null && mAppLockManager.isLocked()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            flushStashedIntents();
        }
    }

    /**
     * Replays notification intents stashed while the lock was enforced.
     * Only meaningful when the session is unlocked; a no-op otherwise.
     */
    private void flushStashedIntents() {
        AppLockManager appLockManager = mAppLockManager;
        AppNotificationHandler handler = mAppNotificationHandler;
        if (appLockManager != null && handler != null) {
            appLockManager.flushPendingIntents(handler);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // background-return flag for the next onResume
        // (consumeBackgroundedReturn): a finishing activity is teardown,
        // not backgrounding
        if (!isFinishing() && mAppLockManager != null) {
            mAppLockManager.onBackgrounded();
        }
    }

    /**
     * Pushes the lock page OVER the current stack unless the top route is
     * already the lock page, or is the live splash (a splash must never be
     * locked over — see the SPLASH guard inside). Shared by the
     * snapshot-restore gate listener and the background-return engagement in
     * {@link #onResume()}: the guards keep both from stacking duplicate lock
     * pages (each announces a route change that the other also observes) and
     * from wedging the splash window.
     */
    private void pushLockOverStack() {
        AppLockManager appLockManager = mAppLockManager;
        INavigator navigator = mNavigator;
        if (appLockManager == null || navigator == null) {
            return;
        }
        NavRoute currentRoute = navigator.getCurrentRoute();
        String currentRouteName = currentRoute == null ? null : currentRoute.getRouteName();
        if (Routes.APP_LOCK_PAGE.equals(currentRouteName)) {
            return;
        }
        if (Routes.SPLASH_PAGE.equals(currentRouteName)) {
            // NEVER lock over a live splash: a pause/resume or screen-off/on
            // inside the ~1s splash window reaches this path, and a LockPage
            // pushed over SPLASH swallows the splash's pending heal
            // (SplashPage's fire-time guard no-ops while any other route is
            // top) — after a successful auth the unlock pop returns to a
            // splash whose single navigation is already spent, stranding the
            // app forever. Skipping here is self-healing: the heal fires
            // within 1s, replaces SPLASH with HOME, and HomePage.initState
            // (a fresh instance) engages the lock over HOME. The restore
            // gate listener already has its own SPLASH guard; only this
            // background-return path can observe a live splash.
            return;
        }
        appLockManager.noteLockEngaged(AppLockManager.MODE_OVERLAY);
        navigator.push(Routes.APP_LOCK_PAGE);
    }

    /**
     * Removes a stale lock page sitting on top of the stack (a snapshot from
     * a previous session can end in APP_LOCK_PAGE while the OS is now
     * trusted by the device-unlock grace). Mirrors {@link
     * #pushLockOverStack()}'s top-route guard; the pop re-enters this
     * activity's gate listener once and terminates there.
     */
    private void dismissStaleLockPage() {
        INavigator navigator = mNavigator;
        if (navigator == null) {
            return;
        }
        NavRoute currentRoute = navigator.getCurrentRoute();
        String currentRouteName = currentRoute == null ? null : currentRoute.getRouteName();
        if (Routes.APP_LOCK_PAGE.equals(currentRouteName)) {
            navigator.pop();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // recents masking, part 2: while backgrounded with the lock enabled,
        // block screen capture of the activity content so the recents
        // thumbnail / overview screenshot never shows item data. Re-reads
        // the pref on every pause, so toggling the setting takes effect on
        // the next backgrounding without a restart
        if (mSettingsSharedPreferences.isAppLockEnabled()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        // background flag in onPause TOO (not just onStop): on API 29+
        // split-screen / multi-window a visible-but-unfocused app is paused
        // WITHOUT ever stopping, so setting the flag only in onStop would
        // miss those returns (reviewer P1-2). Double-setting with onStop is
        // harmless — consumeBackgroundedReturn() clears the flag exactly
        // once per resume cycle.
        if (!isFinishing() && mAppLockManager != null) {
            mAppLockManager.onBackgrounded();
        }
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
        mDestroyed = true;
        // load-bearing leak guard: the navigator is application-scoped
        // (registered in NavigatorProvider) and outlives this activity, so
        // the route-changed listeners must not retain it. Removed BEFORE the
        // provider disposal below.
        if (mRouteChangedListener != null) {
            mNavigator.removeOnRouteChangedListener(mRouteChangedListener);
            mRouteChangedListener = null;
        }
        if (mLockGateListener != null) {
            mNavigator.removeOnRouteChangedListener(mLockGateListener);
            mLockGateListener = null;
        }
        mAppLockManager = null;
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