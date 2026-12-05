package m.co.rh.id.a_personal_stuff.base.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import androidx.room.TypeConverters;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

import m.co.rh.id.a_personal_stuff.base.room.converter.Converter;

// barcode index is non-unique: findItemsByBarcode returns a list,
// multiple items can share the same barcode
@Entity(tableName = "item", indices = {@Index(value = {"barcode"})})
public class Item implements Serializable, Cloneable {
    @PrimaryKey(autoGenerate = true)
    public Long id;

    @ColumnInfo(name = "name")
    public String name;

    @ColumnInfo(name = "amount")
    public int amount;

    @ColumnInfo(name = "min_amount")
    public Integer minAmount;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "price")
    public BigDecimal price;

    @ColumnInfo(name = "description")
    public String description;

    @ColumnInfo(name = "barcode")
    public String barcode;

    /**
     * ItemLocation.id, nullable: null = item has no location; references
     * item_location.id, no FK constraint (same convention as
     * {@link ItemTag} for item_id).
     */
    @ColumnInfo(name = "location_id")
    public Long locationId;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "expired_date_time")
    public Date expiredDateTime;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "created_date_time")
    public Date createdDateTime;

    @TypeConverters({Converter.class})
    @ColumnInfo(name = "updated_date_time")
    public Date updatedDateTime;

    @ColumnInfo(name = "archived")
    public boolean archived;


    public Item() {
        Date date = new Date();
        createdDateTime = date;
        updatedDateTime = date;
    }

    @Override
    public Item clone() {
        try {
            return (Item) super.clone();
        } catch (CloneNotSupportedException exception) {
            return null;
        }
    }
}
