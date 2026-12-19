package m.co.rh.id.a_personal_stuff.app.provider.component;

import android.content.Context;
import android.content.Intent;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import co.rh.id.lib.concurrent_utils.concurrent.executor.WeightedThreadPool;
import io.reactivex.rxjava3.disposables.Disposable;
import m.co.rh.id.a_personal_stuff.app.MainActivity;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler.WidgetNav;
import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.base.dao.AndroidNotificationDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.repository.AndroidNotificationRepo;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_lending.dao.ItemLendingDao;
import m.co.rh.id.a_personal_stuff.item_lending.room.ItemLendingDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.room.ItemReminderDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

/**
 * Intent-extra mapping tests for the widget tap-through / launcher-shortcut
 * branch of {@link AppNotificationHandler#processNotification} (issue #27),
 * against a REAL handler over in-memory Room databases (the
 * InventoryStatsCalculatorTest pattern — no mocks).
 * <p>
 * The navigation itself lives downstream (HomePage's widget-nav
 * subscription); these tests pin the contract the widget PendingIntents and
 * the shortcuts.xml extras rely on: the alert-type extra maps to the matching
 * {@code AlertType}, the shortcut extra maps to its kind, and intents without
 * the widget extras (plain open-app taps, stale unknown values) publish
 * nothing. Each case uses a FRESH handler because the widget-nav relay is a
 * QueueSubject that replays every emission to late subscribers.
 */
@RunWith(AndroidJUnit4.class)
public class WidgetNavIntentTest {

    private Context mContext;
    private AppDatabase mAppDb;
    private ItemReminderDatabase mReminderDb;
    private ItemLendingDatabase mLendingDb;
    private Provider mProvider;
    private ExecutorService mExecutorService;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mAppDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mReminderDb = Room.inMemoryDatabaseBuilder(mContext, ItemReminderDatabase.class)
                .allowMainThreadQueries().build();
        mLendingDb = Room.inMemoryDatabaseBuilder(mContext, ItemLendingDatabase.class)
                .allowMainThreadQueries().build();
        mProvider = Provider.createProvider(mContext, new TestWidgetNavProviderModule());
        // capture the provider's executor (a fresh WeightedThreadPool per test)
        // so tearDown can shut it down
        mExecutorService = mProvider.get(ExecutorService.class);
    }

    @After
    public void tearDown() throws InterruptedException {
        // shared-state reset: quiesce this test's own executor pool (the
        // handler's removeNotification tasks run on it) BEFORE closing the
        // in-memory DBs — the OrphanSweepTest executor-quiesce pattern
        if (mExecutorService != null) {
            mExecutorService.shutdown();
            if (!mExecutorService.awaitTermination(5, TimeUnit.SECONDS)) {
                mExecutorService.shutdownNow();
                if (!mExecutorService.awaitTermination(2, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "handler executor did not terminate; refusing to close DB while async work may be in flight");
                }
            }
        }
        if (mAppDb != null) {
            mAppDb.close();
        }
        if (mReminderDb != null) {
            mReminderDb.close();
        }
        if (mLendingDb != null) {
            mLendingDb.close();
        }
        if (mProvider != null) {
            mProvider.dispose();
        }
    }

    /**
     * FRESH handler per case (the widget-nav relay is a QueueSubject that
     * replays every emission to late subscribers, so per-case isolation keeps
     * the reads unambiguous).
     */
    private AppNotificationHandler createHandler() {
        return new AppNotificationHandler(mProvider);
    }

    /**
     * Mirrors the intent shapes that carry the extras in production: the
     * widget PendingIntents (InventoryWidgetProvider) and the static
     * shortcuts (shortcuts.xml) — an explicit MainActivity intent.
     */
    private Intent widgetIntent(String alertTypeExtra, String shortcutExtra) {
        Intent intent = new Intent(InventoryWidgetProvider.ACTION_WIDGET_OPEN_APP,
                null, mContext, MainActivity.class);
        if (alertTypeExtra != null) {
            intent.putExtra(AppNotificationHandler.KEY_STRING_WIDGET_ALERT_TYPE, alertTypeExtra);
        }
        if (shortcutExtra != null) {
            intent.putExtra(AppNotificationHandler.KEY_STRING_WIDGET_SHORTCUT, shortcutExtra);
        }
        return intent;
    }

    // ---- alert-type extra mapping ----

    @Test
    public void everyAlertTypeExtraMapsToMatchingNav() {
        for (InventoryStatsCalculator.AlertType alertType
                : InventoryStatsCalculator.AlertType.values()) {
            AppNotificationHandler handler = createHandler();
            handler.processNotification(widgetIntent(alertType.name(), null));
            WidgetNav widgetNav = handler.getWidgetNavFlow().blockingFirst();
            assertEquals(alertType, widgetNav.alertType);
            assertNull(widgetNav.shortcut);
        }
    }

    // ---- shortcut extra mapping ----

    @Test
    public void scanBarcodeShortcutExtraMapsToShortcutNav() {
        AppNotificationHandler handler = createHandler();
        handler.processNotification(widgetIntent(null,
                AppNotificationHandler.WIDGET_SHORTCUT_SCAN_BARCODE));
        WidgetNav widgetNav = handler.getWidgetNavFlow().blockingFirst();
        assertEquals(AppNotificationHandler.WIDGET_SHORTCUT_SCAN_BARCODE,
                widgetNav.shortcut);
        assertNull("a shortcut nav must not carry an alert type",
                widgetNav.alertType);
    }

    @Test
    public void newItemShortcutExtraMapsToShortcutNav() {
        AppNotificationHandler handler = createHandler();
        handler.processNotification(widgetIntent(null,
                AppNotificationHandler.WIDGET_SHORTCUT_NEW_ITEM));
        WidgetNav widgetNav = handler.getWidgetNavFlow().blockingFirst();
        assertEquals(AppNotificationHandler.WIDGET_SHORTCUT_NEW_ITEM, widgetNav.shortcut);
        assertNull(widgetNav.alertType);
    }

    // ---- intents without the widget extras publish nothing ----

    @Test
    public void plainOpenAppIntentPublishesNoWidgetNav() throws Exception {
        AppNotificationHandler handler = createHandler();
        // the widget's total-row / locked-placeholder tap: no extras at all
        handler.processNotification(widgetIntent(null, null));
        CountDownLatch latch = new CountDownLatch(1);
        Disposable disposable = handler.getWidgetNavFlow()
                .subscribe(widgetNav -> latch.countDown());
        try {
            assertFalse("a plain open-app tap must not publish widget navigation",
                    latch.await(500, TimeUnit.MILLISECONDS));
        } finally {
            disposable.dispose();
        }
    }

    @Test
    public void unknownAlertTypeExtraPublishesNoWidgetNav() throws Exception {
        AppNotificationHandler handler = createHandler();
        // a stale extra value from an older build must degrade to a no-op,
        // not crash the intent funnel
        handler.processNotification(widgetIntent("BOGUS_TYPE", null));
        CountDownLatch latch = new CountDownLatch(1);
        Disposable disposable = handler.getWidgetNavFlow()
                .subscribe(widgetNav -> latch.countDown());
        try {
            assertFalse(latch.await(500, TimeUnit.MILLISECONDS));
        } finally {
            disposable.dispose();
        }
    }

    /**
     * Inline module over the in-memory databases: the collaborators
     * AppNotificationHandler resolves (ExecutorService, logger, notification
     * repo and its DAOs). AndroidNotificationDao MUST be registered here —
     * the repo's constructor resolves it through the provider, exactly like
     * the production DatabaseProviderModule wires it from the real
     * AppDatabase.
     */
    private class TestWidgetNavProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, this::getExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(AndroidNotificationDao.class,
                    () -> mAppDb.androidNotificationDao());
            providerRegistry.register(AndroidNotificationRepo.class,
                    () -> new AndroidNotificationRepo(provider));
            providerRegistry.register(ItemDao.class, () -> mAppDb.itemDao());
            providerRegistry.register(ItemReminderDao.class,
                    () -> mReminderDb.itemReminderDao());
            providerRegistry.register(ItemLendingDao.class,
                    () -> mLendingDb.itemLendingDao());
        }

        private ExecutorService getExecutorService() {
            // thread pool to be used throughout this app lifecycle
            WeightedThreadPool weightedThreadPool = new WeightedThreadPool();
            weightedThreadPool.setMaxWeight(5);
            return weightedThreadPool;
        }
    }
}
