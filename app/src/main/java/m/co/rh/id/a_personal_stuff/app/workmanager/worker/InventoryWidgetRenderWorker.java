package m.co.rh.id.a_personal_stuff.app.workmanager.worker;

import android.appwidget.AppWidgetManager;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Date;

import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;

/**
 * Computes the inventory aggregates and pushes them into every pinned
 * home-screen widget (issue #27). Runs on WorkManager's configured single
 * thread (BaseApplication's ScheduledExecutorService) precisely because
 * {@link InventoryStatsCalculator#compute(Date, int)} issues blocking Room
 * queries.
 * <p>
 * Lock-aware rendering (Aegis-style): when the app-lock session is locked
 * the widget shows only the "Locked" placeholder — never item data. The
 * decision is made HERE (not by the enqueuer) so a single fresh
 * {@link AppLockManager#isLocked()} read governs every trigger path
 * (onUpdate, screen-off broadcast, unlock funnel, data-change debounces,
 * digest piggyback): {@code isLocked()} consults the pref, so a user with
 * the lock feature disabled always gets the data render even after
 * {@code markLocked()}. The check is repeated immediately before the push to
 * close the screen-off race (the compute can take a moment; the volatile
 * unlock flag flips from the main thread via markLocked).
 */
public class InventoryWidgetRenderWorker extends Worker {

    private static final String TAG = InventoryWidgetRenderWorker.class.getName();

    public InventoryWidgetRenderWorker(@NonNull Context context,
                                       @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    /** What the current environment asks this worker to render. */
    enum WidgetRender {
        /** No widget is pinned: nothing to update. */
        NO_WIDGETS,
        /** App-lock session locked: the placeholder path. */
        LOCKED,
        /** Unlocked session (or lock disabled): the data path. */
        DATA
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            Provider provider = BaseApplication.of(getApplicationContext()).getProvider();
            AppLockManager appLockManager = provider.get(AppLockManager.class);
            WidgetRender render = resolveRender(getApplicationContext(), appLockManager);
            if (render == WidgetRender.NO_WIDGETS) {
                return Result.success();
            }
            if (render == WidgetRender.LOCKED) {
                InventoryWidgetProvider.refreshLocked(getApplicationContext());
                return Result.success();
            }
            SettingsSharedPreferences settings = provider.get(SettingsSharedPreferences.class);
            InventoryStatsCalculator inventoryStatsCalculator =
                    provider.get(InventoryStatsCalculator.class);
            InventoryStatsCalculator.AlertSummary alertSummary =
                    inventoryStatsCalculator.compute(new Date(),
                            settings.getExpiryAlertLeadDays());
            // race guard vs screen-off while computing: REPLACE cancelled any
            // pending render queued for the OLD (unlocked) state — this pass
            // must now answer for the NEW state itself
            if (resolveRender(getApplicationContext(), appLockManager)
                    == WidgetRender.LOCKED) {
                InventoryWidgetProvider.refreshLocked(getApplicationContext());
                return Result.success();
            }
            InventoryWidgetProvider.refreshData(getApplicationContext(), alertSummary);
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

    /**
     * What the current environment asks this worker to render (decision
     * matrix; see {@link #resolveRender(int[], AppLockManager)}).
     */
    static WidgetRender resolveRender(Context context, AppLockManager appLockManager) {
        AppWidgetManager widgetManager = AppWidgetManager.getInstance(context);
        int[] appWidgetIds =
                widgetManager.getAppWidgetIds(InventoryWidgetProvider.getComponentName(context));
        return resolveRender(appWidgetIds, appLockManager);
    }

    /**
     * The pinned-ids + lock decision core, split from the AppWidgetManager
     * lookup so the androidTest suite can drive the LOCKED/DATA branches
     * deterministically: an instrumentation run cannot pin a widget (app
     * widget-id allocation needs a signature permission), so the context
     * overload always answers NO_WIDGETS there and a full doWork() run can
     * only exercise the early return.
     */
    static WidgetRender resolveRender(int[] appWidgetIds, AppLockManager appLockManager) {
        if (appWidgetIds == null || appWidgetIds.length == 0) {
            return WidgetRender.NO_WIDGETS;
        }
        if (appLockManager.isLocked()) {
            return WidgetRender.LOCKED;
        }
        return WidgetRender.DATA;
    }
}
