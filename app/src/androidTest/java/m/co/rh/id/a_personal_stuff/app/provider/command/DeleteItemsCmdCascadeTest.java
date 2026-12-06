package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.AndroidTestUtils;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_checklist.dao.ItemChecklistDao;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklist;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklistItem;
import m.co.rh.id.a_personal_stuff.item_checklist.model.ItemChecklistState;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.component.ItemChecklistEventHandler;
import m.co.rh.id.a_personal_stuff.item_checklist.room.ItemChecklistDatabase;
import m.co.rh.id.a_personal_stuff.item_lending.dao.ItemLendingDao;
import m.co.rh.id.a_personal_stuff.item_lending.entity.ItemLending;
import m.co.rh.id.a_personal_stuff.item_lending.provider.component.ItemLendingEventHandler;
import m.co.rh.id.a_personal_stuff.item_lending.room.ItemLendingDatabase;
import m.co.rh.id.a_personal_stuff.item_lending.workmanager.worker.ItemLendingReturnNotificationWorker;
import m.co.rh.id.a_personal_stuff.item_maintenance.dao.ItemMaintenanceDao;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenance;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.component.ItemMaintenanceEventHandler;
import m.co.rh.id.a_personal_stuff.item_maintenance.room.ItemMaintenanceDatabase;
import m.co.rh.id.a_personal_stuff.item_purchase.dao.ItemPurchaseDao;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchase;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.component.ItemPurchaseEventHandler;
import m.co.rh.id.a_personal_stuff.item_purchase.room.ItemPurchaseDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.component.ItemReminderEventHandler;
import m.co.rh.id.a_personal_stuff.item_reminder.room.ItemReminderDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.workmanager.worker.ItemReminderNotificationWorker;
import m.co.rh.id.a_personal_stuff.item_usage.dao.ItemUsageDao;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsage;
import m.co.rh.id.a_personal_stuff.item_usage.provider.component.ItemUsageEventHandler;
import m.co.rh.id.a_personal_stuff.item_usage.room.ItemUsageDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderDisposable;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * End-to-end cascade pin for the bulk delete on the OrphanSweepTest 7-DB
 * pattern: the app's base in-memory DB plus ALL SIX module in-memory DBs,
 * the six REAL module event handlers constructed against a shared
 * ItemChangeNotifier (singular AND batch deleted subscriptions live), and
 * the real {@link DeleteItemsCmd}. Deleting one item through the command
 * must wipe the base rows AND every module's child rows via the ONE batch
 * deleted emission, cancelling the reminder/lending WorkManager work per
 * row. The DirectExecutorService runs the command and every handler inline,
 * so the whole cascade has settled when blockingGet() returns.
 */
@RunWith(AndroidJUnit4.class)
public class DeleteItemsCmdCascadeTest {

    private static final String REMINDER_TASK_ID = "cascade-test-reminder-task";
    private static final String LENDING_TASK_ID = "cascade-test-lending-task";

    private Context mContext;
    private AppDatabase mAppDb;
    private ItemUsageDatabase mUsageDb;
    private ItemPurchaseDatabase mPurchaseDb;
    private ItemMaintenanceDatabase mMaintenanceDb;
    private ItemReminderDatabase mReminderDb;
    private ItemChecklistDatabase mChecklistDb;
    private ItemLendingDatabase mLendingDb;
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mNotifier;
    private WorkManager mWorkManager;
    private Provider mProvider;
    private List<ProviderDisposable> mHandlers;
    private CompositeDisposable mCompositeDisposable;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();

        mAppDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();

        mUsageDb = Room.inMemoryDatabaseBuilder(mContext, ItemUsageDatabase.class)
                .allowMainThreadQueries().build();

        mPurchaseDb = Room.inMemoryDatabaseBuilder(mContext, ItemPurchaseDatabase.class)
                .allowMainThreadQueries().build();

        mMaintenanceDb = Room.inMemoryDatabaseBuilder(mContext, ItemMaintenanceDatabase.class)
                .allowMainThreadQueries().build();

        mReminderDb = Room.inMemoryDatabaseBuilder(mContext, ItemReminderDatabase.class)
                .allowMainThreadQueries().build();

        mChecklistDb = Room.inMemoryDatabaseBuilder(mContext, ItemChecklistDatabase.class)
                .allowMainThreadQueries().build();

        mLendingDb = Room.inMemoryDatabaseBuilder(mContext, ItemLendingDatabase.class)
                .allowMainThreadQueries().build();

        mExecutorService = new DirectExecutorService();
        mNotifier = new ItemChangeNotifier();
        mCompositeDisposable = new CompositeDisposable();
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(mContext);
        } catch (IllegalStateException ignored) {
        }
        mWorkManager = WorkManager.getInstance(mContext);
        mProvider = Provider.createProvider(mContext, new TestCascadeProviderModule());

        // construct ALL SIX real module handlers against the shared notifier:
        // each subscribes the singular AND batch deleted flows on
        // construction, exactly like production (registerAsync)
        mHandlers = new ArrayList<>();
        mHandlers.add(new ItemUsageEventHandler(mProvider));
        mHandlers.add(new ItemPurchaseEventHandler(mProvider));
        mHandlers.add(new ItemMaintenanceEventHandler(mProvider));
        mHandlers.add(new ItemReminderEventHandler(mProvider));
        mHandlers.add(new ItemChecklistEventHandler(mProvider));
        mHandlers.add(new ItemLendingEventHandler(mProvider));
    }

    @After
    public void tearDown() {
        if (mHandlers != null) {
            for (ProviderDisposable handler : mHandlers) {
                handler.dispose(mContext);
            }
        }
        if (mCompositeDisposable != null) {
            mCompositeDisposable.dispose();
        }
        // best-effort shared WorkManager reset (process-shared instance)
        try {
            mWorkManager.cancelAllWork();
        } catch (Exception ignored) {
        }
        if (mAppDb != null) {
            mAppDb.close();
        }
        if (mUsageDb != null) {
            mUsageDb.close();
        }
        if (mPurchaseDb != null) {
            mPurchaseDb.close();
        }
        if (mMaintenanceDb != null) {
            mMaintenanceDb.close();
        }
        if (mReminderDb != null) {
            mReminderDb.close();
        }
        if (mChecklistDb != null) {
            mChecklistDb.close();
        }
        if (mLendingDb != null) {
            mLendingDb.close();
        }
    }

    @Test
    public void bulkDeleteCascadesChildRowsAcrossAllModuleDatabases() throws Exception {
        Date now = new Date();
        ItemState itemState = insertItemWithBaseChildren("Beans");
        long itemId = itemState.getItemId();

        // child rows in ALL six module DBs
        ItemUsage usage = new ItemUsage();
        usage.itemId = itemId;
        usage.description = "cascade usage";
        usage.amount = 1;
        usage.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usage);

        ItemPurchase purchase = new ItemPurchase();
        purchase.itemId = itemId;
        purchase.description = "cascade purchase";
        purchase.amount = 1;
        purchase.cost = new BigDecimal("9.99");
        purchase.purchaseDateTime = now;
        purchase.createdDateTime = now;
        mPurchaseDb.itemPurchaseDao().insert(purchase);

        ItemMaintenance maintenance = new ItemMaintenance();
        maintenance.itemId = itemId;
        maintenance.description = "cascade maintenance";
        maintenance.cost = new BigDecimal("19.99");
        maintenance.maintenanceDateTime = now;
        maintenance.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintenance);

        ItemReminder reminder = new ItemReminder();
        reminder.itemId = itemId;
        reminder.taskId = REMINDER_TASK_ID;
        reminder.reminderDateTime = new Date(now.getTime() + 3600000);
        reminder.message = "cascade reminder";
        mReminderDb.itemReminderDao().insertItemReminder(reminder);
        enqueueReminderWork(REMINDER_TASK_ID, reminder.id);

        ItemChecklist checklist = new ItemChecklist();
        checklist.title = "Cascade checklist";
        checklist.createdDateTime = now;
        checklist.updatedDateTime = now;
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);

        ItemChecklistItem checklistItem = new ItemChecklistItem();
        checklistItem.itemChecklistId = checklistState.getChecklistId();
        checklistItem.itemId = itemId;
        checklistItem.createdDateTime = now;
        mChecklistDb.itemChecklistDao()
                .insertItemChecklistItems(Collections.singletonList(checklistItem));

        ItemLending lending = new ItemLending();
        lending.itemId = itemId;
        lending.taskId = LENDING_TASK_ID;
        lending.borrowerName = "cascade borrower";
        lending.lendDateTime = now;
        lending.dueDateTime = new Date(now.getTime() + 3600000);
        long lendingId = mLendingDb.itemLendingDao().insert(lending);
        enqueueLendingWork(LENDING_TASK_ID, lendingId);

        // subscribe BEFORE executing: the flows are backed by PublishSubjects,
        // so a late subscriber would miss the emission
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        List<ItemState> singularDeletedEvents = new ArrayList<>();
        mCompositeDisposable.add(mNotifier.getDeletedItemsFlow()
                .subscribe(deletedEvents::add));
        mCompositeDisposable.add(mNotifier.getDeletedItemFlow()
                .subscribe(singularDeletedEvents::add));

        // the direct executor runs the command AND all six handlers inline,
        // so the whole cascade has settled when blockingGet() returns
        List<ItemState> result = new DeleteItemsCmd(mProvider)
                .delete(new ArrayList<>(Collections.singletonList(itemId)))
                .blockingGet();

        assertEquals(1, result.size());
        // the batch deleted flow fired EXACTLY ONCE for the whole bulk op,
        // and the singular deleted flow was never used
        assertEquals(1, deletedEvents.size());
        assertEquals(1, deletedEvents.get(0).size());
        assertEquals(itemId, deletedEvents.get(0).get(0).getItemId().longValue());
        assertTrue(singularDeletedEvents.isEmpty());

        // base rows wiped: item + images + tags
        assertNull(mAppDb.itemDao().findItemById(itemId));
        assertTrue(mAppDb.itemDao().findItemImagesByItemId(itemId).isEmpty());
        assertTrue(mAppDb.itemDao().findItemTagsByItemIds(
                new ArrayList<>(Collections.singletonList(itemId))).isEmpty());

        // every module table wiped
        assertTrue(mUsageDb.itemUsageDao().findAllItemUsages().isEmpty());
        assertTrue(mPurchaseDb.itemPurchaseDao().findAllItemPurchases().isEmpty());
        assertTrue(mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances().isEmpty());
        assertTrue(mReminderDb.itemReminderDao().findAllItemReminders().isEmpty());
        assertTrue(mLendingDb.itemLendingDao().findAllItemLendings().isEmpty());
        // checklist: only the join rows are wiped, the parent checklist
        // intentionally survives as an empty checklist
        assertTrue(mChecklistDb.itemChecklistDao().findAllItemChecklistItems().isEmpty());
        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(1, checklists.size());
        assertEquals("Cascade checklist", checklists.get(0).title);

        // the WorkManager side effects happen per deleted row for reminder
        // and lending
        assertTrue(AndroidTestUtils.await(() -> isTaskCancelled(REMINDER_TASK_ID)));
        assertTrue(AndroidTestUtils.await(() -> isTaskCancelled(LENDING_TASK_ID)));
    }

    @Test
    public void emptyBulkDeleteEmitsNothingAndTouchesNoRows() {
        Date now = new Date();
        ItemState itemState = insertItemWithBaseChildren("Milk");
        long itemId = itemState.getItemId();

        ItemUsage usage = new ItemUsage();
        usage.itemId = itemId;
        usage.description = "untouched usage";
        usage.amount = 1;
        usage.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usage);

        List<List<ItemState>> deletedEvents = new ArrayList<>();
        mCompositeDisposable.add(mNotifier.getDeletedItemsFlow()
                .subscribe(deletedEvents::add));

        // empty and null id lists are no-ops: nothing wiped, nothing emitted
        assertTrue(new DeleteItemsCmd(mProvider)
                .delete(new ArrayList<>()).blockingGet().isEmpty());
        assertTrue(new DeleteItemsCmd(mProvider)
                .delete(null).blockingGet().isEmpty());

        assertTrue(deletedEvents.isEmpty());
        assertNotNull(mAppDb.itemDao().findItemById(itemId));
        assertEquals(1, mUsageDb.itemUsageDao().findAllItemUsages().size());
    }

    private boolean isTaskCancelled(String taskId) {
        try {
            List<WorkInfo> workInfos = mWorkManager.getWorkInfosForUniqueWork(taskId).get();
            return !workInfos.isEmpty()
                    && workInfos.get(0).getState() == WorkInfo.State.CANCELLED;
        } catch (Exception e) {
            return false;
        }
    }

    private void enqueueReminderWork(String taskId, long reminderId) {
        // unique work the handler must cancel when the row goes away; the
        // initial delay keeps it ENQUEUED so CANCELLED is deterministic
        mWorkManager.enqueueUniqueWork(taskId, ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ItemReminderNotificationWorker.class)
                        .setInitialDelay(1, TimeUnit.HOURS)
                        .setInputData(new Data.Builder()
                                .putLong(
                                        m.co.rh.id.a_personal_stuff.item_reminder
                                                .workmanager.WorkManagerConstants
                                                .KEY_LONG_ITEM_REMINDER_ID,
                                        reminderId)
                                .build())
                        .build());
    }

    private void enqueueLendingWork(String taskId, long lendingId) {
        mWorkManager.enqueueUniqueWork(taskId, ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ItemLendingReturnNotificationWorker.class)
                        .setInitialDelay(1, TimeUnit.HOURS)
                        .setInputData(new Data.Builder()
                                .putLong(
                                        m.co.rh.id.a_personal_stuff.item_lending
                                                .workmanager.WorkManagerConstants
                                                .KEY_LONG_ITEM_LENDING_ID,
                                        lendingId)
                                .build())
                        .build());
    }

    private ItemState insertItemWithBaseChildren(String name) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        itemState.updateItem(item);
        ItemImage itemImage = new ItemImage();
        itemImage.fileName = name.toLowerCase() + "_cascade.jpg";
        List<ItemImage> itemImages = new ArrayList<>();
        itemImages.add(itemImage);
        itemState.updateItemImages(itemImages);
        ItemTag itemTag = new ItemTag();
        itemTag.tag = name.toLowerCase() + "-cascade-tag";
        itemTag.createdDateTime = new Date(0L);
        List<ItemTag> itemTags = new ArrayList<>();
        itemTags.add(itemTag);
        itemState.updateItemTags(itemTags);
        mAppDb.itemDao().insertItem(itemState);
        return itemState;
    }

    private class TestCascadeProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            // the direct executor runs the command AND the handlers inline on
            // the calling thread so the whole cascade is deterministic
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mAppDb.itemDao());
            // the SAME notifier instance the handlers subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mNotifier);
            providerRegistry.register(ItemUsageDao.class, () -> mUsageDb.itemUsageDao());
            providerRegistry.register(ItemPurchaseDao.class, () -> mPurchaseDb.itemPurchaseDao());
            providerRegistry.register(ItemMaintenanceDao.class,
                    () -> mMaintenanceDb.itemMaintenanceDao());
            providerRegistry.register(ItemReminderDao.class, () -> mReminderDb.itemReminderDao());
            providerRegistry.register(ItemChecklistDao.class,
                    () -> mChecklistDb.itemChecklistDao());
            providerRegistry.register(ItemLendingDao.class, () -> mLendingDb.itemLendingDao());
            providerRegistry.register(WorkManager.class, () -> mWorkManager);
        }
    }
}
