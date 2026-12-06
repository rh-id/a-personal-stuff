package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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
import m.co.rh.id.a_personal_stuff.base.entity.Item;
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
 * Component tests for {@link RemoveItemsTagsCmd} against a REAL in-memory
 * AppDatabase: only the given tag is removed (other tags and other items'
 * rows survive), removing an absent tag is a silent no-op, the
 * &gt;500-id chunking and the POST-WRITE payload freshness (the emitted
 * states must carry the REDUCED tag rows), all on a REAL
 * {@link ItemChangeNotifier} shared with the command.
 */
@RunWith(AndroidJUnit4.class)
public class RemoveItemsTagsCmdTest {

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
    public void removeTagsBatchRemovesOnlyTheGivenTagAndEmitsFreshStates() {
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItemWithTags("Beans",
                        new ArrayList<>(Arrays.asList("beans", "rice"))).getItemId(),
                insertItemWithTags("Milk",
                        new ArrayList<>(Arrays.asList("beans", "rice"))).getItemId()));

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            RemoveItemsTagsCmd removeItemsTagsCmd = new RemoveItemsTagsCmd(mProvider);
            // the direct executor runs the command inline, so the emissions
            // have already happened when blockingGet() returns
            List<ItemState> result = removeItemsTagsCmd.remove(itemIds,
                    new ArrayList<>(Collections.singletonList("beans"))).blockingGet();

            assertEquals(2, result.size());
            // only the "beans" rows are gone; "rice" survives on both items
            List<ItemTag> remainingTags = mItemDao.findItemTagsByItemIds(itemIds);
            assertEquals(2, remainingTags.size());
            for (ItemTag itemTag : remainingTags) {
                assertEquals("rice", itemTag.tag);
            }
            // ONE batch emission, the payloads FRESH: the emitted states
            // carry the post-write (reduced) tag rows
            assertEquals(1, updatedEvents.size());
            assertEquals(2, updatedEvents.get(0).size());
            for (ItemState itemState : updatedEvents.get(0)) {
                assertEquals(1, itemState.getItemTags().size());
                assertEquals("rice", itemState.getItemTags().first().tag);
            }
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void removeTagsBatchWithAbsentTagIsNoOpForTheRows() {
        ItemState beans = insertItemWithTags("Beans",
                new ArrayList<>(Collections.singletonList("beans")));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            RemoveItemsTagsCmd removeItemsTagsCmd = new RemoveItemsTagsCmd(mProvider);
            List<ItemState> result = removeItemsTagsCmd.remove(
                    new ArrayList<>(Collections.singletonList(beans.getItemId())),
                    new ArrayList<>(Arrays.asList("nope", "rice"))).blockingGet();

            // neither absent tag existed: the row set is untouched, but the
            // command still resolves and broadcasts the (unchanged) fresh
            // states - a remove of nothing changed nothing in the DB
            assertEquals(1, result.size());
            assertEquals(1, mItemDao.findItemTagsByItemIds(new ArrayList<>(
                    Collections.singletonList(beans.getItemId()))).size());
            assertEquals(1, updatedEvents.size());
            assertEquals(1, updatedEvents.get(0).get(0).getItemTags().size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void removeTagsBatchBeyondChunkSizeRemovesFromAllItems() {
        // 601 ids straddle the 500/101 chunk boundary: the tag must be
        // removed from every item through BOTH chunks yet the emission must
        // stay ONE list
        int itemCount = 601;
        List<Long> itemIds = new ArrayList<>(itemCount);
        for (int i = 0; i < itemCount; i++) {
            itemIds.add(insertItemWithTags("Bulk " + i,
                    new ArrayList<>(Collections.singletonList("bulk"))).getItemId());
        }

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            RemoveItemsTagsCmd removeItemsTagsCmd = new RemoveItemsTagsCmd(mProvider);
            List<ItemState> result = removeItemsTagsCmd.remove(itemIds,
                    new ArrayList<>(Collections.singletonList("bulk"))).blockingGet();

            assertEquals(itemCount, result.size());
            // ONE batch emission covering the whole chunked write
            assertEquals(1, updatedEvents.size());
            assertEquals(itemCount, updatedEvents.get(0).size());
            // every row of BOTH chunks lost the tag
            assertTrue(mItemDao.findItemIdsByTags(
                    new ArrayList<>(Collections.singletonList("bulk"))).isEmpty());
            // and the states are freshly tagless
            for (ItemState itemState : updatedEvents.get(0)) {
                assertTrue(itemState.getItemTags().isEmpty());
            }
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void removeTagsBatchEmptyInputsAreNoOpsWithoutEmission() {
        List<Long> itemIds = new ArrayList<>(Collections.singletonList(
                insertItemWithTags("Beans",
                        new ArrayList<>(Collections.singletonList("beans"))).getItemId()));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            RemoveItemsTagsCmd removeItemsTagsCmd = new RemoveItemsTagsCmd(mProvider);
            assertTrue(removeItemsTagsCmd.remove(new ArrayList<>(),
                    new ArrayList<>(Collections.singletonList("beans"))).blockingGet().isEmpty());
            assertTrue(removeItemsTagsCmd.remove(null,
                    new ArrayList<>(Collections.singletonList("beans"))).blockingGet().isEmpty());
            assertTrue(removeItemsTagsCmd.remove(itemIds, new ArrayList<>()).blockingGet().isEmpty());
            assertTrue(removeItemsTagsCmd.remove(itemIds, null).blockingGet().isEmpty());

            // nothing changed, nothing published
            assertTrue(updatedEvents.isEmpty());
            assertEquals(1, mItemDao.findItemTagsByItemIds(itemIds).size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void removeTagsBatchWithFailingDaoEmitsNothingAndKeepsRows() {
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItemWithTags("Beans",
                        new ArrayList<>(Arrays.asList("beans", "rice"))).getItemId(),
                insertItemWithTags("Milk",
                        new ArrayList<>(Collections.singletonList("beans"))).getItemId()));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            // the failing-dao cmd turns the next bulk tag DELETE into a
            // forced write failure (see FailingRemoveTagsDao) - the reads
            // delegate to the REAL dao and the DB itself stays open
            RemoveItemsTagsCmd removeItemsTagsCmd = failingDaoRemoveItemsTagsCmd();
            Throwable thrown = null;
            try {
                removeItemsTagsCmd.remove(itemIds,
                        new ArrayList<>(Collections.singletonList("beans"))).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("remove must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing
            assertTrue(updatedEvents.isEmpty());
            // no state corruption: every tag row survives
            assertEquals(3, mItemDao.findItemTagsByItemIds(itemIds).size());
            Set<String> tagTexts = new HashSet<>();
            for (ItemTag itemTag : mItemDao.findItemTagsByItemIds(itemIds)) {
                tagTexts.add(itemTag.tag);
            }
            assertEquals(new HashSet<>(Arrays.asList("beans", "rice")), tagTexts);
        } finally {
            disposables.dispose();
        }
    }

    private ItemState insertItemWithTags(String name, List<String> tags) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        itemState.updateItem(item);
        if (tags != null && !tags.isEmpty()) {
            List<ItemTag> itemTags = new ArrayList<>();
            for (String tag : tags) {
                ItemTag itemTag = new ItemTag();
                itemTag.tag = tag;
                itemTag.createdDateTime = new Date(0L);
                itemTags.add(itemTag);
            }
            itemState.updateItemTags(itemTags);
        }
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
     * Builds a {@link RemoveItemsTagsCmd} wired to a
     * {@link FailingRemoveTagsDao}: identical wiring to the real provider
     * except ItemDao resolves to the failure-injecting stub. The REAL
     * in-memory DB stays open throughout.
     */
    private RemoveItemsTagsCmd failingDaoRemoveItemsTagsCmd() {
        return new RemoveItemsTagsCmd(
                Provider.createProvider(mContext, new FailingDaoTestProviderModule()));
    }

    /**
     * Provider module for {@link #failingDaoRemoveItemsTagsCmd()}: the same
     * registrations as {@link TestProviderModule} but ItemDao resolves to
     * the failure-injecting stub.
     */
    private class FailingDaoTestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, FailingRemoveTagsDao::new);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * DAO whose bulk tag delete always throws - the reads delegate to the
     * REAL dao so the payload re-fetch succeeds and the failure lands
     * exactly on the write path.
     */
    private class FailingRemoveTagsDao extends UnsupportedItemDao {
        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        protected int removeTagFromItemIdsChunk(String tag, List<Long> itemIds) {
            throw new IllegalStateException("Forced DB write failure");
        }
    }
}
