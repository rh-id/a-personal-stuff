package m.co.rh.id.a_personal_stuff.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import androidx.core.content.ContextCompat;

import m.co.rh.id.a_personal_stuff.app.provider.AppProviderModule;
import m.co.rh.id.a_personal_stuff.app.provider.NavigatorProvider;
import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.apoi_spreadsheet.base.POISpreadsheetContext;
import m.co.rh.id.aprovider.Provider;

public class MainApplication extends BaseApplication {

    private Provider mProvider;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            POISpreadsheetContext.getInstance().setAppContext(this);
        }
        mProvider = Provider.createProvider(this, new AppProviderModule(this));
        // App-lock re-lock trigger (issue #30): the lock re-engages ONLY when
        // the SCREEN TURNS OFF (or the process dies) — backgrounding without
        // a screen-off never re-locks. Registered at APPLICATION scope so the
        // broadcast fires even when MainActivity is destroyed but the process
        // lives ("exit app via back, screen goes off, reopen → locked").
        // ACTION_SCREEN_OFF is a protected system broadcast, so
        // RECEIVER_NOT_EXPORTED still receives it and lint stays happy.
        // AppLockManager is registerLazy, safe to get() after the provider
        // build above; the body is wrapped so a broadcast can never crash the
        // process. Never unregistered — lives for the whole process lifetime.
        ContextCompat.registerReceiver(this, new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    mProvider.get(AppLockManager.class).markLocked();
                    // widget lock-race hook (issue #27): re-request the widget
                    // render on every screen-off. REPLACE cancels any
                    // in-flight data render, and the worker's fresh
                    // isLocked() decides placeholder vs data — so lock-
                    // disabled users keep their data widget instead of it
                    // blanking on a screen-off.
                    InventoryWidgetProvider.enqueueRenderOneShot(getApplicationContext());
                } catch (Throwable ignored) {
                    // a broadcast must never crash the process (provider
                    // disposed on crash-exit, factory failure, ...)
                }
            }
        }, new IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED);
        final Thread.UncaughtExceptionHandler defaultExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            mProvider.get(ILogger.class)
                    .e("MainApplication", "App crash: " + throwable.getMessage(), throwable);
            mProvider.dispose();
            if (defaultExceptionHandler != null) {
                defaultExceptionHandler.uncaughtException(thread, throwable);
            } else {
                System.exit(99);
            }
        });
    }

    @Override
    public Provider getProvider() {
        return mProvider;
    }

    public INavigator getNavigator(Activity activity) {
        return mProvider.get(NavigatorProvider.class).getNavigator(activity);
    }
}
