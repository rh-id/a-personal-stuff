package m.co.rh.id.a_personal_stuff.app.workmanager.worker;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.ListenableWorker.Result;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.TestListenableWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.rxjava3.disposables.Disposable;
import m.co.rh.id.a_personal_stuff.app.workmanager.WorkManagerConstants;
import m.co.rh.id.a_personal_stuff.app.workmanager.worker.InventoryWidgetRenderWorker.WidgetRender;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Decision-matrix tests for the lock-aware inventory widget render (issue
 * #27), running against the REAL global provider (the instrumentation
 * process hosts MainApplication, so the worker's
 * {@code BaseApplication.of(...).getProvider()} path is exercised unmodified
 * — no mocks).
 * <p>
 * Coverage split, driven by the instrumentation limitation that a widget can
 * never be PINNED here (app widget-id allocation needs a signature
 * permission, so AppWidgetManager always reports zero ids):
 * <ul>
 *     <li>the FULL worker run ({@code doWork()}) covers exactly what the
 *     environment can exercise — the zero-pinned early return;</li>
 *     <li>the LOCKED/DATA decisions are asserted through the extracted
 *     pinned-ids seam {@code resolveRender(int[], AppLockManager)} — the
 *     same core the context overload delegates to, with a synthetic
 *     {@code new int[]{1}} standing in for a pinned widget id.</li>
 * </ul>
 * The funnel and digest-piggyback enqueues are asserted through WorkManager's
 * unique-work records, which do not depend on a pinned widget either.
 */
@RunWith(AndroidJUnit4.class)
public class InventoryWidgetRenderWorkerTest {

    /** A synthetic "pinned widget id" for the decision-core seam. */
    private static final int[] PINNED_WIDGET = new int[]{1};

    private Context mContext;
    private SettingsSharedPreferences mSettings;
    private AppLockManager mAppLockManager;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        // idempotent: BackupIntegrationTest pattern — a previous test class in
        // this instrumentation process may have initialized the test driver
        // already; if the REAL WorkManager won instead, the unique-work
        // assertions below run against it just the same
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(mContext);
        } catch (IllegalStateException ignored) {
        }
        BaseApplication application = BaseApplication.of(mContext);
        mSettings = application.getProvider().get(SettingsSharedPreferences.class);
        mAppLockManager = application.getProvider().get(AppLockManager.class);
        // prefs persist across test methods in one instrumentation process:
        // force the default state so every test starts clean
        mSettings.setAppLockEnabled(SettingsSharedPreferences.DEFAULT_APP_LOCK_ENABLED);
        mSettings.setExpiryAlertEnabled(SettingsSharedPreferences.DEFAULT_EXPIRY_ALERT_ENABLED);
        mSettings.setLowStockAlertEnabled(SettingsSharedPreferences.DEFAULT_LOW_STOCK_ALERT_ENABLED);
    }

    @After
    public void tearDown() {
        // leave the shared process-lifetime manager as we found it: unlocked
        // with the lock feature disabled (the app under test is not running)
        mSettings.setAppLockEnabled(SettingsSharedPreferences.DEFAULT_APP_LOCK_ENABLED);
        mSettings.setExpiryAlertEnabled(SettingsSharedPreferences.DEFAULT_EXPIRY_ALERT_ENABLED);
        mSettings.setLowStockAlertEnabled(SettingsSharedPreferences.DEFAULT_LOW_STOCK_ALERT_ENABLED);
        mAppLockManager.markUnlocked();
    }

    // ---- zero pinned widgets: the worker must not touch the database ----

    @Test
    public void zeroPinnedWidgetsWorkerEarlyReturns() throws Exception {
        // an instrumentation run has no pinned widget: the decision must be
        // the early return, regardless of the lock state (the real
        // AppWidgetManager lookup feeds the same decision core)
        assertEquals(WidgetRender.NO_WIDGETS,
                InventoryWidgetRenderWorker.resolveRender(mContext, mAppLockManager));
        Result result = TestListenableWorkerBuilder
                .from(mContext, InventoryWidgetRenderWorker.class)
                .build()
                .doWork();
        assertEquals(Result.success(), result);
    }

    // ---- locked session: the placeholder path ----

    @Test
    public void lockedSessionRendersLockedPlaceholder() {
        // lock enabled, then the screen turns off (the application-scope
        // receiver contract): the session is locked again
        mSettings.setAppLockEnabled(true);
        mAppLockManager.markUnlocked();
        mAppLockManager.markLocked();
        assertTrue(mAppLockManager.isLocked());
        assertEquals(WidgetRender.LOCKED,
                InventoryWidgetRenderWorker.resolveRender(PINNED_WIDGET, mAppLockManager));
    }

    // ---- screen-off with the lock pref OFF: the data path ----

    @Test
    public void screenOffWithLockPrefOffStillRendersData() {
        // the screen-off receiver fires markLocked() for EVERY user; with the
        // lock feature disabled the pref gate must keep the DATA render —
        // lock-disabled users' widgets never blank
        mAppLockManager.markLocked();
        assertFalse(mAppLockManager.isLocked());
        assertEquals(WidgetRender.DATA,
                InventoryWidgetRenderWorker.resolveRender(PINNED_WIDGET, mAppLockManager));
    }

    // ---- unlocked session: the data path ----

    @Test
    public void unlockedSessionRendersDataAndFunnelEnqueuesRender() throws Exception {
        mSettings.setAppLockEnabled(true);
        mAppLockManager.markLocked();
        assertEquals(WidgetRender.LOCKED,
                InventoryWidgetRenderWorker.resolveRender(PINNED_WIDGET, mAppLockManager));
        // the user authenticates (LockPage's unlock): the placeholder must
        // give way to the data render
        mAppLockManager.markUnlocked();
        assertFalse(mAppLockManager.isLocked());
        assertEquals(WidgetRender.DATA,
                InventoryWidgetRenderWorker.resolveRender(PINNED_WIDGET, mAppLockManager));
        // the unlock funnel enqueued the one-shot render for the coordinator
        List<WorkInfo> workInfos = WorkManager.getInstance(mContext)
                .getWorkInfosForUniqueWork(WorkManagerConstants.UNIQUE_WORK_WIDGET_RENDER)
                .get();
        assertFalse("the unlock funnel must enqueue the widget render",
                workInfos.isEmpty());
    }

    // ---- unlock funnel (single seam inside markUnlocked) ----

    @Test
    public void markUnlockedPublishesUnlockFunnelEvent() {
        List<Object> emissions = new ArrayList<>();
        Disposable disposable = mAppLockManager.getUnlockedFlow()
                .subscribe(emissions::add);
        try {
            int before = emissions.size();
            mAppLockManager.markUnlocked();
            assertTrue("every markUnlocked (LockPage, both MainActivity vetoes, "
                            + "HomePage cold-start veto, mid-session pref enable) "
                            + "must feed the widget unlock funnel",
                    emissions.size() > before);
        } finally {
            disposable.dispose();
        }
    }

    // ---- digest piggyback (AlertDigestWorker early-return ordering) ----

    @Test
    public void digestWithBothAlertPrefsOffStillEnqueuesWidgetRender() throws Exception {
        // the regression guard for the piggyback placement: BEFORE the alert
        // pref early return — with both alert notification prefs disabled the
        // digest posts nothing, but the daily widget refresh must still be
        // enqueued
        mSettings.setExpiryAlertEnabled(false);
        mSettings.setLowStockAlertEnabled(false);
        Result result = TestListenableWorkerBuilder
                .from(mContext, AlertDigestWorker.class)
                .build()
                .doWork();
        assertEquals(Result.success(), result);
        List<WorkInfo> workInfos = WorkManager.getInstance(mContext)
                .getWorkInfosForUniqueWork(WorkManagerConstants.UNIQUE_WORK_WIDGET_RENDER)
                .get();
        assertFalse("the daily widget refresh must survive the alert-pref "
                        + "early return", workInfos.isEmpty());
    }
}
