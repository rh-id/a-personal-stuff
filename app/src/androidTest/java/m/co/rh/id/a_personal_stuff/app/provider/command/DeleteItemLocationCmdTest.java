package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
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
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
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
 * Component tests for {@link DeleteItemLocationCmd} against a REAL
 * in-memory AppDatabase and a REAL shared {@link ItemChangeNotifier}.
 * Pins the two hard properties of a location delete: (1) the deleted
 * location is broadcast with its pre-delete snapshot on the deleted-
 * LOCATION flow, and every item that was unlocated by the transaction is
 * broadcast INDIVIDUALLY on the UPDATED item flow with a re-fetched state;
 * (2) the deleted ITEM flow must stay COMPLETELY silent - that flow means
 * "item + all module child data wiped" and the module event handlers would
 * destroy the unlocated items' child data (same invariant as
 * {@link ArchiveItemCmdTest}, see ArchiveItemCmd's javadoc). The failed-
 * write test uses {@link FailingItemLocationDao}, a stub whose
 * deleteLocation always throws (same rationale as ArchiveItemCmdTest's
 * FailingItemDao: Room lazily re-opens a closed in-memory DB, so a close
 * cannot force a write failure).
 */
@RunWith(AndroidJUnit4.class)
public class DeleteItemLocationCmdTest {

    private static final String DELETED_ITEM_FLOW_MESSAGE =
            "DeleteItemLocationCmd must NEVER emit on getDeletedItemFlow():"
                    + " unlocated items still exist with all of their child data";

    private Context mContext;
    private AppDatabase mDb;
    private ExecutorService mExecutorService;
    private Provider mProvider;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ItemLocationDao mFailingItemLocationDao;
    private ItemChangeNotifier mItemChangeNotifier;
    private CompositeDisposable mCompositeDisposable;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mDb.itemDao();
        mItemLocationDao = mDb.itemLocationDao();
        mFailingItemLocationDao = new FailingItemLocationDao();
        mExecutorService = new DirectExecutorService();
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

    private ItemLocation insertLocation(String name, Long parentLocationId) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        itemLocation.parentLocationId = parentLocationId;
        mItemLocationDao.insertLocation(itemLocation);
        return itemLocation;
    }

    /**
     * Inserts an item straight into the location with a epoch
     * updated_date_time so the freshness bump is deterministic.
     */
    private ItemState insertItemIntoLocation(String name, Long locationId) {
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        item.createdDateTime = new Date(0L);
        item.updatedDateTime = new Date(0L);
        item.locationId = locationId;
        ItemState itemState = new ItemState();
        itemState.updateItem(item);
        mItemDao.insertItem(itemState);
        return itemState;
    }

    @Test
    public void deleteEmitsLocationDeletedSnapshotAndItemUpdatedForEachUnlocatedItem() {
        ItemLocation root = insertLocation("Root", null);
        ItemLocation child = insertLocation("Child", root.id);
        ItemState firstInRoot = insertItemIntoLocation("first", root.id);
        ItemState secondInRoot = insertItemIntoLocation("second", root.id);
        ItemState inChild = insertItemIntoLocation("in-child", child.id);

        List<ItemLocation> deletedLocationEvents = new ArrayList<>();
        List<ItemLocation> addedLocationEvents = new ArrayList<>();
        List<ItemLocation> updatedLocationEvents = new ArrayList<>();
        List<ItemState> itemUpdatedEvents = new ArrayList<>();
        List<ItemState> itemDeletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                    .subscribe(deletedLocationEvents::add));
            disposables.add(mItemChangeNotifier.getAddedItemLocationFlow()
                    .subscribe(addedLocationEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedLocationEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemFlow()
                    .subscribe(itemUpdatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(itemDeletedEvents::add));

            ItemLocation result = new DeleteItemLocationCmd(mProvider)
                    .execute(root).blockingGet();

            assertEquals(root.id, result.id);
            // the location row is gone, its child was promoted to ROOT
            assertNull(mItemLocationDao.findItemLocationById(root.id));
            ItemLocation promotedChild =
                    mItemLocationDao.findItemLocationById(child.id);
            assertNotNull(promotedChild);
            assertNull(promotedChild.parentLocationId);
            // the root's items are unlocated with the freshness bump
            Item unlocatedFirst = mItemDao.findItemById(firstInRoot.getItemId());
            assertNull(unlocatedFirst.locationId);
            assertTrue(unlocatedFirst.updatedDateTime.after(new Date(0L)));
            assertEquals(new Date(0L), unlocatedFirst.createdDateTime);
            assertNull(mItemDao.findItemById(secondInRoot.getItemId()).locationId);
            // the child location's item is NOT unlocated (its location was
            // only promoted, not deleted)
            assertEquals(child.id,
                    mItemDao.findItemById(inChild.getItemId()).locationId);

            // the deleted-location flow carries the PRE-DELETE snapshot as a
            // clone (the caller's instance, mutated by nobody, keeps its data)
            assertEquals(1, deletedLocationEvents.size());
            ItemLocation deletedEmission = deletedLocationEvents.get(0);
            assertNotSame(root, deletedEmission);
            assertEquals(root.id, deletedEmission.id);
            assertEquals("Root", deletedEmission.name);
            assertNull(deletedEmission.parentLocationId);
            assertTrue(addedLocationEvents.isEmpty());
            assertTrue(updatedLocationEvents.isEmpty());

            // EXACTLY the two unlocated items, re-fetched as full states
            assertEquals(2, itemUpdatedEvents.size());
            for (ItemState itemState : itemUpdatedEvents) {
                assertNull(itemState.getItem().locationId);
                assertNotSame(firstInRoot, itemState);
                assertNotSame(secondInRoot, itemState);
            }
            // the critical safety constraint
            assertTrue(DELETED_ITEM_FLOW_MESSAGE, itemDeletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void deleteLocationWithNoItemsEmitsOnlyTheLocationDeletedEvent() {
        ItemLocation lonely = insertLocation("Lonely", null);

        List<ItemLocation> deletedLocationEvents = new ArrayList<>();
        List<ItemState> itemUpdatedEvents = new ArrayList<>();
        List<ItemState> itemDeletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                    .subscribe(deletedLocationEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemFlow()
                    .subscribe(itemUpdatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(itemDeletedEvents::add));

            new DeleteItemLocationCmd(mProvider).execute(lonely).blockingGet();

            assertNull(mItemLocationDao.findItemLocationById(lonely.id));
            assertEquals(1, deletedLocationEvents.size());
            assertTrue(itemUpdatedEvents.isEmpty());
            assertTrue(DELETED_ITEM_FLOW_MESSAGE, itemDeletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void deleteMidTreeLocationPromotesChildrenToDeletedParent() {
        ItemLocation root = insertLocation("Root", null);
        ItemLocation mid = insertLocation("Mid", root.id);
        ItemLocation leaf = insertLocation("Leaf", mid.id);
        insertItemIntoLocation("mid-item", mid.id);

        List<ItemState> itemUpdatedEvents = new ArrayList<>();
        List<ItemState> itemDeletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemFlow()
                    .subscribe(itemUpdatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(itemDeletedEvents::add));

            new DeleteItemLocationCmd(mProvider).execute(mid).blockingGet();

            // leaf hangs under root now; mid's item is unlocated
            assertEquals(root.id,
                    mItemLocationDao.findItemLocationById(leaf.id).parentLocationId);
            assertNull(mItemDao.findItemById(findItemIdByName("mid-item")).locationId);
            // root itself and its (nonexistent) items were not touched
            assertNotNull(mItemLocationDao.findItemLocationById(root.id));
            assertEquals(1, itemUpdatedEvents.size());
            assertTrue(DELETED_ITEM_FLOW_MESSAGE, itemDeletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void failedWriteEmitsNothing() {
        ItemLocation root = insertLocation("Root", null);
        insertItemIntoLocation("root-item", root.id);

        List<ItemLocation> deletedLocationEvents = new ArrayList<>();
        List<ItemState> itemUpdatedEvents = new ArrayList<>();
        List<ItemState> itemDeletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                    .subscribe(deletedLocationEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemFlow()
                    .subscribe(itemUpdatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(itemDeletedEvents::add));

            DeleteItemLocationCmd failingCmd = new DeleteItemLocationCmd(
                    Provider.createProvider(mContext, new FailingDaoTestProviderModule()));
            Throwable thrown = null;
            try {
                failingCmd.execute(root).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("delete must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // the real DB row is untouched by the failed command
            assertNotNull(mItemLocationDao.findItemLocationById(root.id));
            // a failed write publishes nothing on any flow
            assertTrue(deletedLocationEvents.isEmpty());
            assertTrue(itemUpdatedEvents.isEmpty());
            assertTrue(DELETED_ITEM_FLOW_MESSAGE, itemDeletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    private long findItemIdByName(String name) {
        for (Item item : mItemDao.findAllItems()) {
            if (name.equals(item.name)) {
                return item.id;
            }
        }
        throw new AssertionError("item not found: " + name);
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            providerRegistry.register(ItemLocationDao.class, () -> mItemLocationDao);
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * Provider module for the failed-write test: same registrations as
     * {@link TestProviderModule} but ItemLocationDao resolves to
     * {@link #mFailingItemLocationDao}.
     */
    private class FailingDaoTestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            providerRegistry.register(ItemLocationDao.class, () -> mFailingItemLocationDao);
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * DAO whose deleteLocation always throws - forces the cmd's failure
     * path without relying on DB-close semantics (see the class javadoc).
     * Every abstract method of {@link ItemLocationDao} throws
     * UnsupportedOperationException: the test drives the database only
     * through the REAL dao. Room annotations are not repeated here because
     * this subclass is a plain Java stub never seen by Room's annotation
     * processor.
     */
    private class FailingItemLocationDao extends ItemLocationDao {
        private static final String NOT_USED_MESSAGE = "not used by the failure test";

        @Override
        public void deleteLocation(ItemLocation location) {
            throw new IllegalStateException("Forced DB write failure");
        }

        @Override
        public long insert(ItemLocation itemLocation) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public void update(ItemLocation itemLocation) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public void delete(ItemLocation itemLocation) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public List<ItemLocation> findAll() {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public ItemLocation findItemLocationById(Long id) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public List<ItemLocation> searchItemLocation(String search) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        public List<ItemLocation> findItemLocationsByLocationIds(List<Long> locationIds) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        protected int promoteChildLocations(long locationId, Long newParentLocationId) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }

        @Override
        protected int unlocateItems(long locationId, Date updatedDateTime) {
            throw new UnsupportedOperationException(NOT_USED_MESSAGE);
        }
    }
}
