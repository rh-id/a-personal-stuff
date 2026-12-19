package m.co.rh.id.a_personal_stuff.app.provider.component;

import android.content.Context;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.app.workmanager.WorkManagerConstants;
import m.co.rh.id.a_personal_stuff.app.workmanager.worker.InventoryWidgetRenderWorker;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;

/**
 * Owns the widget's TIME-BASED refresh triggers (issue #27), registered as an
 * async factory so both run on every app start (constructor side effects,
 * mirroring {@link InventoryAlertScheduler}):
 * <ul>
 *     <li>a one-shot render right at process start — the event-driven
 *     triggers (item-change debounce, unlock funnel, screen-off receiver)
 *     all live inside the app PROCESS, but the process can stay dead for
 *     hours while the pinned widget keeps showing its last render, so a
 *     process start is the reconciliation point that re-renders fresh data
 *     (the worker's pinned-widget + lock checks apply);</li>
 *     <li>the ~6h unique periodic safety net for expiry-boundary crossings
 *     and re-lock transitions that happen while nothing else fires
 *     (updatePeriodMillis on the widget info is the slower 12h system
 *     fallback).</li>
 * </ul>
 */
public class WidgetUpdateScheduler {

    private static final String TAG = WidgetUpdateScheduler.class.getName();

    private final ILogger mLogger;

    public WidgetUpdateScheduler(Provider provider) {
        mLogger = provider.get(ILogger.class);
        try {
            // REPLACE: a fresh process has no pending render to preserve
            InventoryWidgetProvider.enqueueRenderOneShot(
                    provider.getContext().getApplicationContext());
        } catch (Throwable throwable) {
            mLogger.e(TAG, throwable.getMessage(), throwable);
        }
        ensurePeriodicScheduled(provider.getContext().getApplicationContext());
    }

    /**
     * Idempotent (re-)enrollment of the ~6h periodic safety net under the
     * UPDATE policy: the constructor calls this at every app start, and
     * {@code InventoryWidgetProvider.onUpdate} calls it when a widget is
     * (re-)pinned — onDisabled cancels the unique periodic work when the
     * last widget is removed, so re-pinning must restart it without waiting
     * for the next app start.
     */
    public static void ensurePeriodicScheduled(Context context) {
        try {
            // UPDATE keeps the 6h cycle across app starts and re-pins (no
            // reset), the same resume-without-reset contract as the alert
            // digest scheduler
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WorkManagerConstants.UNIQUE_WORK_WIDGET_PERIODIC_RENDER,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    new PeriodicWorkRequest.Builder(InventoryWidgetRenderWorker.class,
                            6, TimeUnit.HOURS)
                            .build());
        } catch (Throwable ignored) {
            // a widget broadcast (onUpdate) must never crash the process; a
            // failed startup enrollment self-heals on the next start or pin
        }
    }
}
