package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * Component tests for {@link PagedItemCmd} against a REAL in-memory
 * AppDatabase: search matching, page-limit doubling, the empty-filter
 * short-circuit and the multi-id filter all run through actual Room SQL
 * instead of a mocked DAO.
 */
@RunWith(AndroidJUnit4.class)
public class PagedItemCmdTest {

    private Context mContext;
    private AppDatabase mDb;
    private ExecutorService mExecutorService;
    private Provider mProvider;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mDb.itemDao();
        mItemLocationDao = mDb.itemLocationDao();
        mExecutorService = new DirectExecutorService();
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
    }

    @After
    public void tearDown() {
        if (mDb != null) {
            mDb.close();
        }
    }

    @Test
    public void searchEmitsStatesReturnedByDao() {
        insertItem("Beans", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");

        // the direct executor runs everything inline, so the subject is
        // already updated when search() returns
        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Beans", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void searchEmitsEmptyListWhenDaoThrows() {
        insertItem("Beans", null);
        // closing the in-memory DB makes the next Room query throw, standing
        // in for the mocked DAO's RuntimeException in the original unit test
        mDb.close();

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");

        // the cmd's catch(Throwable) path emits an empty list instead of
        // crashing
        assertNotNull(pagedItemCmd.getAllItems());
        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void searchMergesTagAndNameMatchesWithoutDuplicates() {
        // "Beans" matches BOTH by name and by tag: the merged id set must
        // deduplicate it. (The former unit test pinned the exact [7,5] IN-list
        // order; with a real DAO the SQL re-sorts via ORDER BY, so dedup +
        // membership is the observable contract.)
        ItemState both = insertItem("Beans", "beans");
        ItemState tagOnly = insertItem("Sardines", "beans");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");

        Set<Long> resultIds = new HashSet<>();
        Set<String> resultNames = new HashSet<>();
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            resultIds.add(itemState.getItemId());
            resultNames.add(itemState.getItemName());
        }
        assertEquals(2, pagedItemCmd.getAllItems().size());
        assertTrue(resultIds.contains(both.getItemId()));
        assertTrue(resultIds.contains(tagOnly.getItemId()));
        assertEquals(new HashSet<>(Arrays.asList("Beans", "Sardines")), resultNames);
    }

    @Test
    public void loadNextPageDoublesLimitAndReRunsSearch() {
        // 300 matching items: the first search fills the initial 100-item
        // page, so loadNextPage() is allowed through and must double the
        // limit and re-run the search
        for (int i = 0; i < 300; i++) {
            insertItem("Item " + i, null);
        }

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("item");
        assertEquals(100, pagedItemCmd.getAllItems().size());

        pagedItemCmd.loadNextPage();

        // loadNextPage() must double the limit and re-run the search via
        // refresh() so search mode is paginated too
        assertEquals(200, pagedItemCmd.getAllItems().size());
    }

    @Test
    public void emptyFilterEmitsEmptyListWithoutTouchingDao() {
        insertItem("Beans", null);
        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(new ArrayList<>());
        pagedItemCmd.refresh();

        // an empty filter matches nothing and must short-circuit before the
        // DAO: Room's IN () throws on an empty collection
        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void multiIdFilterLoadsOnlyMatchingItems() {
        ItemState milk = insertItem("Milk", null);
        ItemState bread = insertItem("Bread", null);
        ItemState eggs = insertItem("Eggs", null);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Arrays.asList(
                milk.getItemId(), bread.getItemId(), eggs.getItemId()));
        pagedItemCmd.refresh();

        // only the filtered ids are loaded (real SQL IN list); the Cheese row
        // is excluded — the real-database analog of the former mock's "1 of 3
        // requested ids exists" scenario
        assertEquals(3, pagedItemCmd.getAllItems().size());
        Set<String> names = new HashSet<>();
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            names.add(itemState.getItemName());
        }
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Bread", "Eggs")), names);
    }

    @Test
    public void searchWithinMultiIdFilterRetainsOnlyFilterMatches() {
        ItemState beans = insertItem("Beans", null);
        // tag match on an id OUTSIDE the filter set
        ItemState unfilteredTagMatch = insertItem("Sardines", "beans");
        ItemState fillerA = insertItem("Rice", null);
        ItemState fillerB = insertItem("Pasta", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Arrays.asList(
                beans.getItemId(), fillerA.getItemId(), fillerB.getItemId()));
        pagedItemCmd.refresh();
        pagedItemCmd.search("beans");

        // search results {tag-match, name-match} retained against the filter
        // keep only the name-match — a search within filtered mode cannot
        // escape the filter set
        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Beans", pagedItemCmd.getAllItems().get(0).getItemName());
        assertEquals(beans.getItemId(), pagedItemCmd.getAllItems().get(0).getItemId());
        assertNotEquals(unfilteredTagMatch.getItemId(),
                pagedItemCmd.getAllItems().get(0).getItemId());
    }

    @Test
    public void itemIdsFilterDropsArchivedMatchesInActiveMode() {
        // defense-in-depth for the deep-link pin: the producers (alert
        // rows, dashboard locations row) are active-only by contract, but
        // the loadItems() post-filter must keep the branch honest if a
        // future producer hands over an id set that still contains an
        // archived row (same leak shape as the tag/location filter unions)
        ItemState active = insertItem("Milk", null);
        ItemState archived = insertItem("Archived Milk", null);
        archiveItem(archived);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Arrays.asList(
                active.getItemId(), archived.getItemId()));
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    private ItemState insertItem(String name, String tag) {
        return insertItem(name, tag, null);
    }

    private ItemState insertItem(String name, String tag, ItemLocation itemLocation) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        if (itemLocation != null) {
            item.locationId = itemLocation.id;
        }
        itemState.updateItem(item);
        if (tag != null) {
            ItemTag itemTag = new ItemTag();
            itemTag.tag = tag;
            itemState.updateItemTags(Collections.singletonList(itemTag));
        }
        mItemDao.insertItem(itemState);
        return itemState;
    }

    // tag filter tests (PagedItemCmd#setFilterTags)

    private Set<String> resultNames(PagedItemCmd pagedItemCmd) {
        Set<String> names = new HashSet<>();
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            names.add(itemState.getItemName());
        }
        return names;
    }

    @Test
    public void tagOnlyFilterLoadsUnionOfTagMatches() {
        // OR semantics: an item matches when it carries ANY selected tag
        insertItem("Milk", "beans");
        insertItem("Sardines", "beans");
        insertItem("Pasta", "rice");
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.refresh();

        assertEquals(3, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Sardines", "Pasta")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void searchWithinTagFilterKeepsOnlyTagMatches() {
        // "Ricebeans" matches the text query by name but carries no selected
        // tag: a search within tag-filtered mode must drop it
        insertItem("Beans", "beans");
        insertItem("Sardines", "beans");
        insertItem("Ricebeans", "rice");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();
        pagedItemCmd.search("beans");

        assertEquals(new HashSet<>(Arrays.asList("Beans", "Sardines")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void tagFilterWithItemIdsFilterIntersectsTheSets() {
        insertItem("Milk", "beans");
        ItemState sardines = insertItem("Sardines", "beans");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(sardines.getItemId()));
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();

        // both filters are AND-ed: only ids that are filtered AND tagged
        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Sardines", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void tagFilterWithItemIdsFilterEmptyIntersectionEmitsEmptyList() {
        ItemState milk = insertItem("Milk", null);
        insertItem("Sardines", "beans");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(milk.getItemId()));
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();

        // the tag union and the id filter share no item; the empty result
        // must short-circuit before any Room IN () (which throws on empty)
        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void tagFilterDropsArchivedTagMatchesInActiveMode() {
        // regression for the tag-filter leak: findItemIdsByTags has no
        // archive filter, so the archived "Beans" row enters the id union via
        // its tag; the post-filter must drop it from the ACTIVE results
        insertItem("Beans", "beans");
        archiveItem(insertItem("Archived Beans", "beans"));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Beans", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void searchWithTagFilterInArchivedModeKeepsOnlyArchivedMatches() {
        // mirrored leak: the ACTIVE "Beans" row matches the same tag union
        // but must not surface in ARCHIVED results
        insertItem("Beans", "beans");
        archiveItem(insertItem("Archived Beans", "beans"));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setArchivedOnly(true);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.search("beans");

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Archived Beans", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void tagFilteredLoadIgnoresThePageLimit() {
        // 150 tagged items: like the id filter, the tag filter serves the
        // whole user-scoped set regardless of the initial 100-item page
        for (int i = 0; i < 150; i++) {
            insertItem("Item " + i, "bulk");
        }

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("bulk"));
        pagedItemCmd.refresh();

        assertEquals(150, pagedItemCmd.getAllItems().size());
    }

    @Test
    public void clearingTagFilterRestoresFullList() {
        insertItem("Beans", "beans");
        insertItem("Milk", null);
        insertItem("Bread", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();
        assertEquals(1, pagedItemCmd.getAllItems().size());

        pagedItemCmd.setFilterTags(null);
        pagedItemCmd.refresh();

        assertEquals(3, pagedItemCmd.getAllItems().size());
    }

    // location filter tests (PagedItemCmd#setFilterLocationIds)

    private ItemLocation insertLocation(String name, Long parentLocationId) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        itemLocation.parentLocationId = parentLocationId;
        mItemLocationDao.insertLocation(itemLocation);
        return itemLocation;
    }

    @Test
    public void locationOnlyFilterLoadsUnionOfMatches() {
        // OR semantics: an item matches when it sits in ANY selected
        // location
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        insertItem("Milk", null, kitchen);
        insertItem("Drill", null, garage);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Arrays.asList(kitchen.id, garage.id));
        pagedItemCmd.refresh();

        assertEquals(2, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Drill")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void locationFilterIncludesDescendantItems() {
        // filtering by "Kitchen" must also match items filed under
        // "Kitchen > Fridge" - the selected ids are expanded down the tree
        // at query time
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation fridge = insertLocation("Fridge", kitchen.id);
        insertItem("Ice cream", null, fridge);
        insertItem("Bread", null, kitchen);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.refresh();

        assertEquals(2, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList("Ice cream", "Bread")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void searchWithinLocationFilter() {
        // a text search within location-filtered mode cannot escape the
        // selected locations' subtree
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        insertItem("Milk", null, kitchen);
        insertItem("Milk", null, garage);
        insertItem("Milky Way poster", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.refresh();
        pagedItemCmd.search("milk");

        // both garage "Milk" and the unlocated "Milky Way poster" match the
        // text query; only the kitchen one survives
        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals(kitchen.id,
                pagedItemCmd.getAllItems().get(0).getItem().locationId);
    }

    @Test
    public void tagAndLocationFiltersIntersect() {
        // different filter types narrow (AND) while choices within one
        // type widen (OR): only items BOTH tagged AND located match
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        insertItem("Milk", "beans", kitchen);
        insertItem("Bread", "beans", garage);
        insertItem("Pasta", "rice", kitchen);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.refresh();

        // tag OR-union = {Milk, Bread, Pasta}; location OR-union =
        // {Milk, Pasta}; intersecting them keeps {Milk, Pasta} - Bread is
        // tagged but sits in the garage
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Pasta")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void tagLocationItemIdsTripleIntersect() {
        // all three active filters at once: the deep-link id set pins the
        // outer boundary and tags + locations intersect it
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        ItemState milk = insertItem("Milk", "beans", kitchen);
        insertItem("Sardines", "beans", garage);
        insertItem("Pasta", "rice", kitchen);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(milk.getItemId()));
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void locationFilterEmptyIntersectionEmitsEmptyList() {
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemState milk = insertItem("Milk", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(milk.getItemId()));
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.refresh();

        // the location union and the id filter share no item; the empty
        // result must short-circuit before any Room IN () (which throws
        // on an empty collection)
        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void locationFilterDropsArchivedMatchesInActiveMode() {
        // findItemIdsByLocationIds has no archive filter (same contract as
        // findItemIdsByTags), so the archived row enters the id union via
        // its location; the post-filter must drop it from ACTIVE results
        ItemLocation kitchen = insertLocation("Kitchen", null);
        insertItem("Milk", null, kitchen);
        archiveItem(insertItem("Archived Milk", null, kitchen));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void clearingLocationFilterRestoresFullList() {
        ItemLocation kitchen = insertLocation("Kitchen", null);
        insertItem("Milk", null, kitchen);
        insertItem("Bread", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.refresh();
        assertEquals(1, pagedItemCmd.getAllItems().size());

        pagedItemCmd.setFilterLocationIds(null);
        pagedItemCmd.refresh();

        assertEquals(2, pagedItemCmd.getAllItems().size());
    }

    private void archiveItem(ItemState itemState) {
        itemState.getItem().archived = true;
        mItemDao.updateItem(itemState);
    }

    @Test
    public void archivedOnlyLoadsOnlyArchivedRowsWhileDefaultLoadsActiveRows() {
        insertItem("Active A", null);
        insertItem("Active B", null);
        archiveItem(insertItem("Archived C", null));

        PagedItemCmd activeCmd = new PagedItemCmd(mProvider);
        activeCmd.refresh();
        assertEquals(2, activeCmd.getAllItems().size());

        PagedItemCmd archivedCmd = new PagedItemCmd(mProvider);
        archivedCmd.setArchivedOnly(true);
        archivedCmd.refresh();
        assertEquals(1, archivedCmd.getAllItems().size());
        assertEquals("Archived C", archivedCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void searchInActiveModeDropsArchivedTagMatches() {
        // regression for the tag-search union leak: searchItemTag has no
        // archive filter, so the archived "Beans" row enters the id union via
        // its tag AND matches by name; the post-filter must drop it from the
        // ACTIVE results
        archiveItem(insertItem("Beans", "beans"));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");

        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void archivedModeNameSearchFindsTaglessArchivedItemActiveModeDoesNot() {
        // regression for the mode-aware text query: a TAGLESS archived item
        // can only enter the search union through the text query, so the
        // archived page's name search must hit searchArchivedItem — the
        // active-only searchItem would strand it (and its active-mode
        // counterpart must keep it out)
        archiveItem(insertItem("Tagless Archived", null));

        PagedItemCmd archivedCmd = new PagedItemCmd(mProvider);
        archivedCmd.setArchivedOnly(true);
        archivedCmd.search("tagless");
        assertEquals(1, archivedCmd.getAllItems().size());
        assertEquals("Tagless Archived", archivedCmd.getAllItems().get(0).getItemName());

        PagedItemCmd activeCmd = new PagedItemCmd(mProvider);
        activeCmd.search("tagless");
        assertTrue(activeCmd.getAllItems().isEmpty());
    }

    @Test
    public void searchInArchivedModeKeepsOnlyArchivedMatches() {
        // mirrored leak: the ACTIVE "Beans" row matches the same tag union
        // but must not surface in ARCHIVED search results
        insertItem("Beans", "beans");
        archiveItem(insertItem("Archived Beans", "beans"));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setArchivedOnly(true);
        pagedItemCmd.search("beans");

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Archived Beans", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void searchAppliesPageLimitAfterArchiveFilter() {
        // 105 active matches exceed the initial 100-item page, plus 5
        // archived matches that enter the union via the TAG leg
        // (searchItem is active-only, so an archived row cannot match by
        // name in active mode). The page limit must apply AFTER the
        // archive post-filter: exactly 100 VISIBLE results, all
        // non-archived. The former fetch applied the SQL LIMIT before
        // the post-filter, so the archived rows crowded visible rows out
        // of the SQL window and silently shrank the page below the limit
        // (archiving bumps updated_date_time, so under the default
        // composite order the archived rows sort into the first 100).
        for (int i = 0; i < 105; i++) {
            insertItem("Bulk " + i, "bulk");
        }
        for (int i = 0; i < 5; i++) {
            archiveItem(insertItem("Bulk archived " + i, "bulk"));
        }

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("bulk");

        assertEquals(100, pagedItemCmd.getAllItems().size());
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            assertFalse("the page must hold only visible results after the limit",
                    itemState.isArchived());
        }
    }

    // location-name search tests (the search union's third leg:
    // ItemLocationDao#searchItemLocation expanded to descendants)

    @Test
    public void searchByLocationNameMatchesItemsInMatchedLocations() {
        // searching "Kitchen" must find the items sitting in a location
        // NAMED "Kitchen" (nothing matches by name/description/barcode
        // here - only the location-name leg can match)
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        insertItem("Milk", null, kitchen);
        insertItem("Drill", null, garage);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("kitchen");

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void locationNameSearchIncludesDescendantItems() {
        // searching "Kitchen" expands to Kitchen's descendants, so the item
        // filed under "Kitchen > Fridge" is found too
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation fridge = insertLocation("Fridge", kitchen.id);
        insertItem("Ice cream", null, fridge);
        insertItem("Bread", null, kitchen);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("kitchen");

        assertEquals(2, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList("Ice cream", "Bread")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void locationNameSearchUnionsWithTagAndTextMatches() {
        // three legs at once: "Fridge magnet" matches by NAME, "Sardines"
        // carries the TAG "fridge", and "Ice cream" sits IN the "Fridge"
        // location - the union must admit all three
        ItemLocation fridge = insertLocation("Fridge", null);
        insertItem("Fridge magnet", null);
        insertItem("Sardines", "fridge");
        insertItem("Ice cream", null, fridge);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("fridge");

        assertEquals(3, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList(
                        "Fridge magnet", "Sardines", "Ice cream")),
                resultNames(pagedItemCmd));
    }

    @Test
    public void locationNameSearchRespectsItemIdsFilter() {
        // a location-name search within filtered mode cannot escape the
        // filtered item set (same retention chain as the tag/text legs)
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemState milk = insertItem("Milk", null, kitchen);
        insertItem("Drill", null, kitchen);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(milk.getItemId()));
        pagedItemCmd.refresh();
        pagedItemCmd.search("kitchen");

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void locationNameSearchDropsArchivedInActiveMode() {
        // searchItemLocation has no archive filter (locations have no
        // archive column), so the archived row enters the id union via its
        // location; the post-filter must drop it from the ACTIVE results
        ItemLocation kitchen = insertLocation("Kitchen", null);
        insertItem("Milk", null, kitchen);
        archiveItem(insertItem("Archived Milk", null, kitchen));

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("kitchen");

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    // match-all (AND) tag filter tests (PagedItemCmd#setFilterTagsMatchAll)

    @Test
    public void matchAllTagsIntersectsPerTagIdSets() {
        // AND semantics: an item must carry EVERY selected tag; "Sardines"
        // is the only one holding both
        insertItem("Milk", "beans");
        insertItemWithTags("Sardines", Arrays.asList("beans", "rice"));
        insertItem("Pasta", "rice");
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.setFilterTagsMatchAll(true);
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Sardines", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void matchAllTagsWithNoCommonItemsEmitsEmptyList() {
        // the per-tag sets share no item; the empty intersection must
        // short-circuit before any Room IN () (which throws on empty)
        insertItem("Milk", "beans");
        insertItem("Pasta", "rice");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.setFilterTagsMatchAll(true);
        pagedItemCmd.refresh();

        assertTrue(pagedItemCmd.getAllItems().isEmpty());
    }

    @Test
    public void matchAllTagsCombinesWithLocationAndIdsFilters() {
        // match-all tags still intersect the other filter types: only
        // "Milk" is tagged with BOTH selected tags AND sits in the kitchen
        // AND is inside the deep-link id set
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        ItemState milk = insertItemWithTags("Milk", Arrays.asList("beans", "rice"), kitchen);
        insertItemWithTags("Sardines", Arrays.asList("beans", "rice"), garage);
        insertItem("Pasta", "beans", kitchen);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(Collections.singletonList(milk.getItemId()));
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.setFilterTagsMatchAll(true);
        pagedItemCmd.refresh();

        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Milk", pagedItemCmd.getAllItems().get(0).getItemName());
    }

    @Test
    public void orModeStillUnions() {
        // guard for the default: with match-all OFF the tag filter keeps
        // its OR-union semantics (the same data the AND tests use)
        insertItem("Milk", "beans");
        insertItemWithTags("Sardines", Arrays.asList("beans", "rice"));
        insertItem("Pasta", "rice");
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));
        pagedItemCmd.refresh();

        assertEquals(3, pagedItemCmd.getAllItems().size());
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Sardines", "Pasta")),
                resultNames(pagedItemCmd));
    }

    private ItemState insertItemWithTags(String name, List<String> tags) {
        return insertItemWithTags(name, tags, null);
    }

    private ItemState insertItemWithTags(String name, List<String> tags,
                                         ItemLocation itemLocation) {
        ItemState itemState = new ItemState();
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        if (itemLocation != null) {
            item.locationId = itemLocation.id;
        }
        itemState.updateItem(item);
        if (tags != null && !tags.isEmpty()) {
            List<ItemTag> itemTags = new ArrayList<>();
            for (String tag : tags) {
                ItemTag itemTag = new ItemTag();
                itemTag.tag = tag;
                itemTags.add(itemTag);
            }
            itemState.updateItemTags(itemTags);
        }
        mItemDao.insertItem(itemState);
        return itemState;
    }

    // getAllMatchingItemIds tests (bulk-action select-all: the FULL
    // matching id set for the CURRENT query state with NO page limit)

    @Test
    public void getAllMatchingItemIdsSearchBranchIsLimitFree() {
        // 150 matching items exceed the initial 100-item page: the visible
        // search page truncates, the id resolution must not
        for (int i = 0; i < 150; i++) {
            insertItem("Bulk " + i, null);
        }
        ItemState unrelated = insertItem("Unrelated", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("bulk");
        assertEquals(100, pagedItemCmd.getAllItems().size());

        List<Long> matchingIds = pagedItemCmd.getAllMatchingItemIds().blockingGet();
        assertEquals(150, matchingIds.size());
        // deduplicated, no loss: the list and its set carry the same 150 ids
        assertEquals(150, new HashSet<>(matchingIds).size());
        Set<Long> idSet = new HashSet<>(matchingIds);
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            assertTrue(idSet.contains(itemState.getItemId()));
        }
        assertFalse(idSet.contains(unrelated.getItemId()));
    }

    @Test
    public void getAllMatchingItemIdsSearchBranchMatchesTheSearchUnion() {
        // the search branch must resolve the same union search() shows -
        // tag leg, text leg and location-name leg (all "beans"-ish) minus
        // the non-match
        ItemLocation beanshelf = insertLocation("Beanshelf", null);
        ItemState both = insertItem("Beans", "beans");
        ItemState tagOnly = insertItem("Sardines", "beans");
        insertItemWithTags("Rice-only", new ArrayList<>(Collections.singletonList("rice")),
                beanshelf);
        ItemState nonMatch = insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");

        Set<Long> matchingIds = new HashSet<>(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(3, matchingIds.size());
        assertTrue(matchingIds.contains(both.getItemId()));
        assertTrue(matchingIds.contains(tagOnly.getItemId()));
        // the location-name leg matches the item filed under "Beanshelf"
        // (the location NAME contains the query)
        assertTrue(matchingIds.contains(
                findStateByName(pagedItemCmd, "Rice-only").getItemId()));
        assertFalse(matchingIds.contains(nonMatch.getItemId()));
    }

    @Test
    public void getAllMatchingItemIdsSearchBranchRetainsDeepLinkFilter() {
        // the deep-link frozen id set ∩ search must behave exactly as
        // search() does: a tag match OUTSIDE the filter set is dropped
        ItemState beans = insertItem("Beans", null);
        insertItem("Sardines", "beans");
        ItemState filler = insertItem("Rice", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(new ArrayList<>(Arrays.asList(
                beans.getItemId(), filler.getItemId())));
        pagedItemCmd.search("beans");

        List<Long> matchingIds = pagedItemCmd.getAllMatchingItemIds().blockingGet();
        assertEquals(1, matchingIds.size());
        assertEquals(beans.getItemId(), matchingIds.get(0));
    }

    @Test
    public void getAllMatchingItemIdsSearchBranchRetainsTagFilter() {
        // "Ricebeans" matches the text query by name but carries no
        // selected tag: the search-branch resolution must drop it
        insertItem("Beans", "beans");
        insertItem("Ricebeans", "rice");

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));
        pagedItemCmd.search("beans");

        Set<String> names = idSetToNames(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(new HashSet<>(Collections.singletonList("Beans")), names);
    }

    @Test
    public void getAllMatchingItemIdsSearchBranchDropsArchivedMatchesInActiveMode() {
        // the search unions are archive-unfiltered: the archived "Beans"
        // row enters via its tag, the post-filter must drop it from the
        // ACTIVE id set (mirror of search()'s post-filter)
        insertItem("Beans", "beans");
        ItemState archived = insertItem("Archived Beans", "beans");
        archiveItem(archived);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("beans");
        // the visible page keeps the ACTIVE match only
        assertEquals(1, pagedItemCmd.getAllItems().size());
        assertEquals("Beans", pagedItemCmd.getAllItems().get(0).getItemName());

        Set<Long> matchingIds = new HashSet<>(
                pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(Collections.singleton(beansActiveId()), matchingIds);
    }

    private Long beansActiveId() {
        for (Item item : mItemDao.findAllItems()) {
            if ("Beans".equals(item.name)) {
                return item.id;
            }
        }
        return null;
    }

    @Test
    public void getAllMatchingItemIdsSearchBranchWithNoMatchReturnsEmptyList() {
        // an empty search union must short-circuit BEFORE any Room IN ()
        // (which throws on an empty collection)
        insertItem("Milk", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.search("zzznothing");

        assertTrue(pagedItemCmd.getAllMatchingItemIds().blockingGet().isEmpty());
    }

    @Test
    public void getAllMatchingItemIdsWithoutSearchResolvesTagFilterUnion() {
        // NO search text + tag filter active: the loadItems() branch's
        // tag path, limit-free
        insertItem("Milk", "beans");
        insertItem("Sardines", "beans");
        insertItem("Pasta", "rice");
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Arrays.asList("beans", "rice"));

        Set<String> names = idSetToNames(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(new HashSet<>(Arrays.asList("Milk", "Sardines", "Pasta")), names);
    }

    @Test
    public void getAllMatchingItemIdsWithoutSearchResolvesLocationFilterUnion() {
        ItemLocation kitchen = insertLocation("Kitchen", null);
        ItemLocation garage = insertLocation("Garage", null);
        insertItem("Milk", null, kitchen);
        insertItem("Drill", null, garage);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterLocationIds(Collections.singletonList(kitchen.id));

        Set<String> names = idSetToNames(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(new HashSet<>(Collections.singletonList("Milk")), names);
    }

    @Test
    public void getAllMatchingItemIdsWithoutSearchHonorsDeepLinkFrozenIds() {
        ItemState milk = insertItem("Milk", null);
        ItemState bread = insertItem("Bread", null);
        insertItem("Eggs", null);
        insertItem("Cheese", null);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setItemFilter(new ArrayList<>(Arrays.asList(
                milk.getItemId(), bread.getItemId())));

        Set<Long> matchingIds = new HashSet<>(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(new HashSet<>(Arrays.asList(milk.getItemId(), bread.getItemId())),
                matchingIds);
    }

    @Test
    public void getAllMatchingItemIdsRespectsArchiveMode() {
        insertItem("Active A", null);
        insertItem("Active B", null);
        ItemState archived = insertItem("Archived C", null);
        archiveItem(archived);

        PagedItemCmd activeCmd = new PagedItemCmd(mProvider);
        Set<Long> activeIds = new HashSet<>(activeCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(2, activeIds.size());
        assertFalse(activeIds.contains(archived.getItemId()));

        PagedItemCmd archivedCmd = new PagedItemCmd(mProvider);
        archivedCmd.setArchivedOnly(true);
        assertEquals(Collections.singletonList(archived.getItemId()),
                archivedCmd.getAllMatchingItemIds().blockingGet());

        // archived mode + filters mirrors loadItems(): the archived branch
        // short-circuits BEFORE the filter scopes, so the full archived id
        // list is resolved even with a tag filter set
        archivedCmd.setFilterTags(Collections.singletonList("beans"));
        assertEquals(Collections.singletonList(archived.getItemId()),
                archivedCmd.getAllMatchingItemIds().blockingGet());
    }

    @Test
    public void getAllMatchingItemIdsTagFilterBranchDropsArchivedMatchesInActiveMode() {
        // findItemIdsByTags has no archive filter: the archived row enters
        // the tag union, the post-filter must drop it from the ACTIVE id
        // set (mirror of loadItems()'s post-filter)
        insertItem("Beans", "beans");
        ItemState archived = insertItem("Archived Beans", "beans");
        archiveItem(archived);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        pagedItemCmd.setFilterTags(Collections.singletonList("beans"));

        Set<Long> matchingIds = new HashSet<>(pagedItemCmd.getAllMatchingItemIds().blockingGet());
        assertEquals(1, matchingIds.size());
        assertFalse(matchingIds.contains(archived.getItemId()));
        assertEquals(Collections.singleton(beansActiveId()), matchingIds);
    }

    @Test
    public void getAllMatchingItemIdsPlainBranchIsLimitFree() {
        // no search, no filters: the plain path's LIMIT query is replaced
        // by the unbounded archive-aware id list, so >100 active items are
        // all resolved
        for (int i = 0; i < 130; i++) {
            insertItem("Bulk " + i, null);
        }
        ItemState archived = insertItem("Bulk archived", null);
        archiveItem(archived);

        PagedItemCmd pagedItemCmd = new PagedItemCmd(mProvider);
        List<Long> matchingIds = pagedItemCmd.getAllMatchingItemIds().blockingGet();

        assertEquals(130, matchingIds.size());
        // deduplicated, stable: a set of exactly 130 distinct ids
        assertEquals(130, new HashSet<>(matchingIds).size());
        assertFalse(new HashSet<>(matchingIds).contains(archived.getItemId()));
    }

    private Set<String> idSetToNames(List<Long> itemIds) {
        Set<String> names = new HashSet<>();
        for (ItemState itemState : mItemDao.findItemStatesByIds(itemIds, null)) {
            names.add(itemState.getItemName());
        }
        return names;
    }

    private ItemState findStateByName(PagedItemCmd pagedItemCmd, String name) {
        for (ItemState itemState : pagedItemCmd.getAllItems()) {
            if (name.equals(itemState.getItemName())) {
                return itemState;
            }
        }
        return null;
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            // the direct executor runs the command inline on the calling
            // thread so the subject emissions are deterministic without latches
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            providerRegistry.register(ItemLocationDao.class, () -> mItemLocationDao);
        }
    }
}
