package m.co.rh.id.a_personal_stuff.item_reminder.provider.component;

import static org.junit.Assert.assertEquals;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.test.AndroidTestUtils;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.room.ItemReminderDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.workmanager.WorkManagerConstants;
import m.co.rh.id.a_personal_stuff.item_reminder.workmanager.worker.ItemReminderNotificationWorker;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

@RunWith(AndroidJUnit4.class)
public class ItemReminderEventHandlerTest {

    private static final String DELETED_TASK_ID = "handler-test-deleted-task";
    private static final String BATCH_TASK_ID_1 = "handler-test-batch-task-1";
    private static final String BATCH_TASK_ID_2 = "handler-test-batch-task-2";

    private Context mContext;
    private ItemReminderDatabase mDb;
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mNotifier;
    private WorkManager mWorkManager;
    private Provider mProvider;
    private ItemReminderEventHandler mHandler;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, ItemReminderDatabase.class)
                .allowMainThreadQueries().build();
        mExecutorService = Executors.newSingleThreadExecutor();
        mNotifier = new ItemChangeNotifier();
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(mContext);
        } catch (IllegalStateException ignored) {
        }
        mWorkManager = WorkManager.getInstance(mContext);
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
        mHandler = new ItemReminderEventHandler(mProvider);
    }

    @After
    public void tearDown() throws InterruptedException {
        if (mHandler != null) {
            mHandler.dispose(mContext);
        }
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
        if (mDb != null) {
            mDb.close();
        }
        // best-effort shared WorkManager reset (process-shared instance)
        try {
            mWorkManager.cancelAllWork();
        } catch (Exception ignored) {
        }
    }

    @Test
    public void deletedItemEventDeletesReminderRowsAndCancelsWork() throws Exception {
        long deletedItemId = 1L;
        long survivingItemId = 2L;
        Date now = new Date();

        ItemReminder deletedReminder = new ItemReminder();
        deletedReminder.itemId = deletedItemId;
        deletedReminder.taskId = DELETED_TASK_ID;
        deletedReminder.reminderDateTime = new Date(now.getTime() + 3600000);
        deletedReminder.message = "deleted reminder";
        mDb.itemReminderDao().insertItemReminder(deletedReminder);

        // unique work the handler must cancel when the row goes away; the
        // initial delay keeps it ENQUEUED so CANCELLED is deterministic
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ItemReminderNotificationWorker.class)
                .setInitialDelay(1, TimeUnit.HOURS)
                .setInputData(new Data.Builder()
                        .putLong(WorkManagerConstants.KEY_LONG_ITEM_REMINDER_ID, deletedReminder.id)
                        .build())
                .build();
        mWorkManager.enqueueUniqueWork(DELETED_TASK_ID, ExistingWorkPolicy.KEEP, request);

        ItemReminder survivingReminder = new ItemReminder();
        survivingReminder.itemId = survivingItemId;
        survivingReminder.taskId = "handler-test-surviving-task";
        survivingReminder.reminderDateTime = new Date(now.getTime() + 3600000);
        survivingReminder.message = "surviving reminder";
        mDb.itemReminderDao().insertItemReminder(survivingReminder);

        mNotifier.itemDeleted(deletedItemState(deletedItemId));

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() -> mDb.itemReminderDao().findItemReminderByItemId(deletedItemId).isEmpty()));
        // other items' rows survive untouched
        assertEquals(1, mDb.itemReminderDao().findItemReminderByItemId(survivingItemId).size());
        // the unique work of the deleted reminder is cancelled by the handler
        assertTrue(AndroidTestUtils.await(() -> isTaskCancelled(DELETED_TASK_ID)));
    }

    @Test
    public void deletedItemsEventDeletesReminderRowsAndCancelsWorkForWholeBatch() throws Exception {
        long firstItemId = 1L;
        long secondItemId = 3L;
        Date now = new Date();

        ItemReminder firstReminder = new ItemReminder();
        firstReminder.itemId = firstItemId;
        firstReminder.taskId = BATCH_TASK_ID_1;
        firstReminder.reminderDateTime = new Date(now.getTime() + 3600000);
        firstReminder.message = "first batch reminder";
        mDb.itemReminderDao().insertItemReminder(firstReminder);

        ItemReminder secondReminder = new ItemReminder();
        secondReminder.itemId = secondItemId;
        secondReminder.taskId = BATCH_TASK_ID_2;
        secondReminder.reminderDateTime = new Date(now.getTime() + 3600000);
        secondReminder.message = "second batch reminder";
        mDb.itemReminderDao().insertItemReminder(secondReminder);

        // unique work per reminder that the handler must cancel when the
        // rows go away; the initial delay keeps them ENQUEUED so CANCELLED
        // is deterministic
        mWorkManager.enqueueUniqueWork(BATCH_TASK_ID_1, ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ItemReminderNotificationWorker.class)
                        .setInitialDelay(1, TimeUnit.HOURS)
                        .setInputData(new Data.Builder()
                                .putLong(WorkManagerConstants.KEY_LONG_ITEM_REMINDER_ID,
                                        firstReminder.id)
                                .build())
                        .build());
        mWorkManager.enqueueUniqueWork(BATCH_TASK_ID_2, ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ItemReminderNotificationWorker.class)
                        .setInitialDelay(1, TimeUnit.HOURS)
                        .setInputData(new Data.Builder()
                                .putLong(WorkManagerConstants.KEY_LONG_ITEM_REMINDER_ID,
                                        secondReminder.id)
                                .build())
                        .build());

        // one batch emission (once per bulk delete) whose ids include one
        // with NO reminder rows at all: the bulk wipe must tolerate it
        List<ItemState> batch = new ArrayList<>(Arrays.asList(
                deletedItemState(firstItemId),
                deletedItemState(secondItemId),
                deletedItemState(5L)));

        mNotifier.itemsDeleted(batch);

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() ->
                mDb.itemReminderDao().findAllItemReminders().isEmpty()));
        // the unique work of EVERY deleted reminder is cancelled by the
        // handler, one cancellation per row
        assertTrue(AndroidTestUtils.await(() -> isTaskCancelled(BATCH_TASK_ID_1)));
        assertTrue(AndroidTestUtils.await(() -> isTaskCancelled(BATCH_TASK_ID_2)));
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

    private ItemState deletedItemState(long itemId) {
        Item item = new Item();
        item.id = itemId;
        item.name = "deleted item " + itemId;
        ItemState itemState = new ItemState();
        itemState.updateItem(item);
        return itemState;
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemChangeNotifier.class, () -> mNotifier);
            providerRegistry.register(ItemReminderDao.class, () -> mDb.itemReminderDao());
            providerRegistry.register(WorkManager.class, () -> mWorkManager);
        }
    }
}
