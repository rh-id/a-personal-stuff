package m.co.rh.id.a_personal_stuff.app.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;
import androidx.core.os.ConfigurationCompat;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.text.NumberFormat;
import java.util.Locale;

import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.MainActivity;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.app.provider.component.WidgetUpdateScheduler;
import m.co.rh.id.a_personal_stuff.app.workmanager.WorkManagerConstants;
import m.co.rh.id.a_personal_stuff.app.workmanager.worker.InventoryWidgetRenderWorker;

/**
 * Home-screen inventory widget (issue #27): 4 counts (total items, expired,
 * expiring soon, low stock) with per-row tap-through into the pre-filtered
 * items list.
 * <p>
 * Rendering is delegated to {@link InventoryWidgetRenderWorker} (blocking
 * Room queries must never run on the main thread): {@link #onUpdate()} only
 * ENQUEUES the one-shot render worker (and re-arms the periodic safety net) —
 * the enqueue call is asynchronous and cheap, so goAsync is not needed. All
 * other render triggers (item changes, unlock funnel, screen-off, digest
 * piggyback) enqueue the same worker directly, and the worker applies the
 * lock check itself (see its javadoc), so this provider never renders item
 * data while the app-lock session is locked.
 * <p>
 * PendingIntent family-disjointness: see the {@link #ACTION_WIDGET_OPEN_APP}
 * field javadoc.
 */
public class InventoryWidgetProvider extends AppWidgetProvider {

    /**
     * Action marker carried by the widget's tap-through ACTIVITY intents (not
     * broadcast to this provider): keeps them filterEquals-disjoint from the
     * notification-tap intents so PendingIntent request codes can never
     * collide across the two families.
     */
    public static final String ACTION_WIDGET_OPEN_APP =
            "m.co.rh.id.a_personal_stuff.action.WIDGET_OPEN_APP";

    private static final int WIDGET_ROW_REQUEST_CODE_BASE = 2000;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        // enqueue is async and cheap; goAsync is not needed
        enqueueRenderOneShot(context);
        // re-arm the ~6h safety net: onDisabled cancelled it when the last
        // widget was removed, and this fires again when a widget is
        // (re-)pinned — idempotent under the UPDATE policy
        WidgetUpdateScheduler.ensurePeriodicScheduled(context);
    }

    @Override
    public void onDisabled(Context context) {
        // last widget removed: stop the scheduled refreshes so the periodic
        // safety net does not wake the process for a widget nobody sees
        try {
            WorkManager workManager = WorkManager.getInstance(context);
            workManager.cancelUniqueWork(WorkManagerConstants.UNIQUE_WORK_WIDGET_RENDER);
            workManager.cancelUniqueWork(WorkManagerConstants.UNIQUE_WORK_WIDGET_PERIODIC_RENDER);
        } catch (Throwable ignored) {
            // a widget teardown must never crash the process
        }
    }

    /**
     * Enqueues the one-shot render worker under the unique render name with
     * {@link ExistingWorkPolicy#REPLACE}: a screen-off (re-lock) cancels any
     * still-pending data render, and the worker's fresh lock check decides
     * between the placeholder and the data — the caller never pre-decides.
     */
    public static void enqueueRenderOneShot(Context context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
                WorkManagerConstants.UNIQUE_WORK_WIDGET_RENDER,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequest.from(InventoryWidgetRenderWorker.class));
    }

    public static ComponentName getComponentName(Context context) {
        return new ComponentName(context, InventoryWidgetProvider.class);
    }

    /**
     * Pushes the data render to every pinned widget. A no-op when no widget
     * is pinned (the worker pre-checks, but the periodic path can also land
     * here after the widget was removed).
     */
    public static void refreshData(Context context,
                                   InventoryStatsCalculator.AlertSummary alertSummary) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds = manager.getAppWidgetIds(getComponentName(context));
        if (appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        manager.updateAppWidget(appWidgetIds, buildDataRemoteViews(context, alertSummary));
    }

    /**
     * Pushes the "Locked" placeholder to every pinned widget.
     */
    public static void refreshLocked(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds = manager.getAppWidgetIds(getComponentName(context));
        if (appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        manager.updateAppWidget(appWidgetIds, buildLockedRemoteViews(context));
    }

    static RemoteViews buildDataRemoteViews(Context context,
                                            InventoryStatsCalculator.AlertSummary alertSummary) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_inventory);
        Locale locale = ConfigurationCompat.getLocales(context.getResources().getConfiguration())
                .get(0);
        // optional total-value line, formatted exactly like the dashboard's
        // value row: the whole line disappears when the inventory has no
        // valued items (null), so an empty inventory stays uncluttered
        if (alertSummary.inventoryValue != null) {
            NumberFormat numberFormat = NumberFormat.getNumberInstance(locale);
            numberFormat.setMaximumFractionDigits(2);
            views.setTextViewText(R.id.widget_text_total_value,
                    context.getString(R.string.dashboard_total_value_,
                            numberFormat.format(alertSummary.inventoryValue)));
            views.setInt(R.id.widget_text_total_value, "setVisibility", View.VISIBLE);
        } else {
            views.setInt(R.id.widget_text_total_value, "setVisibility", View.GONE);
        }
        // severity colors (RemoteViews needs literal ints): red expired /
        // amber expiring-soon only while the alert is live, muted otherwise,
        // low stock muted always — an all-clear widget stays calm. The tint
        // rides on the row icon AND its count; labels stay muted regardless.
        int errorColor = ContextCompat.getColor(context, R.color.widget_severity_error);
        int warningColor = ContextCompat.getColor(context, R.color.widget_severity_warning);
        int mutedColor = ContextCompat.getColor(context, R.color.widget_text_secondary);
        int expiredColor = alertSummary.expiredCount > 0 ? errorColor : mutedColor;
        int expiringColor = alertSummary.expiringCount > 0 ? warningColor : mutedColor;
        views.setTextColor(R.id.widget_text_expired_count, expiredColor);
        views.setInt(R.id.widget_icon_expired, "setColorFilter", expiredColor);
        views.setTextColor(R.id.widget_text_expiring_count, expiringColor);
        views.setInt(R.id.widget_icon_expiring, "setColorFilter", expiringColor);
        views.setTextColor(R.id.widget_text_low_stock_count, mutedColor);
        views.setInt(R.id.widget_icon_low_stock, "setColorFilter", mutedColor);
        views.setTextViewText(R.id.widget_text_expired_count,
                String.valueOf(alertSummary.expiredCount));
        views.setTextViewText(R.id.widget_text_expiring_count,
                String.valueOf(alertSummary.expiringCount));
        views.setTextViewText(R.id.widget_text_low_stock_count,
                String.valueOf(alertSummary.lowStockItems.size()));
        // the header (icon + title, plus the optional value line) is
        // DECORATIVE — deliberately no PendingIntent: total counts read as
        // confusing per user feedback, so the three alert rows are the
        // widget's only tappable elements
        views.setOnClickPendingIntent(R.id.widget_row_expired,
                createAlertRowPendingIntent(context,
                        InventoryStatsCalculator.AlertType.EXPIRED));
        views.setOnClickPendingIntent(R.id.widget_row_expiring,
                createAlertRowPendingIntent(context,
                        InventoryStatsCalculator.AlertType.EXPIRING_SOON));
        views.setOnClickPendingIntent(R.id.widget_row_low_stock,
                createAlertRowPendingIntent(context,
                        InventoryStatsCalculator.AlertType.LOW_STOCK));
        return views;
    }

    static RemoteViews buildLockedRemoteViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(),
                R.layout.widget_inventory_locked);
        // no extras: the tap must only open the app (to the unlock gate while
        // the lock is enforced) — never reveal which alert rows exist
        views.setOnClickPendingIntent(R.id.widget_locked_root,
                createOpenAppPendingIntent(context));
        return views;
    }

    /**
     * Extra-less "open app" tap: ONLY the LOCKED placeholder uses it (the
     * header is decorative — no PendingIntent at all) — the tap must open the
     * app to the unlock gate while the lock is enforced and must never reveal
     * which alert rows exist; after the unlock it is a harmless no-op (no
     * extras → nothing published on the widget-nav pipeline). The custom
     * action marker keeps it filterEquals-disjoint from the notification-tap
     * PendingIntent family (see {@link #ACTION_WIDGET_OPEN_APP}).
     */
    private static PendingIntent createOpenAppPendingIntent(Context context) {
        Intent intent = new Intent(ACTION_WIDGET_OPEN_APP, null, context, MainActivity.class);
        return PendingIntent.getActivity(context, WIDGET_ROW_REQUEST_CODE_BASE, intent,
                buildRowIntentFlags());
    }

    private static PendingIntent createAlertRowPendingIntent(Context context,
                                                             InventoryStatsCalculator.AlertType alertType) {
        Intent intent = new Intent(ACTION_WIDGET_OPEN_APP, null, context, MainActivity.class);
        intent.putExtra(AppNotificationHandler.KEY_STRING_WIDGET_ALERT_TYPE, alertType.name());
        // +1 keeps the total row and the three alert rows on distinct codes
        // (EXPIRED.ordinal() is 0)
        return PendingIntent.getActivity(context,
                WIDGET_ROW_REQUEST_CODE_BASE + alertType.ordinal() + 1, intent,
                buildRowIntentFlags());
    }

    private static int buildRowIntentFlags() {
        // FLAG_IMMUTABLE is mandatory for widget PendingIntents on API 31+
        // (SecurityException otherwise) and ignored below API 23
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag |= PendingIntent.FLAG_IMMUTABLE;
        }
        return intentFlag;
    }
}
