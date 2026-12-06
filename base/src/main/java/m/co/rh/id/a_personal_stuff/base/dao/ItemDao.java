package m.co.rh.id.a_personal_stuff.base.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Transaction;
import androidx.room.TypeConverters;
import androidx.room.Update;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.sqlite.db.SupportSQLiteQuery;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemLocationItemCount;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.room.converter.Converter;

@Dao
public abstract class ItemDao {
    /**
     * Maximum number of ids bound per IN(...) clause. SQLite's default
     * bind-variable cap is 999 (900 on some API levels) and the page limit
     * doubles up to 1600 (see PagedItemCmd#loadNextPage), so id lists must
     * be chunked (see also
     * {@link m.co.rh.id.a_personal_stuff.base.contributor.ModuleSpreadsheetContributor#PAGE_SIZE}).
     */
    public static final int SQLITE_IN_CHUNK_SIZE = 500;

    public enum QueryOrderBy {
        EXPIRED_DATE_TIME_ASC,
        EXPIRED_DATE_TIME_DESC,
        UPDATED_DATE_TIME_ASC,
        UPDATED_DATE_TIME_DESC,
        CREATED_DATE_TIME_ASC,
        CREATED_DATE_TIME_DESC,
        TAG_ASC,
        TAG_DESC,
    }

    @Transaction
    public void insertItem(ItemState itemState) {
        Item item = itemState.getItem();
        if (item != null) {
            Long itemId = insert(item);
            item.id = itemId;
            List<ItemImage> itemImages = itemState.getItemImages();
            if (itemImages != null && !itemImages.isEmpty()) {
                for (ItemImage itemImage : itemImages) {
                    itemImage.itemId = itemId;
                    itemImage.id = insert(itemImage);
                }
            }
            Collection<ItemTag> itemTags = itemState.getItemTags();
            if (itemTags != null && !itemTags.isEmpty()) {
                for (ItemTag itemTag : itemTags) {
                    itemTag.itemId = itemId;
                    itemTag.id = insert(itemTag);
                }
            }
        }
    }

    @Transaction
    public void updateItem(ItemState itemState) {
        Item item = itemState.getItem();
        if (item != null) {
            item.updatedDateTime = new Date();
            update(item);
        }
    }

    @Transaction
    public void deleteItem(ItemState itemState) {
        Item item = itemState.getItem();
        if (item != null) {
            delete(item);
            deleteItemImagesByItemId(item.id);
            deleteItemTagsByItemId(item.id);
        }
    }

    @Query("DELETE FROM item_image WHERE item_id = :itemId")
    protected abstract void deleteItemImagesByItemId(long itemId);

    @Query("DELETE FROM item_tag WHERE item_id = :itemId")
    protected abstract void deleteItemTagsByItemId(long itemId);

    @Insert
    protected abstract long insert(Item item);

    @Update
    protected abstract void update(Item item);

    @Delete
    protected abstract void delete(Item item);

    private List<ItemState> prepareItemState(List<Item> items) {
        if (items.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> itemIds = new ArrayList<>(items.size());
        for (Item item : items) {
            itemIds.add(item.id);
        }
        List<ItemImage> allItemImages = new ArrayList<>();
        List<ItemTag> allItemTags = new ArrayList<>();
        for (List<Long> itemIdsChunk : chunkIds(itemIds)) {
            allItemImages.addAll(findItemImagesByItemIds(itemIdsChunk));
            allItemTags.addAll(findItemTagsByItemIds(itemIdsChunk));
        }
        // one location lookup for the whole page: the distinct non-null
        // locationIds of this chunk's items (locations are user-created, so
        // the set is far below the bind cap and needs no chunking)
        Set<Long> locationIdSet = new LinkedHashSet<>();
        for (Item item : items) {
            if (item.locationId != null) {
                locationIdSet.add(item.locationId);
            }
        }
        List<ItemLocation> allItemLocations = locationIdSet.isEmpty() ?
                new ArrayList<>() :
                findItemLocationsByLocationIds(new ArrayList<>(locationIdSet));
        return assembleItemStates(items, allItemImages, allItemTags, allItemLocations);
    }

    /**
     * Pure grouping/assembly of pre-fetched images, tags and locations onto
     * their items, preserving the items-list order and the per-item
     * semantics: images/tags are only attached when that item's list is
     * non-empty and a location only when the item references one that is
     * present in {@code locations} (a dangling location_id - the location
     * row is gone - simply leaves the state locationless, same tolerance as
     * an empty child list). Package-private static so it stays unit-testable
     * without Room.
     */
    static List<ItemState> assembleItemStates(List<Item> items,
                                              List<ItemImage> images,
                                              List<ItemTag> tags,
                                              List<ItemLocation> locations) {
        Map<Long, List<ItemImage>> imagesByItemId = new HashMap<>();
        for (ItemImage itemImage : images) {
            List<ItemImage> itemImages = imagesByItemId.get(itemImage.itemId);
            if (itemImages == null) {
                itemImages = new ArrayList<>();
                imagesByItemId.put(itemImage.itemId, itemImages);
            }
            itemImages.add(itemImage);
        }
        Map<Long, List<ItemTag>> tagsByItemId = new HashMap<>();
        for (ItemTag itemTag : tags) {
            List<ItemTag> itemTags = tagsByItemId.get(itemTag.itemId);
            if (itemTags == null) {
                itemTags = new ArrayList<>();
                tagsByItemId.put(itemTag.itemId, itemTags);
            }
            itemTags.add(itemTag);
        }
        Map<Long, ItemLocation> locationsById = new HashMap<>();
        if (locations != null) {
            for (ItemLocation itemLocation : locations) {
                locationsById.put(itemLocation.id, itemLocation);
            }
        }
        List<ItemState> itemStates = new ArrayList<>(items.size());
        for (Item item : items) {
            ItemState itemState = new ItemState();
            itemState.updateItem(item);
            List<ItemImage> itemImages = imagesByItemId.get(item.id);
            if (itemImages != null && !itemImages.isEmpty()) {
                itemState.updateItemImages(itemImages);
            }
            List<ItemTag> itemTags = tagsByItemId.get(item.id);
            if (itemTags != null && !itemTags.isEmpty()) {
                itemState.updateItemTags(itemTags);
            }
            if (item.locationId != null) {
                ItemLocation itemLocation = locationsById.get(item.locationId);
                if (itemLocation != null) {
                    itemState.setItemLocation(itemLocation);
                }
            }
            itemStates.add(itemState);
        }
        return itemStates;
    }

    public static List<List<Long>> chunkIds(List<Long> ids) {
        List<List<Long>> chunks = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += SQLITE_IN_CHUNK_SIZE) {
            chunks.add(ids.subList(i, Math.min(i + SQLITE_IN_CHUNK_SIZE, ids.size())));
        }
        return chunks;
    }

    @Query("SELECT * FROM item_tag WHERE item_id = :itemId")
    protected abstract List<ItemTag> findItemTagsByItemId(Long itemId);

    @Query("SELECT * FROM item_image WHERE item_id IN (:itemIds)" +
            " ORDER BY created_date_time ASC, id ASC")
    public abstract List<ItemImage> findItemImagesByItemIds(List<Long> itemIds);

    @Query("SELECT * FROM item_tag WHERE item_id IN (:itemIds)")
    public abstract List<ItemTag> findItemTagsByItemIds(List<Long> itemIds);

    @Query("SELECT * FROM item WHERE archived = 0" +
            " AND (name LIKE '%'||:search||'%'" +
            " OR description LIKE '%'||:search||'%'" +
            " OR barcode LIKE '%'||:search||'%')")
    public abstract List<Item> searchItem(String search);

    /**
     * Search restricted to archived items - the exact {@link #searchItem(String)}
     * LIKE shape with {@code archived = 1} instead of {@code archived = 0},
     * so the archived-items page searches the same fields.
     */
    @Query("SELECT * FROM item WHERE archived = 1" +
            " AND (name LIKE '%'||:search||'%'" +
            " OR description LIKE '%'||:search||'%'" +
            " OR barcode LIKE '%'||:search||'%')")
    public abstract List<Item> searchArchivedItem(String search);

    @Query("SELECT * FROM item WHERE barcode LIKE '%'||:search||'%'")
    public abstract List<Item> searchItemBarcode(String search);

    @Query("SELECT * FROM item_tag WHERE tag LIKE '%'||:search||'%'")
    public abstract List<ItemTag> searchItemTag(String search);

    /**
     * Exact tag-name lookup for the tag filter: the OR-union of item ids
     * carrying ANY of the given tags. Queried through
     * {@link DaoBatchQueryUtil#queryInBatches} in
     * {@link #SQLITE_IN_CHUNK_SIZE} chunks so tag sets beyond the SQLite
     * bind cap cannot break the IN(...) list; the concatenated chunk
     * results are deduplicated into one union (SELECT DISTINCT only
     * dedups within a chunk, but an item holding tags from two chunks
     * must still appear once). Deliberately NOT archive-filtered - the
     * archive boundary is enforced by the caller's post-filter (same
     * contract as {@link #searchItemTag(String)}).
     */
    public List<Long> findItemIdsByTags(List<String> tags) {
        return new ArrayList<>(new LinkedHashSet<>(
                DaoBatchQueryUtil.queryInBatches(tags, this::findItemIdsByTagsChunk)));
    }

    @Query("SELECT DISTINCT item_id FROM item_tag WHERE tag IN (:tags)")
    protected abstract List<Long> findItemIdsByTagsChunk(List<String> tags);

    /**
     * Every distinct tag text in the tag filter picker, case-insensitively
     * ordered (NOCASE) so the picker rows are alphabetized regardless of
     * how the tags were typed.
     */
    @Query("SELECT DISTINCT tag FROM item_tag ORDER BY tag COLLATE NOCASE")
    public abstract List<String> findDistinctTags();

    // location filter query family (item-table side; the item_location
    // table itself is owned by ItemLocationDao)

    /**
     * Exact OR-union of item ids sitting in ANY of the given locations
     * (NOT recursive - a parent selection does not include the child
     * locations' items; callers expand the tree themselves). Queried
     * through {@link DaoBatchQueryUtil#queryInBatches} in
     * {@link #SQLITE_IN_CHUNK_SIZE} chunks like
     * {@link #findItemIdsByTags(List)}, but with NO output-dedup wrapper:
     * an item sits in at most one location, so after the util's input
     * dedup no row can land in two chunks (unlike tags, where one item
     * can carry two selected tags). Deliberately NOT archive-filtered -
     * the archive boundary is enforced by the caller's post-filter (same
     * contract as {@link #findItemIdsByTags(List)}).
     */
    public List<Long> findItemIdsByLocationIds(List<Long> locationIds) {
        return DaoBatchQueryUtil.queryInBatches(locationIds, this::findItemIdsByLocationIdsChunk);
    }

    @Query("SELECT DISTINCT id FROM item WHERE location_id IN (:locationIds)")
    protected abstract List<Long> findItemIdsByLocationIdsChunk(List<Long> locationIds);

    /**
     * Exact OR-union of ACTIVE item ids ({@code archived = 0}) sitting in
     * ANY of the given locations - the dashboard locations row's deep-link
     * set. Same NOT-recursive, chunked-through-
     * {@link DaoBatchQueryUtil#queryInBatches} and empty/null-input-safe
     * semantics (an empty or null list yields an empty result without
     * reaching the IN(...) query) as {@link #findItemIdsByLocationIds(List)},
     * including its no-output-dedup contract; locations are
     * user-created so the location-id input stays far below the bind cap
     * and the chunking is the sibling's defensive uniformity. Unlike the
     * sibling this IS archive-filtered, in the WHERE clause itself: this
     * lookup is a deep-link PRODUCER whose id set pins the active items
     * list directly, so its active-only contract must hold by construction,
     * consistent with the row's active-only
     * {@link #countItemsByLocationIds(List)} counts.
     */
    public List<Long> findActiveItemIdsByLocationIds(List<Long> locationIds) {
        return DaoBatchQueryUtil.queryInBatches(locationIds, this::findActiveItemIdsByLocationIdsChunk);
    }

    @Query("SELECT DISTINCT id FROM item WHERE location_id IN (:locationIds)" +
            " AND archived = 0")
    protected abstract List<Long> findActiveItemIdsByLocationIdsChunk(List<Long> locationIds);

    /**
     * Per-location ACTIVE item counts for the location picker's badges.
     * Caller must short-circuit on an empty ids list (Room binds one ?
     * per element, so an empty IN(...) is invalid SQL - same contract as
     * {@link #findItemLocationsByLocationIds(List)}); locations are
     * user-created so the list stays far below the bind cap and needs no
     * chunking. Locations with no (active) items are simply absent from
     * the result - callers treat a missing entry as zero.
     */
    @Query("SELECT location_id AS locationId, COUNT(*) AS itemCount" +
            " FROM item WHERE location_id IN (:locationIds) AND archived = 0" +
            " GROUP BY location_id")
    public abstract List<ItemLocationItemCount> countItemsByLocationIds(List<Long> locationIds);

    /**
     * Batch location lookup for {@link #prepareItemState}'s assembly. This
     * item_location-table read is declared here (instead of only in
     * ItemLocationDao) because the assembly runs inside ItemDao and Room
     * DAO instances cannot call each other - the same cross-table ownership
     * ItemDao already has over its item_image/item_tag queries. The SQL is
     * an intentional twin of
     * {@link ItemLocationDao#findItemLocationsByLocationIds(List)} - kept
     * in sync with it by hand for that same reason.
     * Caller must short-circuit on an empty ids list (empty IN(...) is
     * invalid SQL).
     */
    @Query("SELECT * FROM item_location WHERE id IN (:locationIds)")
    protected abstract List<ItemLocation> findItemLocationsByLocationIds(List<Long> locationIds);

    // bulk-edit (select-all) write family: every public wrapper takes ONE
    // chunk of ids (the callers chunk through {@link #chunkIds}, see
    // {@link #SQLITE_IN_CHUNK_SIZE}) and short-circuits a null/empty id
    // list to 0 WITHOUT reaching the IN (...) (Room binds one ? per
    // element, so an empty collection is invalid SQL - the same contract
    // as the read unions above). The updated_date_time bump travels in the
    // same UPDATE as the change (the IN(...) generalization of
    // ItemLocationDao#unlocateItems' discipline, mirroring
    // updateItem), so list sorts stay consistent after a bulk edit.

    /**
     * Bulk archive/unarchive toggle (the IN(...) generalization of
     * {@code ArchiveItemCmd}'s per-item update): the flag and the
     * updated_date_time bump land in ONE UPDATE. ONE chunk of ids per
     * call - callers chunk through {@link #chunkIds} (see
     * {@link #SQLITE_IN_CHUNK_SIZE}). A null or empty id list returns 0
     * without touching the database. Returns the number of item rows
     * toggled.
     */
    public int setArchivedByIds(List<Long> itemIds, boolean archived, Date updatedDateTime) {
        if (itemIds == null || itemIds.isEmpty()) {
            return 0;
        }
        return setArchivedByIdsChunk(itemIds, archived, updatedDateTime);
    }

    @TypeConverters({Converter.class})
    @Query("UPDATE item SET archived = :archived, updated_date_time = :updatedDateTime" +
            " WHERE id IN (:itemIds)")
    protected abstract int setArchivedByIdsChunk(List<Long> itemIds, boolean archived,
                                                 Date updatedDateTime);

    /**
     * Bulk move/clear of the items' location (the IN(...) generalization
     * of ItemLocationDao#unlocateItems, which stays untouched - it owns
     * its location-delete transaction): a non-null {@code locationId}
     * moves every given item INTO that location, a null one CLEARS their
     * location (the same "null = no location" convention as
     * Item#locationId). No parent/child expansion here - the caller
     * resolves the target location itself. ONE chunk of ids per call -
     * callers chunk through {@link #chunkIds} (see
     * {@link #SQLITE_IN_CHUNK_SIZE}). A null or empty id list returns 0
     * without touching the database. Returns the number of item rows
     * moved/cleared.
     */
    public int setLocationIdByIds(List<Long> itemIds, Long locationId, Date updatedDateTime) {
        if (itemIds == null || itemIds.isEmpty()) {
            return 0;
        }
        return setLocationIdByIdsChunk(itemIds, locationId, updatedDateTime);
    }

    @TypeConverters({Converter.class})
    @Query("UPDATE item SET location_id = :locationId, updated_date_time = :updatedDateTime" +
            " WHERE id IN (:itemIds)")
    protected abstract int setLocationIdByIdsChunk(List<Long> itemIds, Long locationId,
                                                   Date updatedDateTime);

    /**
     * Bulk add of ONE tag to ONE chunk of items in a single
     * INSERT...SELECT: the SELECT feeds the item rows and the NOT IN
     * sub-select skips every item already carrying the tag, so an
     * existing tag is never duplicated. The dedup is BINARY-EXACT (SQLite's
     * default BINARY comparison - no collation is declared on the tag
     * column): tag matching is case-sensitive app-wide and case-variants
     * still coexist, exactly like the single-item add, which does no dedup
     * at all. The sub-select's {@code item_id IS NOT NULL} guard is
     * load-bearing: item_tag.item_id is nullable in the schema, and a
     * single NULL row in a NOT IN sub-select would silently match nothing
     * and skip EVERY insert. ONE chunk of ids per call - callers chunk
     * through {@link #chunkIds} (see {@link #SQLITE_IN_CHUNK_SIZE}). A null
     * or empty id list is a no-op that never touches the database (Room
     * restricts INSERT queries to void/rowid returns, so there is no
     * inserted-row count; callers verify effects through reads).
     */
    public void addTagToItemIds(String tag, List<Long> itemIds, Date createdDateTime) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        addTagToItemIdsChunk(tag, itemIds, createdDateTime);
    }

    @TypeConverters({Converter.class})
    @Query("INSERT INTO item_tag (item_id, tag, created_date_time)" +
            " SELECT id, :tag, :createdDateTime FROM item" +
            " WHERE id IN (:itemIds)" +
            " AND id NOT IN (SELECT item_id FROM item_tag WHERE tag = :tag" +
            " AND item_id IS NOT NULL)")
    protected abstract void addTagToItemIdsChunk(String tag, List<Long> itemIds,
                                                 Date createdDateTime);

    /**
     * Bulk remove of ONE tag from ONE chunk of items: rows not carrying
     * the tag simply do not match (removing an absent tag is a no-op, not
     * an error). ONE chunk of ids per call - callers chunk through
     * {@link #chunkIds} (see {@link #SQLITE_IN_CHUNK_SIZE}). A null or
     * empty id list returns 0 without touching the database. Returns the
     * number of item_tag rows deleted.
     */
    public int removeTagFromItemIds(String tag, List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return 0;
        }
        return removeTagFromItemIdsChunk(tag, itemIds);
    }

    @Query("DELETE FROM item_tag WHERE tag = :tag AND item_id IN (:itemIds)")
    protected abstract int removeTagFromItemIdsChunk(String tag, List<Long> itemIds);

    // bulk-edit (select-all) transactional operations: ONE @Transaction per
    // bulk op, spanning fetch -> chunked writes -> (where applicable)
    // post-write re-fetch, so a mid-loop failure rolls the WHOLE operation
    // back instead of leaving a partial commit (same all-or-nothing shape
    // as ItemLocationDao#deleteLocation, whose foreign-table helpers live
    // in this DAO for exactly that reason). The transaction is
    // thread-confined: the commands run these on their executor thread and
    // broadcast strictly AFTER the method (and with it the transaction)
    // returns.

    /**
     * Deletes every given item in ONE transaction: the complete pre-delete
     * states are fetched INSIDE the transaction (removing the
     * fetch/delete interleave window), then
     * {@link #deleteItem(ItemState)} runs per state - identical per-state
     * semantics (item row + base child rows), now all-or-nothing: any
     * failure rolls back every delete. Returns the pre-delete states (the
     * payloads the caller broadcasts after the transaction commits). A
     * null or empty id list resolves to an empty list.
     */
    @Transaction
    public List<ItemState> deleteItemStatesByIds(List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<ItemState> itemStates = findItemStatesByIdsChunked(itemIds, null);
        for (ItemState itemState : itemStates) {
            deleteItem(itemState);
        }
        return itemStates;
    }

    /**
     * Archive/unarchive toggle for a whole id set in ONE transaction: the
     * complete states are fetched inside the transaction, then
     * {@link #setArchivedByIds(List, boolean, Date)} runs per id chunk
     * with the caller's ONE shared timestamp. Returns the fetched
     * (pre-write) states - the caller patches the flag/timestamp onto them
     * for the emission. Any failure rolls back every toggle. A null or
     * empty id list resolves to an empty list.
     */
    @Transaction
    public List<ItemState> setArchivedStatesByIds(List<Long> itemIds, boolean archived,
                                                  Date now) {
        if (itemIds == null || itemIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<ItemState> itemStates = findItemStatesByIdsChunked(itemIds, null);
        for (List<Long> chunk : chunkIds(itemIds)) {
            setArchivedByIds(chunk, archived, now);
        }
        return itemStates;
    }

    /**
     * Location move/clear for a whole id set in ONE transaction: the
     * chunked writes run first, then the affected states are RE-FETCHED
     * INSIDE the transaction so the returned payloads carry the NEW
     * location (a pre-write snapshot would render stale location
     * breadcrumbs). Any failure rolls back every move. A null or empty id
     * list resolves to an empty list.
     */
    @Transaction
    public List<ItemState> setLocationIdStatesByIds(List<Long> itemIds, Long locationId,
                                                    Date now) {
        if (itemIds == null || itemIds.isEmpty()) {
            return new ArrayList<>();
        }
        for (List<Long> chunk : chunkIds(itemIds)) {
            setLocationIdByIds(chunk, locationId, now);
        }
        return findItemStatesByIdsChunked(itemIds, null);
    }

    /**
     * Bulk tag add for a whole id set in ONE transaction: every tag is
     * added per {@link #addTagToItemIds(String, List, Date)} chunk call
     * (tag x chunk), then the affected states are RE-FETCHED INSIDE the
     * transaction so the returned payloads carry the NEW tag rows. Any
     * failure rolls back every insert. A null or empty id OR tag list
     * resolves to an empty list without any write.
     */
    @Transaction
    public List<ItemState> addTagStatesToItemIds(List<Long> itemIds, List<String> tags,
                                                 Date now) {
        if (itemIds == null || itemIds.isEmpty()
                || tags == null || tags.isEmpty()) {
            return new ArrayList<>();
        }
        for (String tag : tags) {
            for (List<Long> chunk : chunkIds(itemIds)) {
                addTagToItemIds(tag, chunk, now);
            }
        }
        return findItemStatesByIdsChunked(itemIds, null);
    }

    /**
     * Bulk tag remove for a whole id set in ONE transaction - the exact
     * mirror of {@link #addTagStatesToItemIds(List, List, Date)}: every
     * tag is removed per {@link #removeTagFromItemIds(String, List)} chunk
     * call (tag x chunk), then the affected states are RE-FETCHED INSIDE
     * the transaction so the returned payloads carry the REDUCED tag rows.
     * Any failure rolls back every delete. A null or empty id OR tag list
     * resolves to an empty list without any write.
     */
    @Transaction
    public List<ItemState> removeTagStatesFromItemIds(List<Long> itemIds, List<String> tags) {
        if (itemIds == null || itemIds.isEmpty()
                || tags == null || tags.isEmpty()) {
            return new ArrayList<>();
        }
        for (String tag : tags) {
            for (List<Long> chunk : chunkIds(itemIds)) {
                removeTagFromItemIds(tag, chunk);
            }
        }
        return findItemStatesByIdsChunked(itemIds, null);
    }

    /**
     * Exact (=) barcode match, most-recent-first (created DESC, id DESC as
     * the tiebreaker): used by the scan-to-recall lookups. Deliberately
     * case-sensitive instead of LIKE (EAN/UPC barcodes) and deliberately NOT
     * archive-filtered so archived items stay recallable.
     */
    @Query("SELECT * FROM item WHERE barcode = :barcode ORDER BY created_date_time DESC, id DESC")
    public abstract List<Item> findItemsByBarcode(String barcode);

    public List<ItemState> findItemStatesByBarcode(String barcode) {
        return prepareItemState(findItemsByBarcode(barcode));
    }

    public List<ItemState> findItemStateWithLimit(int limit, QueryOrderBy queryOrderBy) {
        return findItemStatesWhereWithLimit(WHERE_ACTIVE, limit, queryOrderBy);
    }

    /**
     * Paged list restricted to archived items (the archived-items page's
     * load path) - same ordering and paging semantics as
     * {@link #findItemStateWithLimit(int, QueryOrderBy)}.
     */
    public List<ItemState> findArchivedItemStatesWithLimit(int limit, QueryOrderBy queryOrderBy) {
        return findItemStatesWhereWithLimit(WHERE_ARCHIVED, limit, queryOrderBy);
    }

    /**
     * Paged list with NO archive filter (every item row, active and
     * archived). Used by the backup/export paths, which must never drop
     * archived rows.
     */
    public List<ItemState> findAllItemStatesWithLimit(int limit, QueryOrderBy queryOrderBy) {
        return findItemStatesWhereWithLimit(null, limit, queryOrderBy);
    }

    /**
     * WHERE fragment shared by the {@link #findItemsRaw} wrappers. The
     * fragment comes ONLY from the constants in this class - never user
     * input - which is the injection boundary that makes the string
     * concatenation in the @RawQuery builders safe (same contract as
     * {@link #orderClause(QueryOrderBy)}).
     */
    private static final String WHERE_ACTIVE = " WHERE archived = 0";
    private static final String WHERE_ARCHIVED = " WHERE archived = 1";

    private List<ItemState> findItemStatesWhereWithLimit(String whereClause,
                                                         int limit,
                                                         QueryOrderBy queryOrderBy) {
        String sql = "SELECT * FROM item"
                + (whereClause == null ? "" : whereClause)
                + orderClause(queryOrderBy) + " LIMIT ?";
        return prepareItemState(findItemsRaw(new SimpleSQLiteQuery(sql, new Object[]{limit})));
    }

    @RawQuery
    protected abstract List<Item> findItemsRaw(SupportSQLiteQuery query);

    @RawQuery
    protected abstract List<Long> findItemIdsRaw(SupportSQLiteQuery query);

    /**
     * ORDER BY fragment per {@link QueryOrderBy}, identical to the former
     * hand-written @Query sort matrix: the null/default composite is
     * expired DESC, updated DESC, created DESC and the single-key variants
     * have no tiebreaker. The TAG_* variants order by each item's minimum
     * tag via a correlated subquery (SQLite has no MIN() OVER window on
     * older API levels), so tagless items (NULL key) sort first on ASC and
     * last on DESC. The fragment comes ONLY from this enum - never
     * user input - which is the injection boundary that makes the string
     * concatenation in the @RawQuery wrappers safe.
     */
    private static String orderClause(QueryOrderBy queryOrderBy) {
        if (queryOrderBy == null) {
            return " ORDER BY expired_date_time DESC, updated_date_time DESC, created_date_time DESC";
        }
        switch (queryOrderBy) {
            case EXPIRED_DATE_TIME_ASC:
                return " ORDER BY expired_date_time ASC";
            case EXPIRED_DATE_TIME_DESC:
                return " ORDER BY expired_date_time DESC";
            case UPDATED_DATE_TIME_ASC:
                return " ORDER BY updated_date_time ASC";
            case UPDATED_DATE_TIME_DESC:
                return " ORDER BY updated_date_time DESC";
            case CREATED_DATE_TIME_ASC:
                return " ORDER BY created_date_time ASC";
            case CREATED_DATE_TIME_DESC:
                return " ORDER BY created_date_time DESC";
            case TAG_ASC:
                return " ORDER BY (SELECT MIN(tag) FROM item_tag" +
                        " WHERE item_tag.item_id = item.id) ASC";
            case TAG_DESC:
                return " ORDER BY (SELECT MIN(tag) FROM item_tag" +
                        " WHERE item_tag.item_id = item.id) DESC";
            default:
                return " ORDER BY expired_date_time DESC, updated_date_time DESC, created_date_time DESC";
        }
    }

    private static String placeholders(int count) {
        StringBuilder stringBuilder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                stringBuilder.append(',');
            }
            stringBuilder.append('?');
        }
        return stringBuilder.toString();
    }

    @Insert
    protected abstract long insert(ItemImage itemImage);

    @Delete
    protected abstract void delete(ItemImage itemImage);

    @Query("SELECT * FROM item_image WHERE item_id = :itemId ORDER BY created_date_time ASC, id ASC")
    public abstract List<ItemImage> findItemImagesByItemId(long itemId);

    @Transaction
    public void deleteItemImages(List<ItemImage> itemImages) {
        if (itemImages != null && !itemImages.isEmpty()) {
            for (ItemImage itemImage : itemImages) {
                delete(itemImage);
            }
        }
    }

    public List<ItemState> findItemStatesByIds(List<Long> itemId) {
        return findItemStatesByIds(itemId, null);
    }

    public List<ItemState> findItemStatesByIds(List<Long> itemId, QueryOrderBy queryOrderBy) {
        String sql = "SELECT * FROM item WHERE id IN (" + placeholders(itemId.size()) + ")"
                + orderClause(queryOrderBy);
        return prepareItemState(findItemsRaw(new SimpleSQLiteQuery(sql, itemId.toArray())));
    }

    /**
     * {@link #findItemStatesByIds(List, QueryOrderBy)} for id sets that can
     * outgrow the SQLite bind cap: the tag filter's union is user-data-sized
     * (one tag can match arbitrarily many items), so its ids must be
     * fetched chunk by chunk (see {@link #SQLITE_IN_CHUNK_SIZE}). The
     * GLOBAL order is established FIRST by a bind-free ORDER BY over the
     * whole item table - exact {@link #orderClause(QueryOrderBy)} semantics
     * with no duplicated Java comparator - then the surviving ids are
     * chunked in that order ({@link #chunkIds(List)}) and fetched per chunk
     * (same concatenate-per-chunk assembly as {@link #prepareItemState}),
     * which preserves the global order UP TO tie-groups: rows sharing the
     * ORDER BY key have unspecified order in either path (the same tie
     * contract as the unchunked {@link #findItemStatesByIds(List, QueryOrderBy)};
     * the per-chunk ORDER BY is redundant but consistent), so a tie-group
     * may come back ordered differently than the single-statement fetch.
     * Small sets skip the extra statement and behave exactly like
     * {@link #findItemStatesByIds(List, QueryOrderBy)}.
     */
    public List<ItemState> findItemStatesByIdsChunked(List<Long> itemIds, QueryOrderBy queryOrderBy) {
        if (itemIds.size() <= SQLITE_IN_CHUNK_SIZE) {
            return findItemStatesByIds(itemIds, queryOrderBy);
        }
        Set<Long> filterIds = new LinkedHashSet<>(itemIds);
        List<Long> filteredIds = new ArrayList<>();
        for (Long itemId : findItemIdsRaw(new SimpleSQLiteQuery(
                "SELECT id FROM item" + orderClause(queryOrderBy)))) {
            if (filterIds.contains(itemId)) {
                filteredIds.add(itemId);
            }
        }
        List<ItemState> itemStates = new ArrayList<>(filteredIds.size());
        for (List<Long> chunk : chunkIds(filteredIds)) {
            itemStates.addAll(findItemStatesByIds(chunk, queryOrderBy));
        }
        return itemStates;
    }

    @Transaction
    public void insertItemImage(ItemImage itemImage) {
        itemImage.id = insert(itemImage);
    }

    @Query("SELECT * FROM item_image WHERE file_name = :fileName")
    public abstract ItemImage findItemImageByFileName(String fileName);

    @Insert
    public abstract long insert(ItemTag itemTag);

    @Delete
    public abstract void delete(ItemTag itemTag);

    @Transaction
    public void insertTag(ItemTag itemTag) {
        itemTag.id = insert(itemTag);
    }

    @Query("SELECT * FROM item WHERE id = :itemId")
    public abstract Item findItemById(long itemId);

    @Query("SELECT * FROM item")
    public abstract List<Item> findAllItems();

    @Query("SELECT id FROM item")
    public abstract List<Long> getAllItemIds();

    /**
     * The archive-aware select-all id list: every item id on the given
     * archive side ({@code archivedOnly = true} pins the ARCHIVED rows,
     * false the ACTIVE ones) - the bulk edit's select-all resolves its id
     * set through this variant, which must respect the same archive
     * boundary as the list the user sees. The overlap with
     * {@link #getAllItemIds()} in the unfiltered-looking shape is
     * deliberate: getAllItemIds is the export/backup shape (no archive
     * parameter at all), this one is its archive-aware sibling. No ORDER
     * BY: consumers treat the result as a set (deduplicated, stable
     * rowid-ordered via LinkedHashSet), matching the unfiltered sibling's
     * contract.
     */
    public List<Long> findAllItemIds(boolean archivedOnly) {
        String sql = archivedOnly
                ? "SELECT id FROM item WHERE archived = 1"
                : "SELECT id FROM item WHERE archived = 0";
        return findItemIdsRaw(new SimpleSQLiteQuery(sql));
    }

    /**
     * Active items only: archived items must not surface in the dashboard
     * totals or alert computations. Use {@link #countAllItems()} for the
     * unfiltered count (exports/backup cover totals).
     */
    @Query("SELECT COUNT(*) FROM item WHERE archived = 0")
    public abstract int countItems();

    /**
     * Unfiltered COUNT across active AND archived items (backups/exports).
     */
    @Query("SELECT COUNT(*) FROM item")
    public abstract int countAllItems();

    /**
     * Active items only - see {@link #countItems()}. Use
     * {@link #sumInventoryValueIncludingArchived()} for the unfiltered sum.
     */
    @Query("SELECT SUM(price * amount) FROM item WHERE archived = 0")
    public abstract Double sumInventoryValue();

    /**
     * Unfiltered SUM across active AND archived items (exports with
     * archived items included).
     */
    @Query("SELECT SUM(price * amount) FROM item")
    public abstract Double sumInventoryValueIncludingArchived();

    @TypeConverters({Converter.class})
    @Query("SELECT * FROM item WHERE archived = 0" +
            " AND expired_date_time IS NOT NULL" +
            " AND expired_date_time <= :to" +
            " ORDER BY expired_date_time ASC, id ASC")
    public abstract List<Item> findItemsExpiringBefore(Date to);

    @TypeConverters({Converter.class})
    @Query("SELECT COUNT(*) FROM item WHERE archived = 0" +
            " AND expired_date_time IS NOT NULL" +
            " AND expired_date_time <= :to")
    public abstract int countItemsExpiringBefore(Date to);

    @Query("SELECT * FROM item WHERE archived = 0" +
            " AND min_amount IS NOT NULL" +
            " AND min_amount > 0" +
            " ORDER BY id ASC")
    public abstract List<Item> findItemsWithMinAmount();
}
