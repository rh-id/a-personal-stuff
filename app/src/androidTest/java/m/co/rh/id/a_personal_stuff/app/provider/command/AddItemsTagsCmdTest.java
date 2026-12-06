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
 * Component tests for {@link AddItemsTagsCmd} against a REAL in-memory
 * AppDatabase: the binary-exact dedup (an existing tag is never
 * duplicated, case-variants coexist), the multi-tag x multi-item spread,
 * the &gt;500-id chunking and the POST-WRITE payload freshness (the emitted
 * states must carry the NEW tag rows), all on a REAL
 * {@link ItemChangeNotifier} shared with the command.
 */
@RunWith(AndroidJUnit4.class)
public class AddItemsTagsCmdTest {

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
    public void addTagsBatchDeduplicatesExistingTag() {
        ItemState beans = insertItemWithTags("Beans",
                new ArrayList<>(Collections.singletonList("beans")));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            AddItemsTagsCmd addItemsTagsCmd = new AddItemsTagsCmd(mProvider);
            // re-adding the SAME tag to the SAME item must not create a
            // second row
            addItemsTagsCmd.add(new ArrayList<>(Collections.singletonList(
                    beans.getItemId())), new ArrayList<>(Collections.singletonList("beans")))
                    .blockingGet();
            List<ItemTag> tagsAfterReAdd = mItemDao.findItemTagsByItemIds(
                    new ArrayList<>(Collections.singletonList(beans.getItemId())));
            assertEquals(1, tagsAfterReAdd.size());
            assertEquals("beans", tagsAfterReAdd.get(0).tag);

            // adding a NEW tag alongside grows the set to exactly two rows
            addItemsTagsCmd.add(new ArrayList<>(Collections.singletonList(
                    beans.getItemId())),
                    new ArrayList<>(Arrays.asList("beans", "rice"))).blockingGet();
            List<ItemTag> tagsAfterSecondAdd = mItemDao.findItemTagsByItemIds(
                    new ArrayList<>(Collections.singletonList(beans.getItemId())));
            assertEquals(2, tagsAfterSecondAdd.size());
            Set<String> tagTexts = new HashSet<>();
            for (ItemTag itemTag : tagsAfterSecondAdd) {
                tagTexts.add(itemTag.tag);
            }
            assertEquals(new HashSet<>(Arrays.asList("beans", "rice")), tagTexts);

            // two operations, two batch emissions, the last one FRESH: the
            // emitted states carry the post-write tag rows
            assertEquals(2, updatedEvents.size());
            assertEquals(2, updatedEvents.get(1).get(0).getItemTags().size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void addTagsBatchCaseVariantsCoexist() {
        // the dedup is BINARY-EXACT: tag matching is case-sensitive
        // app-wide, so "Beans" and "beans" are two distinct tags, same as
        // the single-item add
        ItemState beans = insertItemWithTags("Beans",
                new ArrayList<>(Collections.singletonList("beans")));
        AddItemsTagsCmd addItemsTagsCmd = new AddItemsTagsCmd(mProvider);
        addItemsTagsCmd.add(new ArrayList<>(Collections.singletonList(beans.getItemId())),
                new ArrayList<>(Collections.singletonList("Beans"))).blockingGet();

        List<ItemTag> itemTags = mItemDao.findItemTagsByItemIds(
                new ArrayList<>(Collections.singletonList(beans.getItemId())));
        assertEquals(2, itemTags.size());
        Set<String> tagTexts = new HashSet<>();
        for (ItemTag itemTag : itemTags) {
            tagTexts.add(itemTag.tag);
        }
        assertEquals(new HashSet<>(Arrays.asList("beans", "Beans")), tagTexts);
    }

    @Test
    public void addTagsBatchAppliesEveryTagToEveryItem() {
        List<Long> itemIds = new ArrayList<>(Arrays.asList(
                insertItem("Beans").getItemId(),
                insertItem("Milk").getItemId()));

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            AddItemsTagsCmd addItemsTagsCmd = new AddItemsTagsCmd(mProvider);
            List<ItemState> result = addItemsTagsCmd.add(itemIds,
                    new ArrayList<>(Arrays.asList("beans", "rice"))).blockingGet();

            assertEquals(2, result.size());
            // both items carry BOTH tags
            List<ItemTag> allTags = mItemDao.findItemTagsByItemIds(itemIds);
            assertEquals(4, allTags.size());
            for (Long itemId : itemIds) {
                Set<String> tagTexts = new HashSet<>();
                for (ItemTag itemTag : mItemDao.findItemTagsByItemIds(
                        new ArrayList<>(Collections.singletonList(itemId)))) {
                    tagTexts.add(itemTag.tag);
                }
                assertEquals(new HashSet<>(Arrays.asList("beans", "rice")), tagTexts);
            }
            // ONE batch emission, the payloads FRESH: the emitted states
            // carry the post-write tag rows
            assertEquals(1, updatedEvents.size());
            assertEquals(2, updatedEvents.get(0).size());
            for (ItemState itemState : updatedEvents.get(0)) {
                assertEquals(2, itemState.getItemTags().size());
            }
            assertEquals(2, result.size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void addTagsBatchBeyondChunkSizeTagsAllItems() {
        // 601 ids straddle the 500/101 chunk boundary: the tag must reach
        // every item through BOTH chunks yet the emission must stay ONE
        // list
        int itemCount = 601;
        List<Long> itemIds = new ArrayList<>(itemCount);
        for (int i = 0; i < itemCount; i++) {
            itemIds.add(insertItem("Bulk " + i).getItemId());
        }

        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            AddItemsTagsCmd addItemsTagsCmd = new AddItemsTagsCmd(mProvider);
            List<ItemState> result = addItemsTagsCmd.add(itemIds,
                    new ArrayList<>(Collections.singletonList("bulk"))).blockingGet();

            assertEquals(itemCount, result.size());
            // ONE batch emission covering the whole chunked write
            assertEquals(1, updatedEvents.size());
            assertEquals(itemCount, updatedEvents.get(0).size());
            // every item of BOTH chunks carries the tag
            assertEquals(itemCount, mItemDao.findItemIdsByTags(
                    new ArrayList<>(Collections.singletonList("bulk"))).size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void addTagsBatchEmptyInputsAreNoOpsWithoutEmission() {
        List<Long> itemIds = new ArrayList<>(Collections.singletonList(
                insertItem("Beans").getItemId()));
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            AddItemsTagsCmd addItemsTagsCmd = new AddItemsTagsCmd(mProvider);
            assertTrue(addItemsTagsCmd.add(new ArrayList<>(),
                    new ArrayList<>(Collections.singletonList("beans"))).blockingGet().isEmpty());
            assertTrue(addItemsTagsCmd.add(null,
                    new ArrayList<>(Collections.singletonList("beans"))).blockingGet().isEmpty());
            assertTrue(addItemsTagsCmd.add(itemIds, new ArrayList<>()).blockingGet().isEmpty());
            assertTrue(addItemsTagsCmd.add(itemIds, null).blockingGet().isEmpty());

            // nothing changed, nothing published
            assertTrue(updatedEvents.isEmpty());
            assertTrue(mItemDao.findItemTagsByItemIds(itemIds).isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void addTagsBatchWithFailingDaoEmitsNothingAndKeepsRows() {
        ItemState tagged = insertItemWithTags("Beans",
                new ArrayList<>(Collections.singletonList("beans")));
        ItemState untagged = insertItem("Milk");
        List<List<ItemState>> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemsFlow()
                    .subscribe(updatedEvents::add));

            // the failing-dao cmd turns the next bulk tag INSERT into a
            // forced write failure (see FailingAddTagsDao) - the reads
            // delegate to the REAL dao and the DB itself stays open
            AddItemsTagsCmd addItemsTagsCmd = failingDaoAddItemsTagsCmd();
            Throwable thrown = null;
            try {
                addItemsTagsCmd.add(new ArrayList<>(Arrays.asList(
                        tagged.getItemId(), untagged.getItemId())),
                        new ArrayList<>(Collections.singletonList("rice"))).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertNotNull("add must error when the DB write fails", thrown);
            assertEquals("Forced DB write failure", thrown.getMessage());
            // a failed write publishes nothing
            assertTrue(updatedEvents.isEmpty());
            // no state corruption: the pre-existing tag survives, nothing
            // was added
            assertEquals(1, mItemDao.findItemTagsByItemIds(new ArrayList<>(
                    Collections.singletonList(tagged.getItemId()))).size());
            assertTrue(mItemDao.findItemTagsByItemIds(new ArrayList<>(
                    Collections.singletonList(untagged.getItemId()))).isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    private ItemState insertItem(String name) {
        return insertItemWithTags(name, null);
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
     * Builds an {@link AddItemsTagsCmd} wired to a {@link FailingAddTagsDao}:
     * identical wiring to the real provider except ItemDao resolves to the
     * failure-injecting stub. The REAL in-memory DB stays open throughout.
     */
    private AddItemsTagsCmd failingDaoAddItemsTagsCmd() {
        return new AddItemsTagsCmd(
                Provider.createProvider(mContext, new FailingDaoTestProviderModule()));
    }

    /**
     * Provider module for {@link #failingDaoAddItemsTagsCmd()}: the same
     * registrations as {@link TestProviderModule} but ItemDao resolves to
     * the failure-injecting stub.
     */
    private class FailingDaoTestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, FailingAddTagsDao::new);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }

    /**
     * DAO whose bulk tag insert always throws - the reads delegate to the
     * REAL dao so the payload re-fetch succeeds and the failure lands
     * exactly on the write path.
     */
    private class FailingAddTagsDao extends UnsupportedItemDao {
        @Override
        public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds,
                                                          QueryOrderBy queryOrderBy) {
            return mItemDao.findItemStatesByIdsChunked(itemIds, queryOrderBy);
        }

        @Override
        protected void addTagToItemIdsChunk(String tag, List<Long> itemIds,
                                            Date createdDateTime) {
            throw new IllegalStateException("Forced DB write failure");
        }
    }
}
