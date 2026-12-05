package m.co.rh.id.a_personal_stuff.base.room;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseMigrationTest {

    private static final String TEST_DB = "app-db-migration-test";

    @Rule
    public MigrationTestHelper mMigrationTestHelper =
            new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),
                    AppDatabase.class);

    @Test
    public void migrate1To2AddsMinAmount() throws IOException {
        SupportSQLiteDatabase db = mMigrationTestHelper.createDatabase(TEST_DB, 1);
        ContentValues values = new ContentValues();
        values.put("id", 1L);
        values.put("name", "legacy item");
        values.put("amount", 5);
        values.put("created_date_time", System.currentTimeMillis());
        values.put("updated_date_time", System.currentTimeMillis());
        db.insert("item", SQLiteDatabase.CONFLICT_FAIL, values);
        db.close();

        // validates the migrated schema against the exported 2.json as well
        SupportSQLiteDatabase migrated = mMigrationTestHelper.runMigrationsAndValidate(
                TEST_DB, 2, true, DbMigration.MIGRATION_1_2);
        mMigrationTestHelper.closeWhenFinished(migrated);

        // existing rows must get a null min_amount (null means the low-stock
        // alert is disabled for that item)
        try (Cursor cursor = migrated.query("SELECT min_amount FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertTrue(cursor.isNull(0));
        }
        // and the new column must be writable/readable
        migrated.execSQL("UPDATE item SET min_amount = 3 WHERE id = 1");
        try (Cursor cursor = migrated.query("SELECT min_amount FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(3, cursor.getInt(0));
        }
    }

    @Test
    public void migrate2To3AddsArchived() throws IOException {
        SupportSQLiteDatabase db = mMigrationTestHelper.createDatabase(TEST_DB, 2);
        ContentValues values = new ContentValues();
        values.put("id", 1L);
        values.put("name", "v2 item");
        values.put("amount", 2);
        values.put("created_date_time", System.currentTimeMillis());
        values.put("updated_date_time", System.currentTimeMillis());
        db.insert("item", SQLiteDatabase.CONFLICT_FAIL, values);
        db.close();

        // validates the migrated schema against the exported 3.json as well
        SupportSQLiteDatabase migrated = mMigrationTestHelper.runMigrationsAndValidate(
                TEST_DB, 3, true, DbMigration.MIGRATION_2_3);
        mMigrationTestHelper.closeWhenFinished(migrated);

        // existing rows must land on the default: not archived (0)
        try (Cursor cursor = migrated.query("SELECT archived FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        // and the new column must be writable/readable (1 = archived)
        migrated.execSQL("UPDATE item SET archived = 1 WHERE id = 1");
        try (Cursor cursor = migrated.query("SELECT archived FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1, cursor.getInt(0));
        }
    }

    @Test
    public void migrate3To4AddsBarcodeIndex() throws IOException {
        SupportSQLiteDatabase db = mMigrationTestHelper.createDatabase(TEST_DB, 3);
        ContentValues values = new ContentValues();
        values.put("id", 1L);
        values.put("name", "v3 item");
        values.put("amount", 1);
        values.put("archived", 0);
        values.put("barcode", "3017620422003");
        values.put("created_date_time", System.currentTimeMillis());
        values.put("updated_date_time", System.currentTimeMillis());
        db.insert("item", SQLiteDatabase.CONFLICT_FAIL, values);
        db.close();

        // validates the migrated schema against the exported 4.json as well
        SupportSQLiteDatabase migrated = mMigrationTestHelper.runMigrationsAndValidate(
                TEST_DB, 4, true, DbMigration.MIGRATION_3_4);
        mMigrationTestHelper.closeWhenFinished(migrated);

        // the index must exist under Room's default index name
        try (Cursor cursor = migrated.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'item'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("index_item_barcode", cursor.getString(0));
        }
        // and the indexed column must still hold the migrated row's data
        try (Cursor cursor = migrated.query("SELECT barcode FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("3017620422003", cursor.getString(0));
        }
    }

    @Test
    public void migrate4To5CreatesItemLocationAndAddsLocationId() throws IOException {
        SupportSQLiteDatabase db = mMigrationTestHelper.createDatabase(TEST_DB, 4);
        ContentValues values = new ContentValues();
        values.put("id", 1L);
        values.put("name", "v4 item");
        values.put("amount", 1);
        values.put("archived", 0);
        values.put("created_date_time", System.currentTimeMillis());
        values.put("updated_date_time", System.currentTimeMillis());
        db.insert("item", SQLiteDatabase.CONFLICT_FAIL, values);
        db.close();

        // validates the migrated schema against the exported 5.json as well
        SupportSQLiteDatabase migrated = mMigrationTestHelper.runMigrationsAndValidate(
                TEST_DB, 5, true, DbMigration.MIGRATION_4_5);
        mMigrationTestHelper.closeWhenFinished(migrated);

        // legacy rows must land on the default: no location (null)
        try (Cursor cursor = migrated.query("SELECT location_id FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertTrue(cursor.isNull(0));
        }
        // the new table must be usable right away: insert + read a location
        ContentValues locationValues = new ContentValues();
        locationValues.put("id", 1L);
        locationValues.put("name", "Garage");
        locationValues.put("parent_location_id", (Integer) null);
        locationValues.put("created_date_time", System.currentTimeMillis());
        migrated.insert("item_location", SQLiteDatabase.CONFLICT_FAIL, locationValues);
        try (Cursor cursor = migrated.query("SELECT name FROM item_location WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Garage", cursor.getString(0));
        }
        // and item.location_id must reference it (writable/readable)
        migrated.execSQL("UPDATE item SET location_id = 1 WHERE id = 1");
        try (Cursor cursor = migrated.query("SELECT location_id FROM item WHERE id = 1")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1, cursor.getLong(0));
        }
    }
}
