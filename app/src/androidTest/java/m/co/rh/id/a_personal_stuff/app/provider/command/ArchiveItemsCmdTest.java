package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * Component tests for {@link ArchiveItemsCmd} against a REAL in-memory
 * AppDatabase: flag persistence, the active-only query exclusion, the
 * updated_date_time bump and the &gt;500-id chunking all run through actual
 * Room SQL, while the emissions are observed on a REAL
 * {@link ItemChangeNotifier} shared with the command. The hard safety
 * properties pinned here: a bulk archive/unarchive emits ONCE on its batch
 * flow, NEVER on the deleted flows (singular or batch), and a failed write
 * publishes nothing.
 */
@RunWith(AndroidJUnit4.class)
public class ArchiveItemsCmdTest {

    private static final String DELETED_FLOW_MESSAGE =
            "ArchiveItemsCmd must NEVER emit on the deleted flows: the module"
                    + " event handlers wipe the items' child data on those flows";

    private Context mContext;
    private AppDatabase mDb;
    private ExecutorService mExecutorService;
    private Provider mProvider;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;
    private CompositeDisposable mCompositeDisposable;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mDb.itemDao();
        mExecutorService = new DirectExecutorService();
        // ONE notifier instance per test, shared by the command and the
        // test's subscriptions
        mItemChangeNotifier = new ItemChangeNotifier();
        mCompositeDisposable = new CompositeDisposable();
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
    }

    @After
    public void tearDown() {
        if (mCompositeDisposable != null) {
            mCompositeDisposable.dispose();
        }
        if (mDb != null) {
            mDb.close();
        }
    }

    @Test
    public void archiveBatchPersistsFlagsAndEmitsOnlyBatchArchivedFlow() {
        List<Long> itemIds = insertItems(3);
        // subscribe BEFORE executing: the flows are backed by PublishSubjects,
        // so a late subscriber would miss the emission
        List<List<ItemState>> archivedEvents = new ArrayList<>();
        List<List<ItemState>> unarchivedEvents = new ArrayList<>();
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        List<ItemState> singularDeletedEvents = new ArrayList<>();
        List<ItemState> anyChangeEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));
            disposables.add(mItemChangeNotifier.getUnarchivedItemsFlow()
                    .subscribe(unarchivedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(singularDeletedEvents::add));
            disposables.add(mItemChangeNotifier.getAnyItemChangeFlow()
                    .subscribe(anyChangeEvents::add));

            ArchiveItemsCmd archiveItemsCmd = new ArchiveItemsCmd(mProvider);
            // the direct executor runs the command inline, so the emissions
            // have already happened when blockingGet() returns
            List<ItemState> result = archiveItemsCmd.archive(itemIds).blockingGet();

            assertEquals(3, result.size());
            for (ItemState itemState : result) {
                assertTrue(itemState.isArchived());
            }
            // the flags are persisted, not just patched in memory
            for (Long itemId : itemIds) {
                Item persistedItem = mItemDao.findItemById(itemId);
                assertNotNull(persistedItem);
                assertTrue(persistedItem.archived);
            }
            // the active-only query excludes all archived rows
            assertTrue(mItemDao.findItemStateWithLimit(10, null).isEmpty());

            // exactly ONE batch emission carrying every archived state
            assertEquals(1, archivedEvents.size());
            assertEquals(3, archivedEvents.get(0).size());
            Set<Long> emittedIds = new HashSet<>();
            for (ItemState itemState : archivedEvents.get(0)) {
                emittedIds.add(itemState.getItemId());
            }
            assertEquals(new HashSet<>(itemIds), emittedIds);
            assertTrue(unarchivedEvents.isEmpty());
            // the critical safety constraint: no deleted-flow emission of
            // either kind
            assertTrue(DELETED_FLOW_MESSAGE, deletedEvents.isEmpty());
            assertTrue(DELETED_FLOW_MESSAGE, singularDeletedEvents.isEmpty());
            // exactly one flattened change per item: the batch emission,
            // merged
            assertEquals(3, anyChangeEvents.size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void unarchiveBatchRestoresFlagsAndEmitsOnlyBatchUnarchivedFlow() {
        List<Long> itemIds = insertItems(2);
        List<List<ItemState>> archivedEvents = new ArrayList<>();
        List<List<ItemState>> unarchivedEvents = new ArrayList<>();
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));
            disposables.add(mItemChangeNotifier.getUnarchivedItemsFlow()
                    .subscribe(unarchivedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            ArchiveItemsCmd archiveItemsCmd = new ArchiveItemsCmd(mProvider);
            archiveItemsCmd.archive(itemIds).blockingGet();
            List<ItemState> result = archiveItemsCmd.unarchive(itemIds).blockingGet();

            // the flags are restored in memory AND in the database
            for (ItemState itemState : result) {
                assertFalse(itemState.isArchived());
            }
            for (Long itemId : itemIds) {
                Item persistedItem = mItemDao.findItemById(itemId);
                assertNotNull(persistedItem);
                assertFalse(persistedItem.archived);
            }
            // the items reappear in the active-only query
            assertEquals(2, mItemDao.findItemStateWithLimit(10, null).size());

            assertEquals(1, unarchivedEvents.size());
            assertEquals(2, unarchivedEvents.get(0).size());
            // one archived emission from the archive step, nothing on the
            // deleted flow
            assertEquals(1, archivedEvents.size());
            assertTrue(DELETED_FLOW_MESSAGE, deletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void archiveBatchBumpsUpdatedDateTime() {
        // epoch timestamps set BEFORE the insert keep the comparison
        // deterministic: "now" is always strictly after them, with no
        // same-millisecond race against the insert
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = "Rice";
        item.amount = 1;
        item.createdDateTime = new Date(0L);
        item.updatedDateTime = new Date(0L);
        itemState.updateItem(item);
        mItemDao.insertItem(itemState);
        Date updatedDateTimeAfterInsert =
                mItemDao.findItemById(itemState.getItemId()).updatedDateTime;
        assertEquals(new Date(0L), updatedDateTimeAfterInsert);

        List<List<ItemState>> archivedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));

            ArchiveItemsCmd archiveItemsCmd = new ArchiveItemsCmd(mProvider);
            archiveItemsCmd.archive(
                    new ArrayList<>(Collections.singletonList(itemState.getItemId()))).blockingGet();

            // the bulk UPDATE bumps updated_date_time in the same statement as
            // the flag - the archived list sorts on it
            Item persistedItem = mItemDao.findItemById(itemState.getItemId());
            assertNotNull(persistedItem.updatedDateTime);
            assertTrue(persistedItem.updatedDateTime.after(updatedDateTimeAfterInsert));
            // the bump comes from the update, the creation timestamp is untouched
            assertEquals(new Date(0L), persistedItem.createdDateTime);
            // the payload mirrors the persisted row: its updatedDateTime is
            // the post-write value (strictly after the pre-write baseline),
            // not the stale pre-write snapshot
            assertEquals(1, archivedEvents.size());
            ItemState payload = archivedEvents.get(0).get(0);
            assertEquals(itemState.getItemId(), payload.getItemId());
            assertTrue(payload.getItem().updatedDateTime.after(updatedDateTimeAfterInsert));
            assertEquals(persistedItem.updatedDateTime, payload.getItem().updatedDateTime);
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void archiveBatchBeyondChunkSizeArchivesAllAndEmitsAllStates() {
        // 601 ids straddle the 500/101 chunk boundary: every id must be
        // written through BOTH chunks yet the emission must stay ONE list
        int itemCount = 601;
        List<Long> itemIds = new ArrayList<>(itemCount);
        for (int i = 0; i < itemCount; i++) {
            itemIds.add(insertItem("Bulk " + i).getItemId());
        }

        List<List<ItemState>> archivedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));

            ArchiveItemsCmd archiveItemsCmd = new ArchiveItemsCmd(mProvider);
            List<ItemState> result = archiveItemsCmd.archive(itemIds).blockingGet();

            assertEquals(itemCount, result.size());
            // ONE batch emission covering the whole chunked write
            assertEquals(1, archivedEvents.size());
            assertEquals(itemCount, archivedEvents.get(0).size());
            Set<Long> emittedIds = new HashSet<>();
            for (ItemState itemState : archivedEvents.get(0)) {
                emittedIds.add(itemState.getItemId());
                // subscribers get their own copies
                assertNotSame(result.get(0), itemState);
            }
            assertEquals(new HashSet<>(itemIds), emittedIds);
            // every row of BOTH chunks is persisted archived (via the
            // archive-aware id lookups: 601 on the archived side, none on
            // the active side)
            assertEquals(itemCount, mItemDao.findAllItemIds(true).size());
            assertTrue(mItemDao.findAllItemIds(false).isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void archiveBatchEmptyListIsNoOpWithoutEmission() {
        List<Long> itemIds = insertItems(1);
        List<List<ItemState>> archivedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));

            ArchiveItemsCmd archiveItemsCmd = new ArchiveItemsCmd(mProvider);
            assertTrue(archiveItemsCmd.archive(new ArrayList<>()).blockingGet().isEmpty());
            assertTrue(archiveItemsCmd.archive(null).blockingGet().isEmpty());

            // nothing changed, nothing published
            assertTrue(archivedEvents.isEmpty());
            assertFalse(mItemDao.findItemById(itemIds.get(0)).archived);
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void archiveBatchWithFailingDaoEmitsNothingAndLeavesStateUntouched() {
        List<Long> itemIds = insertItems(2);
        List<List<ItemState>> archivedEvents = new ArrayList<>();
        List<List<ItemState>> unarchivedEvents = new ArrayList<>();
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));
            disposables.add(mItemChangeNotifier.getUnarchivedItemsFlow()
                    .subscribe(unarchivedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            // the failing-dao cmd turns the next bulk UPDATE into a forced
            // write failure (see FailingArchiveDao) - the reads delegate to
            // the REAL dao and the DB itself stays open
            ArchiveItemsCmd archiveItemsCmd = failingDaoArchiveItemsCmd();
            Throwable thrown = null;
            try {
                archiveItemsCmd.archive(itemIds).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("archive must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing on any flow
            assertTrue(archivedEvents.isEmpty());
            assertTrue(unarchivedEvents.isEmpty());
            assertTrue(DELETED_FLOW_MESSAGE, deletedEvents.isEmpty());
            // no state corruption: both rows stay active
            for (Long itemId : itemIds) {
                assertFalse(mItemDao.findItemById(itemId).archived);
            }
            assertEquals(2, mItemDao.findItemStateWithLimit(10, null).size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void archiveBatchMultiChunkFailureRollsBackEveryChunkAndEmitsNothing() {
        // pins the all-or-nothing contract ACROSS the chunk boundary: 601
        // ids produce TWO setArchivedByIdsChunk writes inside ONE ItemDao
        // @Transaction - when the SECOND chunk's write throws, the FIRST
        // chunk's write (which joined the same transaction) rolls back
        // with it, so zero rows end up archived and nothing is emitted
        int itemCount = 601;
        List<Long> itemIds = new ArrayList<>(itemCount);
        for (int i = 0; i < itemCount; i++) {
            itemIds.add(insertItem("Bulk " + i).getItemId());
        }
        List<List<ItemState>> archivedEvents = new ArrayList<>();
        List<List<ItemState>> unarchivedEvents = new ArrayList<>();
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getArchivedItemsFlow()
                    .subscribe(archivedEvents::add));
            disposables.add(mItemChangeNotifier.getUnarchivedItemsFlow()
                    .subscribe(unarchivedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            ArchiveItemsCmd archiveItemsCmd = failingDaoArchiveItemsCmd(
                    new StatefulFailingArchiveDao());
            Throwable thrown = null;
            try {
                archiveItemsCmd.archive(itemIds).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("archive must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing on any flow
            assertTrue(archivedEvents.isEmpty());
            assertTrue(unarchivedEvents.isEmpty());
            assertTrue(DELETED_FLOW_MESSAGE, deletedEvents.isEmpty());
            // NOTHING was archived: the joined first-chunk write rolled
            // back with the rest, all 601 rows stay active
            assertTrue(mItemDao.findAllItemIds(true).isEmpty());
            assertEquals(itemCount, mItemDao.findAllItemIds(false).size());
        } finally {
            disposables.dispose();
        }
    }

    private List<Long> insertItems(int count) {
        List<Long> itemIds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            itemIds.add(insertItem("Item " + i).getItemId());
        }
        return itemIds;
    }

    private ItemState insertItem(String name) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        itemState.updateItem(item);
        mItemDao.insertItem(itemState);
        return itemState;
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            // the direct executor runs the command inline on the calling
            // thread so the notifier emissions are deterministic without
            // latches
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * Builds an {@link ArchiveItemsCmd} wired to a {@link FailingArchiveDao}:
     * identical wiring to the real provider except ItemDao resolves to the
     * failure-injecting stub. The REAL in-memory DB stays open throughout.
     */
    private ArchiveItemsCmd failingDaoArchiveItemsCmd() {
        return failingDaoArchiveItemsCmd(new FailingArchiveDao());
    }

    /**
     * Overload for stateful failure injection: the caller supplies the
     * exact stub instance.
     */
    private ArchiveItemsCmd failingDaoArchiveItemsCmd(ItemDao itemDaoOverride) {
        return new ArchiveItemsCmd(
                Provider.createProvider(mContext, new FailingDaoTestProviderModule(itemDaoOverride)));
    }

    /**
     * Provider module for the failing-dao cmd: the same registrations as
     * {@link TestProviderModule} but ItemDao resolves to the supplied
     * failure-injecting stub.
     */
    private class FailingDaoTestProviderModule implements ProviderModule {
        private final ItemDao mItemDaoOverride;

        FailingDaoTestProviderModule(ItemDao itemDaoOverride) {
            mItemDaoOverride = itemDaoOverride;
        }

        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDaoOverride);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * Stateful failure injection for the multi-chunk all-or-nothing
     * contract: the stub replicates Room's @Transaction wrapper around the
     * inherited {@link ItemDao#setArchivedStatesByIds} body on the REAL
     * database (this stub never reaches Room's annotation processor, so
     * the generated wrapper does not exist for it) - the FIRST chunk write
     * joins that outer transaction, the SECOND throws, and the open
     * transaction rolls both chunks back. The reads delegate to the REAL
     * dao so the payload fetch succeeds.
     */
    private class StatefulFailingArchiveDao extends UnsupportedItemDao {
        private int mChunkWriteCalls;

        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          ItemDao.QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        public List<ItemState> setArchivedStatesByIds(List<Long> itemIds, boolean archived,
                                                      Date now) {
            mDb.beginTransaction();
            try {
                List<ItemState> itemStates =
                        super.setArchivedStatesByIds(itemIds, archived, now);
                mDb.setTransactionSuccessful();
                return itemStates;
            } finally {
                mDb.endTransaction();
            }
        }

        @Override
        protected int setArchivedByIdsChunk(List<Long> itemIds, boolean archived,
                                            Date updatedDateTime) {
            mChunkWriteCalls++;
            if (mChunkWriteCalls == 1) {
                // joins the outer transaction: the real dao's own
                // @Transaction nests inside it, so the rollback undoes it
                return mItemDao.setArchivedByIds(itemIds, archived, updatedDateTime);
            }
            throw new IllegalStateException("Forced DB write failure");
        }
    }

    /**
     * DAO whose bulk archive write always throws - the reads delegate to
     * the REAL dao so the payload fetch succeeds and the failure lands
     * exactly on the write path.
     */
    private class FailingArchiveDao extends UnsupportedItemDao {
        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          ItemDao.QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        protected int setArchivedByIdsChunk(List<Long> itemIds, boolean archived,
                                            Date updatedDateTime) {
            throw new IllegalStateException("Forced DB write failure");
        }
    }
}
