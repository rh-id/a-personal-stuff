package m.co.rh.id.a_personal_stuff.base.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.TypeConverters;
import androidx.room.Update;

import java.util.Date;
import java.util.List;

import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.room.converter.Converter;

@Dao
public abstract class ItemLocationDao {
    @Insert
    public abstract long insert(ItemLocation itemLocation);

    @Transaction
    public void insertLocation(ItemLocation itemLocation) {
        itemLocation.id = insert(itemLocation);
    }

    @Update
    public abstract void update(ItemLocation itemLocation);

    @Delete
    public abstract void delete(ItemLocation itemLocation);

    /**
     * The location tree picker's listing: case-insensitively ordered
     * (NOCASE) so rows are alphabetized regardless of how the names were
     * typed. The returned row order only groups by name - the tree
     * structure itself is rebuilt by the caller from parent_location_id.
     */
    @Query("SELECT * FROM item_location ORDER BY name COLLATE NOCASE")
    public abstract List<ItemLocation> findAll();

    @Query("SELECT * FROM item_location WHERE id = :id")
    public abstract ItemLocation findItemLocationById(Long id);

    /**
     * Location-name search for the items-list search union (same LIKE shape
     * as {@code ItemDao#searchItemTag(String)}): every location whose name
     * contains the query matches, and the caller expands the matched ids to
     * their descendants before resolving the items sitting in them.
     * Deliberately NOT archive-filtered - the item_location table has no
     * archive column; the archive boundary stays the caller's post-filter
     * (same contract as {@code ItemDao#searchItemTag(String)}).
     */
    @Query("SELECT * FROM item_location WHERE name LIKE '%' || :search || '%'")
    public abstract List<ItemLocation> searchItemLocation(String search);

    /**
     * Batch lookup for the item-state assembly. Caller must short-circuit
     * on an empty ids list (Room binds one ? per element, so an empty
     * IN(...) is invalid SQL - same contract as ItemDao's IN(...) queries);
     * the list is NOT chunked because locations are user-created and
     * therefore far below the SQLite bind cap. The SQL is an intentional
     * twin of ItemDao's protected findItemLocationsByLocationIds (the copy
     * the item-state assembly actually runs) - kept in sync with it by
     * hand because Room DAOs cannot call each other.
     */
    @Query("SELECT * FROM item_location WHERE id IN (:locationIds)")
    public abstract List<ItemLocation> findItemLocationsByLocationIds(List<Long> locationIds);

    @Query("UPDATE item_location SET parent_location_id = :newParentLocationId" +
            " WHERE parent_location_id = :locationId")
    protected abstract int promoteChildLocations(long locationId, Long newParentLocationId);

    @TypeConverters({Converter.class})
    @Query("UPDATE item SET location_id = NULL, updated_date_time = :updatedDateTime" +
            " WHERE location_id = :locationId")
    protected abstract int unlocateItems(long locationId, Date updatedDateTime);

    /**
     * Deletes a location in ONE transaction (same shape as
     * ItemDao#deleteItem): (1) the deleted location's child locations are
     * promoted to its own parent, so the tree stays connected and deleting
     * a root turns its children into roots; (2) the items sitting directly
     * in the location are unlocated (updated_date_time is bumped like any
     * other item update, see ItemDao#updateItem); (3) the row itself is
     * removed. The unlocate UPDATE lives here instead of ItemDao because
     * it must run inside this very transaction - Room DAO instances cannot
     * call each other - mirroring how ItemDao#deleteItem owns its
     * item_image/item_tag delete helpers.
     */
    @Transaction
    public void deleteLocation(ItemLocation location) {
        // promote FIRST: the row is still present while its children are
        // re-parented (order does not matter for correctness here, but
        // promoting before the delete keeps the read-modify reasoning
        // simple)
        promoteChildLocations(location.id, location.parentLocationId);
        unlocateItems(location.id, new Date());
        delete(location);
    }
}
