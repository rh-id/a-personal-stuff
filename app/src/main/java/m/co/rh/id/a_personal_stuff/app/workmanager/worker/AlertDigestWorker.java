package m.co.rh.id.a_personal_stuff.app.workmanager.worker;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Date;

import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.base.util.NotificationPermissionHelper;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;

public class AlertDigestWorker extends Worker {

    private static final String TAG = AlertDigestWorker.class.getName();

    public AlertDigestWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            Provider provider = BaseApplication.of(getApplicationContext()).getProvider();
            SettingsSharedPreferences settings = provider.get(SettingsSharedPreferences.class);
            // widget refresh piggybacks the daily digest schedule BEFORE the
            // alert-pref early return (issue #27): a user with both alert
            // notification prefs off still gets the daily widget data refresh
            // (the digest posting itself stays pref-gated below; the render
            // worker applies its own pinned-widget + lock checks)
            try {
                InventoryWidgetProvider.enqueueRenderOneShot(getApplicationContext());
            } catch (Throwable ignored) {
                // a widget refresh failure must never break the digest
            }
            boolean expiryEnabled = settings.isExpiryAlertEnabled();
            boolean lowStockEnabled = settings.isLowStockAlertEnabled();
            if (!expiryEnabled && !lowStockEnabled) {
                return Result.success();
            }
            InventoryStatsCalculator inventoryStatsCalculator = provider.get(InventoryStatsCalculator.class);
            Date now = new Date();
            InventoryStatsCalculator.AlertSummary alertSummary =
                    inventoryStatsCalculator.compute(now, settings.getExpiryAlertLeadDays());
            boolean hasExpiryAlert = expiryEnabled
                    && (alertSummary.expiredCount > 0 || alertSummary.expiringCount > 0);
            boolean hasLowStockAlert = lowStockEnabled && !alertSummary.lowStockItems.isEmpty();
            if (!hasExpiryAlert && !hasLowStockAlert) {
                return Result.success();
            }
            if (!NotificationPermissionHelper.canPostNotifications(getApplicationContext())) {
                return Result.success();
            }
            AppNotificationHandler notificationHandler = provider.get(AppNotificationHandler.class);
            notificationHandler.postInventoryDigestNotification(expiryEnabled, lowStockEnabled, alertSummary, now,
                    settings.getDigestMaxNames());
            return Result.success();
        } catch (Exception e) {
            try {
                BaseApplication.of(getApplicationContext()).getProvider()
                        .get(ILogger.class).e(TAG, e.getMessage(), e);
            } catch (Throwable ignored) {
            }
            return Result.failure();
        }
    }
}
