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
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao.QueryOrderBy;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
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
 * Component tests for {@link DeleteItemsCmd} against a REAL in-memory
 * AppDatabase: the whole write phase running in ONE ItemDao @Transaction
 * (pre-fetch plus every per-state {@code deleteItem}, which wipes the item
 * row plus its base child rows images/tags), the ONE batch deleted
 * emission and the all-or-nothing failure contract all run through actual
 * Room SQL on a REAL {@link ItemChangeNotifier} shared with the command.
 * The module child-data wipe is event-driven and deliberately NOT part of
 * this test's wiring (no module event handlers are registered): the
 * base-table assertions below pin what the command itself is responsible
 * for, while {@code OrphanSweep} backstops a crash between the ONE commit
 * and the emission.
 */
@RunWith(AndroidJUnit4.class)
public class DeleteItemsCmdTest {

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
    public void deleteBatchEmitsOnceAndWipesBaseRows() {
        ItemState itemState = insertItemWithChildren("Beans");
        long itemId = itemState.getItemId();
        // subscribe BEFORE executing: the flows are backed by PublishSubjects,
        // so a late subscriber would miss the emission
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        List<ItemState> singularDeletedEvents = new ArrayList<>();
        List<ItemState> anyChangeEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(singularDeletedEvents::add));
            disposables.add(mItemChangeNotifier.getAnyItemChangeFlow()
                    .subscribe(anyChangeEvents::add));

            DeleteItemsCmd deleteItemsCmd = new DeleteItemsCmd(mProvider);
            // the direct executor runs the command inline, so the emissions
            // have already happened when blockingGet() returns
            List<ItemState> result = deleteItemsCmd.delete(
                    new ArrayList<>(Collections.singletonList(itemId))).blockingGet();

            assertEquals(1, result.size());
            assertEquals(itemId, result.get(0).getItemId().longValue());
            // exactly ONE batch emission, and NEVER the singular deleted
            // flow (the batch commands speak only on the batch flows)
            assertEquals(1, deletedEvents.size());
            assertEquals(1, deletedEvents.get(0).size());
            assertEquals(itemId, deletedEvents.get(0).get(0).getItemId().longValue());
            assertTrue(singularDeletedEvents.isEmpty());
            // exactly one flattened change overall: the batch emission,
            // merged
            assertEquals(1, anyChangeEvents.size());
            // the payload is the complete PRE-delete state: subscribers see
            // what was wiped, including the child rows
            ItemState payload = deletedEvents.get(0).get(0);
            assertEquals(2, payload.getItemImages().size());
            assertEquals(2, payload.getItemTags().size());

            // the base rows are really gone: item, images and tags
            assertNull(mItemDao.findItemById(itemId));
            assertTrue(mItemDao.findItemImagesByItemId(itemId).isEmpty());
            assertTrue(mItemDao.findItemTagsByItemIds(
                    new ArrayList<>(Collections.singletonList(itemId))).isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void deleteBatchOnlyDeletesTheGivenIds() {
        ItemState beans = insertItemWithChildren("Beans");
        ItemState milk = insertItemWithChildren("Milk");

        DeleteItemsCmd deleteItemsCmd = new DeleteItemsCmd(mProvider);
        deleteItemsCmd.delete(new ArrayList<>(Collections.singletonList(
                beans.getItemId()))).blockingGet();

        assertNull(mItemDao.findItemById(beans.getItemId()));
        assertNotNull(mItemDao.findItemById(milk.getItemId()));
        assertEquals("Milk", mItemDao.findItemById(milk.getItemId()).name);
    }

    @Test
    public void deleteBatchEmptyListIsNoOpWithoutEmission() {
        ItemState beans = insertItemWithChildren("Beans");
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            DeleteItemsCmd deleteItemsCmd = new DeleteItemsCmd(mProvider);
            assertTrue(deleteItemsCmd.delete(new ArrayList<>()).blockingGet().isEmpty());
            assertTrue(deleteItemsCmd.delete(null).blockingGet().isEmpty());

            // nothing changed, nothing published
            assertTrue(deletedEvents.isEmpty());
            assertNotNull(mItemDao.findItemById(beans.getItemId()));
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void deleteBatchWithFailingDaoEmitsNothingAndKeepsRows() {
        ItemState beans = insertItemWithChildren("Beans");
        ItemState milk = insertItemWithChildren("Milk");
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            // the failing-dao cmd turns the next per-state delete into a
            // forced write failure (see FailingDeleteDao) - the reads
            // delegate to the REAL dao and the DB itself stays open
            DeleteItemsCmd deleteItemsCmd = failingDaoDeleteItemsCmd();
            Throwable thrown = null;
            try {
                deleteItemsCmd.delete(new ArrayList<>(Arrays.asList(
                        beans.getItemId(), milk.getItemId()))).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("delete must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing
            assertTrue(deletedEvents.isEmpty());
            // no state corruption: both rows (and their children) survive
            assertNotNull(mItemDao.findItemById(beans.getItemId()));
            assertNotNull(mItemDao.findItemById(milk.getItemId()));
            assertEquals(2, mItemDao.findItemImagesByItemId(beans.getItemId()).size());
            assertEquals(2, mItemDao.findItemTagsByItemIds(
                    new ArrayList<>(Collections.singletonList(beans.getItemId()))).size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void deleteBatchWithFailingDaoRollsBackEverythingAndEmitsNothing() {
        // pins the all-or-nothing contract: the whole write phase
        // (pre-fetch + every per-state delete) runs in ONE ItemDao
        // @Transaction, so when the SECOND state's delete throws, the
        // FIRST state's delete - which joined the same transaction - is
        // rolled back with it, and the operation errors with NO emission
        ItemState beans = insertItemWithChildren("Beans");
        ItemState milk = insertItemWithChildren("Milk");
        List<List<ItemState>> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getDeletedItemsFlow()
                    .subscribe(deletedEvents::add));

            DeleteItemsCmd deleteItemsCmd = failingDaoDeleteItemsCmd(
                    new StatefulFailingDeleteDao());
            Throwable thrown = null;
            try {
                deleteItemsCmd.delete(new ArrayList<>(Arrays.asList(
                        beans.getItemId(), milk.getItemId()))).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("delete must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // NO emission despite the failure
            assertTrue(deletedEvents.isEmpty());
            // NOTHING was deleted (goneCount == 0): the joined first delete
            // rolled back with the rest, both rows keep their child rows
            // intact
            Long[] bothIds = new Long[]{beans.getItemId(), milk.getItemId()};
            for (Long itemId : bothIds) {
                assertNotNull(mItemDao.findItemById(itemId));
                assertEquals(2, mItemDao.findItemImagesByItemId(itemId).size());
                assertEquals(2, mItemDao.findItemTagsByItemIds(
                        new ArrayList<>(Collections.singletonList(itemId))).size());
            }
        } finally {
            disposables.dispose();
        }
    }

    private ItemState insertItemWithChildren(String name) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        itemState.updateItem(item);
        List<ItemImage> itemImages = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ItemImage itemImage = new ItemImage();
            itemImage.fileName = name.toLowerCase() + "_" + i + ".jpg";
            itemImages.add(itemImage);
        }
        itemState.updateItemImages(itemImages);
        List<ItemTag> itemTags = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ItemTag itemTag = new ItemTag();
            itemTag.tag = name.toLowerCase() + "-tag-" + i;
            itemTag.createdDateTime = new Date(0L);
            itemTags.add(itemTag);
        }
        itemState.updateItemTags(itemTags);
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
     * Builds a {@link DeleteItemsCmd} wired to a {@link FailingDeleteDao}:
     * identical wiring to the real provider except ItemDao resolves to the
     * failure-injecting stub. The REAL in-memory DB stays open throughout.
     */
    private DeleteItemsCmd failingDaoDeleteItemsCmd() {
        return failingDaoDeleteItemsCmd(new FailingDeleteDao());
    }

    /**
     * Overload for stateful failure injection: the caller supplies the
     * exact stub instance.
     */
    private DeleteItemsCmd failingDaoDeleteItemsCmd(ItemDao itemDaoOverride) {
        return new DeleteItemsCmd(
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
     * Stateful failure injection for the all-or-nothing contract: the stub
     * replicates Room's @Transaction wrapper around the inherited
     * {@link ItemDao#deleteItemStatesByIds} body on the REAL database
     * (this stub never reaches Room's annotation processor, so the
     * generated wrapper does not exist for it) - the FIRST delete call
     * joins that outer transaction (it no longer commits on its own),
     * every later call throws, and the open transaction rolls everything
     * back. Order-independent by design - the payload fetch order is the
     * default composite sort, not the input id order, so keying on call
     * number is the only deterministic trigger.
     */
    private class StatefulFailingDeleteDao extends UnsupportedItemDao {
        private boolean mFirstDeleteJoined;

        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        public List<ItemState> deleteItemStatesByIds(List<Long> itemIds) {
            mDb.beginTransaction();
            try {
                List<ItemState> itemStates = super.deleteItemStatesByIds(itemIds);
                mDb.setTransactionSuccessful();
                return itemStates;
            } finally {
                mDb.endTransaction();
            }
        }

        @Override
        public void deleteItem(ItemState itemState) {
            if (!mFirstDeleteJoined) {
                mFirstDeleteJoined = true;
                // joins the outer transaction: the real dao's own
                // @Transaction nests inside it, so the rollback undoes it
                mItemDao.deleteItem(itemState);
                return;
            }
            throw new IllegalStateException("Forced DB write failure");
        }
    }

    /**
     * DAO whose per-state delete always throws - the reads delegate to the
     * REAL dao so the payload fetch succeeds and the failure lands exactly
     * on the write path.
     */
    private class FailingDeleteDao extends UnsupportedItemDao {
        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        public void deleteItem(ItemState itemState) {
            throw new IllegalStateException("Forced DB write failure");
        }
    }
}
