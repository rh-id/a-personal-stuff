package m.co.rh.id.a_personal_stuff.base.room;

import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

public class DbMigration {
    public static Migration[] getAllMigrations() {
        return new Migration[]{MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5};
    }

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Adds min_amount column to item table (nullable, null means the
            // low-stock alert is disabled for that item)
            database.execSQL("ALTER TABLE item ADD COLUMN min_amount INTEGER");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Adds archived column to item table (0 = active, 1 = archived;
            // archived rows stay in the item table and are just hidden from
            // the active-item queries)
            database.execSQL("ALTER TABLE item ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Adds an index on item.barcode to speed up barcode lookups
            // (non-unique: multiple items can share a barcode). The index name
            // must match Room's default naming exactly, otherwise the exported
            // schema validation fails.
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_item_barcode` ON `item` (`barcode`)");
        }
    };

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Adds the item_location table (the location tree) and the
            // nullable item.location_id column (null = item has no
            // location). The DDL matches Room's expected schema byte for
            // byte (see the exported 5.json): boxed Long fields generate
            // nullable INTEGER columns WITHOUT "NOT NULL" - including the
            // autoGenerate primary key - and the Date column goes through
            // the Converter, so it is a plain nullable INTEGER too.
            database.execSQL("CREATE TABLE IF NOT EXISTS `item_location` " +
                    "(`id` INTEGER PRIMARY KEY AUTOINCREMENT, `name` TEXT, " +
                    "`parent_location_id` INTEGER, `created_date_time` INTEGER)");
            database.execSQL("ALTER TABLE item ADD COLUMN location_id INTEGER");
        }
    };
}
