package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao.QueryOrderBy;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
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
 * Component tests for {@link SetItemsLocationCmd} against a REAL in-memory
 * AppDatabase: the move/clear persistence, the updated_date_time bump, the
 * &gt;500-id chunking and - the command's defining contract - the POST-WRITE
 * payload freshness (the emitted states must carry the NEW location, not a
 * pre-write snapshot), all on a REAL {@link ItemChangeNotifier} shared with
 * the command.
 */
@RunWith(AndroidJUnit4.class)
public class SetItemsLocationCmdTest {

    private Context mContext;
    private AppDatabase mDb;
    private ExecutorService mExecutorService;
    private Provider mProvider;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ItemChangeNotifier mItemChangeNotifier;
    private CompositeDisposable mCompositeDisposable;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mDb.itemDao();
        mItemLocationDao = mDb.itemLocationDao();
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
    public void moveBatchPersistsLocationAndEmitsFreshStates() {
        ItemLocation garage = insertLocation("Garage");
        ItemLocation shelf = insertLocation("Shelf");
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItem("Beans", garage.id).getItemId(),
                insertItem("Milk", garage.id).getItemId()));
        // epoch timestamps set BEFORE the insert keep the comparison
        // deterministic: "now" is always strictly after them, with no
        // same-millisecond race against the insert
        Date updatedDateTimeAfterInsert =
                mItemDao.findItemById(itemIds.get(0)).updatedDateTime;

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            SetItemsLocationCmd setItemsLocationCmd = new SetItemsLocationCmd(mProvider);
            // the direct executor runs the command inline, so the emissions
            // have already happened when blockingGet() returns
            List<ItemState> result = setItemsLocationCmd
                    .move(itemIds, shelf.id).blockingGet();

            // the move is persisted
            for (Long itemId : itemIds) {
                assertEquals(shelf.id, mItemDao.findItemById(itemId).locationId);
            }
            // the bulk UPDATE bumps updated_date_time in the same statement
            // as the move
            assertTrue(mItemDao.findItemById(itemIds.get(0)).updatedDateTime
                    .after(updatedDateTimeAfterInsert));

            // exactly ONE batch emission carrying every moved state
            assertEquals(1, updatedEvents.size());
            assertEquals(2, updatedEvents.get(0).size());
            Set<Long> emittedIds = new HashSet<>();
            for (ItemState itemState : updatedEvents.get(0)) {
                emittedIds.add(itemState.getItemId());
            }
            assertEquals(new HashSet<>(itemIds), emittedIds);
            // POST-WRITE PAYLOAD FRESHNESS: the emitted states carry the NEW
            // location - both the raw column and the resolved ItemLocation
            // row (a pre-write payload would render stale location
            // breadcrumbs)
            assertEquals(2, result.size());
            for (ItemState itemState : updatedEvents.get(0)) {
                assertEquals(shelf.id, itemState.getItem().locationId);
                assertNotNull(itemState.getItemLocation());
                assertEquals("Shelf", itemState.getItemLocation().name);
            }
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void moveBatchWithNullLocationIdClearsLocationsAndEmitsFreshStates() {
        ItemLocation garage = insertLocation("Garage");
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItem("Beans", garage.id).getItemId(),
                insertItem("Milk", garage.id).getItemId()));

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            SetItemsLocationCmd setItemsLocationCmd = new SetItemsLocationCmd(mProvider);
            List<ItemState> result = setItemsLocationCmd
                    .move(itemIds, null).blockingGet();

            // the clear is persisted
            for (Long itemId : itemIds) {
                assertNull(mItemDao.findItemById(itemId).locationId);
            }
            assertEquals(1, updatedEvents.size());
            assertEquals(2, updatedEvents.get(0).size());
            // POST-WRITE PAYLOAD FRESHNESS: the emitted states are
            // locationless - the raw column is null and no location resolved
            assertEquals(2, result.size());
            for (ItemState itemState : updatedEvents.get(0)) {
                assertNull(itemState.getItem().locationId);
                assertNull(itemState.getItemLocation());
            }
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void moveBatchBeyondChunkSizeMovesAll() {
        ItemLocation shelf = insertLocation("Shelf");
        // 601 ids straddle the 500/101 chunk boundary: every id must be
        // written through BOTH chunks yet the emission must stay ONE list
        int itemCount = 601;
        List<Long> itemIds = new ArrayList<>(itemCount);
        for (int i = 0; i < itemCount; i++) {
            itemIds.add(insertItem("Bulk " + i, null).getItemId());
        }

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            SetItemsLocationCmd setItemsLocationCmd = new SetItemsLocationCmd(mProvider);
            List<ItemState> result = setItemsLocationCmd
                    .move(itemIds, shelf.id).blockingGet();

            assertEquals(itemCount, result.size());
            // ONE batch emission covering the whole chunked write, every
            // payload carrying the NEW location
            assertEquals(1, updatedEvents.size());
            assertEquals(itemCount, updatedEvents.get(0).size());
            for (ItemState itemState : updatedEvents.get(0)) {
                assertEquals(shelf.id, itemState.getItem().locationId);
            }
            // every row of BOTH chunks is persisted in the target location
            assertEquals(itemCount, mItemDao.findItemIdsByLocationIds(
                    new ArrayList<>(Collections.singletonList(shelf.id))).size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void moveBatchEmptyListIsNoOpWithoutEmission() {
        List<Long> itemIds = new ArrayList<>(Collections.singletonList(
                insertItem("Beans", null).getItemId()));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            SetItemsLocationCmd setItemsLocationCmd = new SetItemsLocationCmd(mProvider);
            assertTrue(setItemsLocationCmd.move(new ArrayList<>(), 1L).blockingGet().isEmpty());
            assertTrue(setItemsLocationCmd.move(null, 1L).blockingGet().isEmpty());

            // nothing changed, nothing published
            assertTrue(updatedEvents.isEmpty());
            assertNull(mItemDao.findItemById(itemIds.get(0)).locationId);
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void moveBatchWithFailingDaoEmitsNothingAndLeavesStateUntouched() {
        ItemLocation garage = insertLocation("Garage");
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItem("Beans", garage.id).getItemId(),
                insertItem("Milk", garage.id).getItemId()));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            // the failing-dao cmd turns the next bulk move into a forced
            // write failure (see FailingSetLocationDao) - the reads
            // delegate to the REAL dao and the DB itself stays open
            SetItemsLocationCmd setItemsLocationCmd = failingDaoSetItemsLocationCmd();
            Throwable thrown = null;
            try {
                setItemsLocationCmd.move(itemIds,
                        insertLocation("Shelf").id).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("move must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing
            assertTrue(updatedEvents.isEmpty());
            // no state corruption: both items keep their OLD location
            for (Long itemId : itemIds) {
                assertEquals(garage.id, mItemDao.findItemById(itemId).locationId);
            }
        } finally {
            disposables.dispose();
        }
    }

    private ItemLocation insertLocation(String name) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        mItemLocationDao.insertLocation(itemLocation);
        return itemLocation;
    }

    private ItemState insertItem(String name, Long locationId) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        item.locationId = locationId;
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
     * Builds a {@link SetItemsLocationCmd} wired to a
     * {@link FailingSetLocationDao}: identical wiring to the real provider
     * except ItemDao resolves to the failure-injecting stub. The REAL
     * in-memory DB stays open throughout.
     */
    private SetItemsLocationCmd failingDaoSetItemsLocationCmd() {
        return new SetItemsLocationCmd(
                Provider.createProvider(mContext, new FailingDaoTestProviderModule()));
    }

    /**
     * Provider module for {@link #failingDaoSetItemsLocationCmd()}: the same
     * registrations as {@link TestProviderModule} but ItemDao resolves to
     * the failure-injecting stub.
     */
    private class FailingDaoTestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, FailingSetLocationDao::new);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * DAO whose bulk location write always throws - the reads delegate to
     * the REAL dao so the payload re-fetch succeeds and the failure lands
     * exactly on the write path.
     */
    private class FailingSetLocationDao extends UnsupportedItemDao {
        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        protected int setLocationIdByIdsChunk(List<Long> itemIds, Long locationId,
                                              Date updatedDateTime) {
            throw new IllegalStateException("Forced DB write failure");
        }
    }
}
