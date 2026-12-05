package m.co.rh.id.a_personal_stuff.base.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.TypeConverters;

import java.io.Serializable;
import java.util.Date;

import m.co.rh.id.a_personal_stuff.base.room.converter.Converter;

@Entity(tableName = "item_location")
public class ItemLocation implements Comparable<ItemLocation>, Serializable, Cloneable {
    @PrimaryKey(autoGenerate = true)
    public Long id;

    @ColumnInfo(name = "name")
    public String name;

    /**
     * ItemLocation.id of the parent location, null = root location. A
     * logical self-reference only: like ItemTag.itemId, there is NO
     * database-level FK constraint (SQLite FK enforcement is off by
     * default in Room and a missing parent must not break reads), so the
     * tree integrity is maintained by the commands instead.
     */
    @ColumnInfo(name = "parent_location_id")
    public Long parentLocationId;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "created_date_time")
    public Date createdDateTime;

    public ItemLocation() {
        createdDateTime = new Date();
    }

    /**
     * Case-insensitive by name (String.CASE_INSENSITIVE_ORDER) so a
     * Java-side sort matches the DAO's "ORDER BY name COLLATE NOCASE"
     * listing. Null names sort first, mirroring SQLite's NULL-first ASC
     * ordering.
     */
    @Override
    public int compareTo(ItemLocation itemLocation) {
        if (name != null && itemLocation.name != null) {
            return String.CASE_INSENSITIVE_ORDER.compare(name, itemLocation.name);
        }
        if (name == null && itemLocation.name == null) {
            return 0;
        }
        return name == null ? -1 : 1;
    }

    /**
     * Shallow copy keeping EVERY field including {@code id} and
     * {@code parentLocationId}: the notifier broadcasts carry the cloned
     * instance and subscribers must be able to identify the exact row
     * (id) and its position in the tree (parentLocationId). Clearing ids
     * is the job of row-reinsertion paths (none exist for locations -
     * locations are never duplicated), not of clone().
     */
    @Override
    public ItemLocation clone() {
        try {
            return (ItemLocation) super.clone();
        } catch (CloneNotSupportedException exception) {
            return null;
        }
    }
}
