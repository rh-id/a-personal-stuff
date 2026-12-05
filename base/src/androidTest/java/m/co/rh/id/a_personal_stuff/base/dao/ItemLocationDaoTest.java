package m.co.rh.id.a_personal_stuff.base.dao;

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

import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.model.ItemLocationItemCount;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;

/**
 * Pins the {@link ItemLocationDao} CRUD surface and the deleteLocation
 * transaction: child locations are promoted to the deleted location's own
 * parent (roots' children become roots), the location's items are unlocated
 * with a updated_date_time bump (the ItemDao#updateItem freshness
 * convention) and the row itself is gone. Also pins the item-table side
 * helpers in {@link ItemDao} (findItemIdsByLocationIds,
 * countItemsByLocationIds).
 */
@RunWith(AndroidJUnit4.class)
public class ItemLocationDaoTest {

    private AppDatabase mAppDb;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mAppDb = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mAppDb.itemDao();
        mItemLocationDao = mAppDb.itemLocationDao();
    }

    @After
    public void tearDown() {
        if (mAppDb != null) {
            mAppDb.close();
        }
    }

    private static ItemLocation location(String name, Long parentLocationId) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        itemLocation.parentLocationId = parentLocationId;
        return itemLocation;
    }

    private ItemLocation insertLocation(String name, Long parentLocationId) {
        ItemLocation itemLocation = location(name, parentLocationId);
        mItemLocationDao.insertLocation(itemLocation);
        return itemLocation;
    }

    private long insertItem(String name, Long locationId, Date updatedDateTime) {
        Item item = new Item();
        item.name = name;
        item.amount = 1;
        item.createdDateTime = new Date(0L);
        item.updatedDateTime = updatedDateTime;
        item.locationId = locationId;
        ItemState itemState = new ItemState();
        itemState.updateItem(item);
        mItemDao.insertItem(itemState);
        return item.id;
    }

    // CRUD + listing

    @Test
    public void insertLocationAssignsGeneratedId() {
        ItemLocation root = insertLocation("Garage", null);
        ItemLocation child = insertLocation("Shelf", root.id);

        assertNotNull(root.id);
        assertNotNull(child.id);
        // both rows persist with their fields intact
        ItemLocation persistedChild = mItemLocationDao.findItemLocationById(child.id);
        assertNotNull(persistedChild);
        assertEquals("Shelf", persistedChild.name);
        assertEquals(root.id, persistedChild.parentLocationId);
    }

    @Test
    public void updatePersistsNameAndParentChanges() {
        ItemLocation root = insertLocation("Garage", null);
        ItemLocation orphan = insertLocation("Box", null);

        orphan.name = "Renamed box";
        orphan.parentLocationId = root.id;
        mItemLocationDao.update(orphan);

        ItemLocation persisted = mItemLocationDao.findItemLocationById(orphan.id);
        assertNotNull(persisted);
        assertEquals("Renamed box", persisted.name);
        assertEquals(root.id, persisted.parentLocationId);
        // untouched sibling data stays intact
        assertEquals("Garage", mItemLocationDao.findItemLocationById(root.id).name);
    }

    @Test
    public void deleteRemovesRowOnly() {
        ItemLocation location = insertLocation("Temporary", null);
        mItemLocationDao.delete(location);
        assertNull(mItemLocationDao.findItemLocationById(location.id));
    }

    @Test
    public void findAllOrdersNamesCaseInsensitively() {
        // insertion order deliberately unsorted, mixed case names
        insertLocation("cherry", null);
        insertLocation("Apple", null);
        insertLocation("banana", null);

        List<ItemLocation> all = mItemLocationDao.findAll();
        assertEquals(3, all.size());
        assertEquals("Apple", all.get(0).name);
        assertEquals("banana", all.get(1).name);
        assertEquals("cherry", all.get(2).name);

        // the entity's Java-side compareTo (String.CASE_INSENSITIVE_ORDER)
        // must agree with the DAO's NOCASE listing so both sorts stay
        // consistent
        List<ItemLocation> javaSorted = new ArrayList<>(all);
        Collections.sort(javaSorted);
        for (int i = 0; i < all.size(); i++) {
            assertEquals(all.get(i).name, javaSorted.get(i).name);
        }
    }

    @Test
    public void findItemLocationsByLocationIdsReturnsOnlyRequestedRows() {
        ItemLocation garage = insertLocation("Garage", null);
        insertLocation("Attic", null);
        ItemLocation shelf = insertLocation("Shelf", garage.id);

        List<ItemLocation> found = mItemLocationDao.findItemLocationsByLocationIds(
                new ArrayList<>(Arrays.asList(garage.id, shelf.id)));
        assertEquals(2, found.size());
        assertEquals(new HashSet<>(Arrays.asList(garage.id, shelf.id)),
                new HashSet<>(Arrays.asList(found.get(0).id, found.get(1).id)));

        // unknown ids match nothing
        assertTrue(mItemLocationDao.findItemLocationsByLocationIds(
                new ArrayList<>(Collections.singletonList(987654321L))).isEmpty());
    }

    // findItemIdsByLocationIds (ItemDao side)

    @Test
    public void findItemIdsByLocationIdsUnionsDeduplicatesAndIgnoresUnknownIds() {
        ItemLocation garage = insertLocation("Garage", null);
        ItemLocation shelf = insertLocation("Shelf", garage.id);
        long inGarage = insertItem("drill", garage.id, new Date(0L));
        long inGarageToo = insertItem("screwdriver", garage.id, new Date(0L));
        long onShelf = insertItem("spare-bit", shelf.id, new Date(0L));
        insertItem("loose", null, new Date(0L));

        // single location: exactly its items (the location's own children
        // are NOT recursive - shelf.id is not in the query)
        assertEquals(new HashSet<>(Arrays.asList(inGarage, inGarageToo)),
                new HashSet<>(mItemDao.findItemIdsByLocationIds(
                        new ArrayList<>(Collections.singletonList(garage.id)))));

        // OR-union over two locations, deduplicated (drill/screwdriver once each)
        List<Long> unionIds = mItemDao.findItemIdsByLocationIds(
                new ArrayList<>(Arrays.asList(garage.id, shelf.id)));
        assertEquals(3, unionIds.size());
        assertEquals(new HashSet<>(Arrays.asList(inGarage, inGarageToo, onShelf)),
                new HashSet<>(unionIds));

        // unknown location id matches nothing
        assertTrue(mItemDao.findItemIdsByLocationIds(
                new ArrayList<>(Collections.singletonList(987654321L))).isEmpty());
        // empty selection matches nothing without touching the IN(...) query
        assertTrue(mItemDao.findItemIdsByLocationIds(new ArrayList<>()).isEmpty());
    }

    @Test
    public void findItemIdsByLocationIdsIncludesArchivedItems() {
        // deliberately NOT archive-filtered: the archive boundary is the
        // caller's post-filter (same contract as findItemIdsByTags)
        ItemLocation garage = insertLocation("Garage", null);
        long active = insertItem("drill", garage.id, new Date(0L));
        long archived = insertItem("old-box", garage.id, new Date(0L));
        Item persistedArchived = mItemDao.findItemById(archived);
        persistedArchived.archived = true;
        ItemState itemState = new ItemState();
        itemState.updateItem(persistedArchived);
        mItemDao.updateItem(itemState);

        assertEquals(new HashSet<>(Arrays.asList(active, archived)),
                new HashSet<>(mItemDao.findItemIdsByLocationIds(
                        new ArrayList<>(Collections.singletonList(garage.id)))));
    }

    // countItemsByLocationIds (ItemDao side)

    @Test
    public void countItemsByLocationIdsCountsActiveItemsOnly() {
        ItemLocation garage = insertLocation("Garage", null);
        ItemLocation attic = insertLocation("Attic", null);
        insertItem("drill", garage.id, new Date(0L));
        insertItem("screwdriver", garage.id, new Date(0L));
        long archivedInGarage = insertItem("old-box", garage.id, new Date(0L));
        Item persistedArchived = mItemDao.findItemById(archivedInGarage);
        persistedArchived.archived = true;
        ItemState archivedState = new ItemState();
        archivedState.updateItem(persistedArchived);
        mItemDao.updateItem(archivedState);
        insertItem("suitcase", attic.id, new Date(0L));
        // a location with no items at all
        ItemLocation empty = insertLocation("Basement", null);

        assertEquals(2, countFor(garage.id));
        assertEquals(1, countFor(attic.id));
        // locations without active items are absent from the result
        assertTrue(mItemDao.countItemsByLocationIds(
                new ArrayList<>(Collections.singletonList(empty.id))).isEmpty());
        assertEquals(0, countFor(empty.id));
    }

    private int countFor(long locationId) {
        List<ItemLocationItemCount> counts = mItemDao.countItemsByLocationIds(
                new ArrayList<>(Collections.singletonList(locationId)));
        for (ItemLocationItemCount count : counts) {
            if (count.locationId == locationId) {
                return count.itemCount;
            }
        }
        return 0;
    }

    // deleteLocation transaction

    /**
     * Builds root -> mid -> leaf with one item directly in each level.
     */
    private ItemLocation[] buildTreeWithItems() {
        ItemLocation root = insertLocation("root", null);
        ItemLocation mid = insertLocation("mid", root.id);
        ItemLocation leaf = insertLocation("leaf", mid.id);
        insertItem("root-item", root.id, new Date(0L));
        insertItem("mid-item", mid.id, new Date(0L));
        insertItem("leaf-item", leaf.id, new Date(0L));
        return new ItemLocation[]{root, mid, leaf};
    }

    @Test
    public void deleteMidTreeLocationPromotesChildrenAndUnlocatesItsItems() {
        ItemLocation[] tree = buildTreeWithItems();
        ItemLocation root = tree[0];
        ItemLocation mid = tree[1];
        ItemLocation leaf = tree[2];

        long midItemId = findItemIdByName("mid-item");
        assertEquals(mid.id, mItemDao.findItemById(midItemId).locationId);

        mItemLocationDao.deleteLocation(mid);

        // mid's row is gone
        assertNull(mItemLocationDao.findItemLocationById(mid.id));
        // leaf was promoted to mid's parent (root)
        ItemLocation promotedLeaf = mItemLocationDao.findItemLocationById(leaf.id);
        assertNotNull(promotedLeaf);
        assertEquals(root.id, promotedLeaf.parentLocationId);
        // mid's item is unlocated...
        Item unlocatedItem = mItemDao.findItemById(midItemId);
        assertNull(unlocatedItem.locationId);
        // ...with the updateItem freshness bump (created stays at epoch)
        assertNotNull(unlocatedItem.updatedDateTime);
        assertTrue(unlocatedItem.updatedDateTime.after(new Date(0L)));
        assertEquals(new Date(0L), unlocatedItem.createdDateTime);
        // unrelated rows are untouched
        assertEquals(root.id,
                mItemDao.findItemById(findItemIdByName("root-item")).locationId);
        assertEquals(leaf.id,
                mItemDao.findItemById(findItemIdByName("leaf-item")).locationId);
    }

    @Test
    public void deleteRootLocationTurnsChildrenIntoRoots() {
        ItemLocation[] tree = buildTreeWithItems();
        ItemLocation root = tree[0];
        ItemLocation mid = tree[1];
        ItemLocation leaf = tree[2];

        mItemLocationDao.deleteLocation(root);

        assertNull(mItemLocationDao.findItemLocationById(root.id));
        // mid is promoted from root-child to ROOT (null parent)
        ItemLocation promotedMid = mItemLocationDao.findItemLocationById(mid.id);
        assertNotNull(promotedMid);
        assertNull(promotedMid.parentLocationId);
        // leaf still hangs under mid
        assertEquals(mid.id,
                mItemLocationDao.findItemLocationById(leaf.id).parentLocationId);
        // root's own item is unlocated
        assertNull(mItemDao.findItemById(findItemIdByName("root-item")).locationId);
    }

    @Test
    public void deleteLeafLocationLeavesTreeAndOtherItemsUntouched() {
        ItemLocation[] tree = buildTreeWithItems();
        ItemLocation root = tree[0];
        ItemLocation mid = tree[1];
        ItemLocation leaf = tree[2];

        mItemLocationDao.deleteLocation(leaf);

        assertNull(mItemLocationDao.findItemLocationById(leaf.id));
        // mid keeps its parent, root keeps its item
        assertEquals(root.id,
                mItemLocationDao.findItemLocationById(mid.id).parentLocationId);
        assertEquals(root.id,
                mItemDao.findItemById(findItemIdByName("root-item")).locationId);
        assertEquals(mid.id,
                mItemDao.findItemById(findItemIdByName("mid-item")).locationId);
    }

    /**
     * Fallback lookup by unique test name - the DAO has no by-name query,
     * so the tests scan the full item list.
     */
    private long findItemIdByName(String name) {
        for (Item item : mItemDao.findAllItems()) {
            if (name.equals(item.name)) {
                return item.id;
            }
        }
        throw new AssertionError("item not found: " + name);
    }
}
