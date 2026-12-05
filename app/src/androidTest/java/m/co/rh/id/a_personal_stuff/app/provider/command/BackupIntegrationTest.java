package m.co.rh.id.a_personal_stuff.app.provider.command;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.room.Room;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import co.rh.id.lib.concurrent_utils.concurrent.executor.WeightedThreadPool;
import m.co.rh.id.a_personal_stuff.app.provider.service.ExportService;
import m.co.rh.id.a_personal_stuff.app.testutil.TestSeeds;
import m.co.rh.id.a_personal_stuff.base.contributor.ModuleContributorRegistry;
import m.co.rh.id.a_personal_stuff.base.contributor.ModuleExport;
import m.co.rh.id.a_personal_stuff.base.constants.Constants;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.app.entity.BackupData;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.FileHelper;
import m.co.rh.id.a_personal_stuff.base.provider.component.ItemFileHelper;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.component.ItemChecklistBackupContributor;
import m.co.rh.id.a_personal_stuff.item_maintenance.dao.ItemMaintenanceDao;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenance;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenanceImage;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.component.ItemMaintenanceBackupContributor;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.component.ItemMaintenanceFileHelper;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.notifier.ItemMaintenanceChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_maintenance.room.ItemMaintenanceDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.component.ItemReminderBackupContributor;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.notifier.ItemReminderChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_reminder.room.ItemReminderDatabase;
import m.co.rh.id.a_personal_stuff.item_usage.dao.ItemUsageDao;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsage;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsageImage;
import m.co.rh.id.a_personal_stuff.item_usage.provider.component.ItemUsageBackupContributor;
import m.co.rh.id.a_personal_stuff.item_usage.provider.component.ItemUsageFileHelper;
import m.co.rh.id.a_personal_stuff.item_usage.provider.notifier.ItemUsageChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_usage.room.ItemUsageDatabase;
import m.co.rh.id.a_personal_stuff.item_purchase.dao.ItemPurchaseDao;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchase;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchaseImage;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.component.ItemPurchaseBackupContributor;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.component.ItemPurchaseFileHelper;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.notifier.ItemPurchaseChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_purchase.room.ItemPurchaseDatabase;
import m.co.rh.id.a_personal_stuff.item_checklist.dao.ItemChecklistDao;
import m.co.rh.id.a_personal_stuff.item_checklist.model.ItemChecklistState;
import m.co.rh.id.a_personal_stuff.item_checklist.room.ItemChecklistDatabase;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklist;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklistItem;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.notifier.ItemChecklistChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_lending.dao.ItemLendingDao;
import m.co.rh.id.a_personal_stuff.item_lending.entity.ItemLending;
import m.co.rh.id.a_personal_stuff.item_lending.entity.ItemLendingImage;
import m.co.rh.id.a_personal_stuff.item_lending.provider.component.ItemLendingBackupContributor;
import m.co.rh.id.a_personal_stuff.item_lending.provider.component.ItemLendingFileHelper;
import m.co.rh.id.a_personal_stuff.item_lending.provider.notifier.ItemLendingChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_lending.room.ItemLendingDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.WorkManagerTestInitHelper;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class BackupIntegrationTest {
    private Context mContext;
    private AppDatabase mAppDb;
    private ItemMaintenanceDatabase mMaintenanceDb;
    private ItemUsageDatabase mUsageDb;
    private ItemReminderDatabase mReminderDb;
    private ItemPurchaseDatabase mPurchaseDb;
    private ItemChecklistDatabase mChecklistDb;
    private ItemLendingDatabase mLendingDb;
    private Provider mProvider;
    private File mTempZipDir;
    private ExecutorService mExecutorService;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();

        mAppDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();

        mMaintenanceDb = Room.inMemoryDatabaseBuilder(mContext, ItemMaintenanceDatabase.class)
                .allowMainThreadQueries().build();

        mUsageDb = Room.inMemoryDatabaseBuilder(mContext, ItemUsageDatabase.class)
                .allowMainThreadQueries().build();

        mReminderDb = Room.inMemoryDatabaseBuilder(mContext, ItemReminderDatabase.class)
                .allowMainThreadQueries().build();

        mPurchaseDb = Room.inMemoryDatabaseBuilder(mContext, ItemPurchaseDatabase.class)
                .allowMainThreadQueries().build();

        mChecklistDb = Room.inMemoryDatabaseBuilder(mContext, ItemChecklistDatabase.class)
                .allowMainThreadQueries().build();

        mLendingDb = Room.inMemoryDatabaseBuilder(mContext, ItemLendingDatabase.class)
                .allowMainThreadQueries().build();

        mTempZipDir = new File(mContext.getCacheDir(), "test_zips_" + System.currentTimeMillis());
        mTempZipDir.mkdirs();

        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(mContext);
        } catch (IllegalStateException ignored) {
        }

        mProvider = Provider.createProvider(mContext, new TestBackupProviderModule());
        // capture the provider's executor (a fresh WeightedThreadPool per test)
        // so tearDown can shut it down
        mExecutorService = mProvider.get(ExecutorService.class);
    }

    @After
    public void tearDown() {
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE));
        deleteRecursive(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE_THUMBNAIL));
        deleteRecursive(mTempZipDir);
        // also wipe the FileHelper cache temp root (<cacheDir>/tmp) where exported
        // and imported zips live, covering leaked zips and empty temp dirs
        deleteRecursive(new File(mContext.getCacheDir(), "tmp"));

        // best-effort shared-state reset: cancel WorkManager jobs (process-shared
        // instance) and stop this test's own executor pool, each guarded so
        // teardown can never fail a test
        try {
            WorkManager.getInstance(mContext).cancelAllWork();
        } catch (Exception ignored) {
        }
        if (mExecutorService != null) {
            try {
                mExecutorService.shutdownNow();
            } catch (Exception ignored) {
            }
        }

        if (mAppDb != null) {
            mAppDb.close();
        }
        if (mMaintenanceDb != null) {
            mMaintenanceDb.close();
        }
        if (mUsageDb != null) {
            mUsageDb.close();
        }
        if (mReminderDb != null) {
            mReminderDb.close();
        }
        if (mPurchaseDb != null) {
            mPurchaseDb.close();
        }
        if (mChecklistDb != null) {
            mChecklistDb.close();
        }
        if (mLendingDb != null) {
            mLendingDb.close();
        }
    }

    @Test
    public void exportedBackupHasExactTopLevelKeySet() throws Exception {
        // key parity: exported backups must carry exactly the golden top-level
        // key set (2 metadata + 15 data sections). A module adding a section
        // without updating this list — or dropping its contributor — fails here.
        File zipFile = new ExportCmd(mProvider).execute().blockingGet();

        JSONObject json = extractJsonFromZip(zipFile);
        List<String> actualKeys = new ArrayList<>();
        JSONArray names = json.names();
        for (int i = 0; i < names.length(); i++) {
            actualKeys.add(names.getString(i));
        }
        List<String> expectedKeys = Arrays.asList(
                "version",
                "exportedAt",
                "items",
                "itemImages",
                "itemTags",
                "itemLocations",
                "itemUsages",
                "itemUsageImages",
                "itemPurchases",
                "itemPurchaseImages",
                "itemMaintenances",
                "itemMaintenanceImages",
                "itemReminders",
                "itemChecklists",
                "itemChecklistItems",
                "itemLendings",
                "itemLendingImages");
        Collections.sort(actualKeys);
        Collections.sort(expectedKeys);
        assertEquals(expectedKeys, actualKeys);

        zipFile.delete();
    }

    @Test
    public void exportEmptyDatabase() throws Exception {
        File zipFile = new ExportCmd(mProvider).execute().blockingGet();

        assertNotNull(zipFile);
        assertTrue(zipFile.exists());

        JSONObject json = extractJsonFromZip(zipFile);
        assertEquals(3, json.getInt("version"));
        assertTrue(json.getLong("exportedAt") > 0);
        assertSectionSize(json, "items", 0);
        assertSectionSize(json, "itemImages", 0);
        assertSectionSize(json, "itemTags", 0);
        assertSectionSize(json, "itemLocations", 0);
        assertSectionSize(json, "itemMaintenances", 0);
        assertSectionSize(json, "itemMaintenanceImages", 0);
        assertSectionSize(json, "itemUsages", 0);
        assertSectionSize(json, "itemUsageImages", 0);
        assertSectionSize(json, "itemPurchases", 0);
        assertSectionSize(json, "itemPurchaseImages", 0);
        assertSectionSize(json, "itemReminders", 0);
        assertSectionSize(json, "itemChecklists", 0);
        assertSectionSize(json, "itemChecklistItems", 0);
        assertSectionSize(json, "itemLendings", 0);
        assertSectionSize(json, "itemLendingImages", 0);

        Set<String> entries = getZipEntryNames(zipFile);
        assertEquals(1, entries.size());
        assertTrue(entries.contains("backup.json"));

        zipFile.delete();
    }

    @Test
    public void exportWithItemsOnly() throws Exception {
        Date now = new Date();

        Item item1 = TestSeeds.item("Item A", now);
        item1.amount = 5;
        item1.minAmount = 2;
        item1.price = new BigDecimal("19.99");
        item1.description = "Test item A";
        item1.barcode = "111222333";
        item1.expiredDateTime = new Date(now.getTime() + 2592000000L);
        TreeSet<ItemTag> tags1 = new TreeSet<>();
        tags1.add(TestSeeds.itemTag("electronics", now));
        ItemImage img1 = TestSeeds.itemImage("img1.jpg", now);
        TestSeeds.insertItemWithRelations(mAppDb, item1, tags1,
                new ArrayList<>(Arrays.asList(img1)));

        Item item2 = TestSeeds.item("Item B", now);
        item2.amount = 10;
        ItemImage img2 = TestSeeds.itemImage("img2.jpg", now);
        TestSeeds.insertItemWithRelations(mAppDb, item2, null,
                new ArrayList<>(Arrays.asList(img2)));

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        JSONObject json = extractJsonFromZip(zipFile);

        JSONArray items = json.getJSONArray("items");
        assertEquals(2, items.length());
        assertEquals(2, json.getJSONArray("itemImages").length());
        assertEquals(1, json.getJSONArray("itemTags").length());

        JSONObject itemA = items.getJSONObject(0);
        assertEquals("Item A", itemA.getString("name"));
        assertEquals(5, itemA.getInt("amount"));
        assertEquals(2, itemA.getInt("minAmount"));
        assertEquals("19.99", itemA.getString("price"));
        assertEquals("Test item A", itemA.getString("description"));
        assertEquals("111222333", itemA.getString("barcode"));
        assertFalse(itemA.isNull("expiredDateTime"));
        assertFalse(itemA.isNull("updatedDateTime"));

        JSONObject itemB = items.getJSONObject(1);
        assertEquals("Item B", itemB.getString("name"));
        assertEquals(10, itemB.getInt("amount"));
        assertTrue(itemB.isNull("minAmount"));
        assertTrue(itemB.isNull("price"));
        assertTrue(itemB.isNull("description"));
        assertTrue(itemB.isNull("barcode"));
        assertTrue(itemB.isNull("expiredDateTime"));

        assertEquals("electronics", json.getJSONArray("itemTags").getJSONObject(0).getString("tag"));

        zipFile.delete();
    }

    @Test
    public void exportWithFullData() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Full Item", now);
        item.amount = 3;
        item.price = new BigDecimal("29.99");
        item.description = "Complete test item";
        TreeSet<ItemTag> itemTags = new TreeSet<>();
        itemTags.add(TestSeeds.itemTag("fulltest", now));
        ItemImage itemImg = TestSeeds.itemImage("item.jpg", now);
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, itemTags,
                new ArrayList<>(Arrays.asList(itemImg)));

        ItemMaintenance maintenance = TestSeeds.itemMaintenance(itemId, "Oil change",
                new BigDecimal("50.00"), now);
        long maintId = mMaintenanceDb.itemMaintenanceDao().insert(maintenance);

        ItemMaintenanceImage maintImg = new ItemMaintenanceImage();
        maintImg.itemMaintenanceId = maintId;
        maintImg.fileName = "maint.jpg";
        maintImg.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintImg);

        ItemUsage usage = TestSeeds.itemUsage(itemId, "Used for project", now);
        long usageId = mUsageDb.itemUsageDao().insert(usage);

        ItemUsageImage usageImg = new ItemUsageImage();
        usageImg.itemUsageId = usageId;
        usageImg.fileName = "usage.jpg";
        usageImg.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usageImg);

        ItemPurchase purchase = TestSeeds.itemPurchase(itemId, new BigDecimal("12.50"), now, now);
        purchase.description = "Bought 3 units";
        purchase.amount = 3;
        long purchaseId = mPurchaseDb.itemPurchaseDao().insert(purchase);

        ItemPurchaseImage purchaseImg = new ItemPurchaseImage();
        purchaseImg.itemPurchaseId = purchaseId;
        purchaseImg.fileName = "purchase.jpg";
        purchaseImg.createdDateTime = now;
        mPurchaseDb.itemPurchaseDao().insert(purchaseImg);

        ItemReminder reminder = TestSeeds.itemReminder(itemId, "task-123", "Check item status",
                new Date(now.getTime() + 86400000), now);
        mReminderDb.itemReminderDao().insertItemReminder(reminder);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        JSONObject json = extractJsonFromZip(zipFile);

        assertSectionSize(json, "items", 1);
        assertSectionSize(json, "itemImages", 1);
        assertSectionSize(json, "itemTags", 1);
        assertSectionSize(json, "itemMaintenances", 1);
        assertSectionSize(json, "itemMaintenanceImages", 1);
        assertSectionSize(json, "itemUsages", 1);
        assertSectionSize(json, "itemUsageImages", 1);
        assertSectionSize(json, "itemPurchases", 1);
        assertSectionSize(json, "itemReminders", 1);
        assertSectionSize(json, "itemChecklists", 0);
        assertSectionSize(json, "itemChecklistItems", 0);

        assertEquals("Full Item", json.getJSONArray("items").getJSONObject(0).getString("name"));
        assertEquals(3, json.getJSONArray("items").getJSONObject(0).getInt("amount"));
        assertEquals("29.99", json.getJSONArray("items").getJSONObject(0).getString("price"));
        assertEquals("Complete test item", json.getJSONArray("items").getJSONObject(0).getString("description"));

        assertEquals("item.jpg", json.getJSONArray("itemImages").getJSONObject(0).getString("fileName"));
        assertEquals(itemId, json.getJSONArray("itemImages").getJSONObject(0).getLong("itemId"));

        assertEquals("fulltest", json.getJSONArray("itemTags").getJSONObject(0).getString("tag"));
        assertEquals(itemId, json.getJSONArray("itemTags").getJSONObject(0).getLong("itemId"));

        JSONObject maintenanceJson = json.getJSONArray("itemMaintenances").getJSONObject(0);
        assertEquals("Oil change", maintenanceJson.getString("description"));
        assertEquals("50.00", maintenanceJson.getString("cost"));
        assertEquals(itemId, maintenanceJson.getLong("itemId"));

        JSONObject maintImgJson = json.getJSONArray("itemMaintenanceImages").getJSONObject(0);
        assertEquals("maint.jpg", maintImgJson.getString("fileName"));
        assertEquals(maintId, maintImgJson.getLong("itemMaintenanceId"));

        JSONObject usageJson = json.getJSONArray("itemUsages").getJSONObject(0);
        assertEquals("Used for project", usageJson.getString("description"));
        assertEquals(1, usageJson.getInt("amount"));
        assertEquals(itemId, usageJson.getLong("itemId"));
        assertFalse(usageJson.isNull("usageDateTime"));
        assertEquals(now.getTime(), usageJson.getLong("usageDateTime"));
        assertFalse(usageJson.isNull("createdDateTime"));
        assertEquals(now.getTime(), usageJson.getLong("createdDateTime"));

        JSONObject usageImgJson = json.getJSONArray("itemUsageImages").getJSONObject(0);
        assertEquals("usage.jpg", usageImgJson.getString("fileName"));
        assertEquals(usageId, usageImgJson.getLong("itemUsageId"));

        JSONObject purchaseJson = json.getJSONArray("itemPurchases").getJSONObject(0);
        assertEquals("Bought 3 units", purchaseJson.getString("description"));
        assertEquals(3, purchaseJson.getInt("amount"));
        assertEquals("12.50", purchaseJson.getString("cost"));
        assertSectionSize(json, "itemPurchaseImages", 1);
        assertEquals("purchase.jpg", json.getJSONArray("itemPurchaseImages").getJSONObject(0).getString("fileName"));

        JSONObject reminderJson = json.getJSONArray("itemReminders").getJSONObject(0);
        assertEquals("Check item status", reminderJson.getString("message"));
        assertEquals("task-123", reminderJson.getString("taskId"));
        assertEquals(itemId, reminderJson.getLong("itemId"));

        zipFile.delete();
    }

    @Test
    public void exportIncludesReferencedImageFiles() throws Exception {
        Date now = new Date();

        File imageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE);
        imageDir.mkdirs();

        File referencedImageFile = new File(imageDir, "referenced.jpg");
        referencedImageFile.createNewFile();
        FileOutputStream fos = new FileOutputStream(referencedImageFile);
        fos.write("test".getBytes());
        fos.close();

        File thumbnailDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL);
        thumbnailDir.mkdirs();
        File referencedThumbnail = new File(thumbnailDir, "referenced.jpg");
        referencedThumbnail.createNewFile();
        FileOutputStream thumbFos = new FileOutputStream(referencedThumbnail);
        thumbFos.write("thumb".getBytes());
        thumbFos.close();

        File orphanImageFile = new File(imageDir, "orphan.jpg");
        orphanImageFile.createNewFile();
        FileOutputStream orphanFos = new FileOutputStream(orphanImageFile);
        orphanFos.write("orphan".getBytes());
        orphanFos.close();

        Item item = TestSeeds.item("Item With Image", now);
        ItemImage img = TestSeeds.itemImage("referenced.jpg", now);
        TestSeeds.insertItemWithRelations(mAppDb, item, null,
                new ArrayList<>(Arrays.asList(img)));

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        Set<String> entries = getZipEntryNames(zipFile);

        boolean hasReferencedImage = false;
        boolean hasOrphanImage = false;
        for (String entry : entries) {
            // exclude the thumbnail subpath since FILE_DIR_ITEM_IMAGE_THUMBNAIL extends FILE_DIR_ITEM_IMAGE
            if (entry.startsWith(Constants.FILE_DIR_ITEM_IMAGE + "/") && entry.endsWith("referenced.jpg") && !entry.contains("thumbnail")) {
                hasReferencedImage = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_IMAGE) && entry.endsWith("orphan.jpg")) {
                hasOrphanImage = true;
            }
        }
        assertTrue(hasReferencedImage);
        assertTrue(!hasOrphanImage);

        assertEquals(3, entries.size());
        assertTrue(entries.contains("backup.json"));
        boolean hasThumbnail = false;
        for (String entry : entries) {
            if (entry.startsWith(Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL) && entry.endsWith("referenced.jpg")) {
                hasThumbnail = true;
            }
        }
        assertTrue(hasThumbnail);

        zipFile.delete();
    }

    @Test
    public void exportIncludesMaintenanceAndUsageImages() throws Exception {
        Date now = new Date();

        File maintImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE);
        maintImageDir.mkdirs();
        File referencedMaintImage = new File(maintImageDir, "ref_maint.jpg");
        writeBytes(referencedMaintImage, "maint-data".getBytes());

        File maintThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL);
        maintThumbDir.mkdirs();
        File referencedMaintThumb = new File(maintThumbDir, "ref_maint.jpg");
        writeBytes(referencedMaintThumb, "maint-thumb".getBytes());

        File orphanMaintImage = new File(maintImageDir, "orphan_maint.jpg");
        writeBytes(orphanMaintImage, "orphan-maint".getBytes());

        File usageImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE);
        usageImageDir.mkdirs();
        File referencedUsageImage = new File(usageImageDir, "ref_usage.jpg");
        writeBytes(referencedUsageImage, "usage-data".getBytes());

        File usageThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL);
        usageThumbDir.mkdirs();
        File referencedUsageThumb = new File(usageThumbDir, "ref_usage.jpg");
        writeBytes(referencedUsageThumb, "usage-thumb".getBytes());

        File orphanUsageImage = new File(usageImageDir, "orphan_usage.jpg");
        writeBytes(orphanUsageImage, "orphan-usage".getBytes());

        Item item = TestSeeds.item("Filter Test Item", now);
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        ItemMaintenance maint = TestSeeds.itemMaintenance(itemId, "Filter test maint",
                null, now);
        long maintId = mMaintenanceDb.itemMaintenanceDao().insert(maint);

        ItemMaintenanceImage maintImg = new ItemMaintenanceImage();
        maintImg.itemMaintenanceId = maintId;
        maintImg.fileName = "ref_maint.jpg";
        maintImg.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintImg);

        ItemUsage usage = TestSeeds.itemUsage(itemId, "Filter test usage", now);
        long usageId = mUsageDb.itemUsageDao().insert(usage);

        ItemUsageImage usageImg = new ItemUsageImage();
        usageImg.itemUsageId = usageId;
        usageImg.fileName = "ref_usage.jpg";
        usageImg.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usageImg);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        Set<String> entries = getZipEntryNames(zipFile);

        boolean hasRefMaintImage = false;
        boolean hasOrphanMaintImage = false;
        boolean hasRefMaintThumb = false;
        boolean hasRefUsageImage = false;
        boolean hasOrphanUsageImage = false;
        boolean hasRefUsageThumb = false;
        for (String entry : entries) {
            if (entry.startsWith(Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE + "/") && entry.endsWith("ref_maint.jpg") && !entry.contains("thumbnail")) {
                hasRefMaintImage = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE + "/") && entry.endsWith("orphan_maint.jpg") && !entry.contains("thumbnail")) {
                hasOrphanMaintImage = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL + "/") && entry.endsWith("ref_maint.jpg")) {
                hasRefMaintThumb = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_USAGE_IMAGE + "/") && entry.endsWith("ref_usage.jpg") && !entry.contains("thumbnail")) {
                hasRefUsageImage = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_USAGE_IMAGE + "/") && entry.endsWith("orphan_usage.jpg") && !entry.contains("thumbnail")) {
                hasOrphanUsageImage = true;
            }
            if (entry.startsWith(Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL + "/") && entry.endsWith("ref_usage.jpg")) {
                hasRefUsageThumb = true;
            }
        }
        assertTrue(hasRefMaintImage);
        assertTrue(!hasOrphanMaintImage);
        assertTrue(hasRefMaintThumb);
        assertTrue(hasRefUsageImage);
        assertTrue(!hasOrphanUsageImage);
        assertTrue(hasRefUsageThumb);

        zipFile.delete();
    }

    @Test
    public void importEmptyBackup() throws Exception {
        BackupData data = new BackupData();
        File zipFile = createBackupZip(data);

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(0, count);
        assertTrue(mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null).isEmpty());
        assertTrue(mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances().isEmpty());
        assertTrue(mUsageDb.itemUsageDao().findAllItemUsages().isEmpty());
        assertTrue(mReminderDb.itemReminderDao().findAllItemReminders().isEmpty());

        zipFile.delete();
    }

    @Test
    public void importItemsWithImagesAndTags() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Import Item";
        item.amount = 7;
        item.price = new BigDecimal("42.50");
        item.description = "Imported description";
        item.barcode = "IMP123456";
        item.expiredDateTime = new Date(now.getTime() + 86400000);
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        ItemImage img1 = new ItemImage();
        img1.id = 1L;
        img1.itemId = 1L;
        img1.fileName = "import1.jpg";
        img1.createdDateTime = now;
        data.itemImages.add(img1);

        ItemImage img2 = new ItemImage();
        img2.id = 2L;
        img2.itemId = 1L;
        img2.fileName = "import2.jpg";
        img2.createdDateTime = now;
        data.itemImages.add(img2);

        ItemTag tag = new ItemTag();
        tag.id = 1L;
        tag.itemId = 1L;
        tag.tag = "imported";
        tag.createdDateTime = now;
        data.itemTags.add(tag);

        File zipFile = createBackupZip(data);

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count);

        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, items.size());

        ItemState importedItem = items.get(0);
        assertEquals("Import Item", importedItem.getItem().name);
        assertEquals(7, importedItem.getItem().amount);
        assertEquals(new BigDecimal("42.50"), importedItem.getItem().price);
        assertEquals("Imported description", importedItem.getItem().description);
        assertEquals("IMP123456", importedItem.getItem().barcode);
        assertNotNull(importedItem.getItem().expiredDateTime);

        assertEquals(2, importedItem.getItemImages().size());
        assertTrue(importedItem.getItemImages().get(0).fileName.endsWith(".jpg"));
        assertNotEquals("import1.jpg", importedItem.getItemImages().get(0).fileName);
        assertTrue(importedItem.getItemImages().get(1).fileName.endsWith(".jpg"));
        assertNotEquals("import2.jpg", importedItem.getItemImages().get(1).fileName);

        assertEquals(1, importedItem.getItemTags().size());
        assertEquals("imported", importedItem.getItemTags().first().tag);

        zipFile.delete();
    }

    @Test
    public void importFullData() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Full Import Item";
        item.amount = 5;
        item.price = new BigDecimal("99.99");
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        ItemImage itemImg = new ItemImage();
        itemImg.id = 1L;
        itemImg.itemId = 1L;
        itemImg.fileName = "item.jpg";
        itemImg.createdDateTime = now;
        data.itemImages.add(itemImg);

        ItemTag itemTag = new ItemTag();
        itemTag.id = 1L;
        itemTag.itemId = 1L;
        itemTag.tag = "fullimport";
        itemTag.createdDateTime = now;
        data.itemTags.add(itemTag);

        List<ItemMaintenance> maintEntries = new ArrayList<>();
        ItemMaintenance maintEntry = new ItemMaintenance();
        maintEntry.id = 1L;
        maintEntry.itemId = 1L;
        maintEntry.description = "Repair";
        maintEntry.cost = new BigDecimal("120.00");
        maintEntry.maintenanceDateTime = now;
        maintEntry.createdDateTime = now;
        maintEntries.add(maintEntry);

        List<ItemMaintenanceImage> maintImgEntries = new ArrayList<>();
        ItemMaintenanceImage maintImgEntry = new ItemMaintenanceImage();
        maintImgEntry.id = 1L;
        maintImgEntry.itemMaintenanceId = 1L;
        maintImgEntry.fileName = "maint.jpg";
        maintImgEntry.createdDateTime = now;
        maintImgEntries.add(maintImgEntry);

        List<ItemUsage> usageEntries = new ArrayList<>();
        ItemUsage usageEntry = new ItemUsage();
        usageEntry.id = 1L;
        usageEntry.itemId = 1L;
        usageEntry.description = "Daily use";
        usageEntry.amount = 1;
        usageEntry.createdDateTime = now;
        usageEntries.add(usageEntry);

        List<ItemUsageImage> usageImgEntries = new ArrayList<>();
        ItemUsageImage usageImgEntry = new ItemUsageImage();
        usageImgEntry.id = 1L;
        usageImgEntry.itemUsageId = 1L;
        usageImgEntry.fileName = "usage.jpg";
        usageImgEntry.createdDateTime = now;
        usageImgEntries.add(usageImgEntry);

        List<ItemPurchase> purchaseEntries = new ArrayList<>();
        ItemPurchase purchaseEntry = new ItemPurchase();
        purchaseEntry.id = 1L;
        purchaseEntry.itemId = 1L;
        purchaseEntry.description = "Test purchase";
        purchaseEntry.amount = 5;
        purchaseEntry.cost = new BigDecimal("25.00");
        purchaseEntry.purchaseDateTime = now;
        purchaseEntry.createdDateTime = now;
        purchaseEntries.add(purchaseEntry);

        List<ItemPurchaseImage> purchaseImgEntries = new ArrayList<>();
        ItemPurchaseImage purchaseImgEntry = new ItemPurchaseImage();
        purchaseImgEntry.id = 1L;
        purchaseImgEntry.itemPurchaseId = 1L;
        purchaseImgEntry.fileName = "purchase.jpg";
        purchaseImgEntry.createdDateTime = now;
        purchaseImgEntries.add(purchaseImgEntry);

        List<ItemReminder> reminderEntries = new ArrayList<>();
        ItemReminder reminderEntry = new ItemReminder();
        reminderEntry.id = 1L;
        reminderEntry.itemId = 1L;
        reminderEntry.taskId = "old-task";
        reminderEntry.reminderDateTime = new Date(now.getTime() + 86400000);
        reminderEntry.message = "Reminder message";
        reminderEntry.createdDateTime = now;
        reminderEntries.add(reminderEntry);

        HashMap<String, byte[]> extraFiles = new HashMap<>();
        extraFiles.put(Constants.FILE_DIR_ITEM_IMAGE + "/item.jpg", "item-data".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL + "/item.jpg", "item-thumb".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE + "/maint.jpg", "maint-data".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL + "/maint.jpg", "maint-thumb".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_USAGE_IMAGE + "/usage.jpg", "usage-data".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL + "/usage.jpg", "usage-thumb".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_PURCHASE_IMAGE + "/purchase.jpg", "purchase-data".getBytes());
        extraFiles.put(Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL + "/purchase.jpg", "purchase-thumb".getBytes());

        File zipFile = createBackupZip(data,
                sections(
                        ItemMaintenanceBackupContributor.maintenancesSection(maintEntries),
                        ItemMaintenanceBackupContributor.maintenanceImagesSection(maintImgEntries),
                        ItemUsageBackupContributor.usagesSection(usageEntries),
                        ItemUsageBackupContributor.usageImagesSection(usageImgEntries),
                        ItemPurchaseBackupContributor.purchasesSection(purchaseEntries),
                        ItemPurchaseBackupContributor.purchaseImagesSection(purchaseImgEntries),
                        ItemReminderBackupContributor.remindersSection(reminderEntries)),
                extraFiles);

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count);

        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, items.size());
        long newItemId = items.get(0).getItemId();
        assertTrue(newItemId > 0L);

        assertEquals(1, items.get(0).getItemImages().size());
        assertTrue(items.get(0).getItemImages().get(0).fileName.endsWith(".jpg"));
        assertNotEquals("item.jpg", items.get(0).getItemImages().get(0).fileName);
        assertEquals(Long.valueOf(newItemId), items.get(0).getItemImages().get(0).itemId);

        File restoredItemImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE), items.get(0).getItemImages().get(0).fileName);
        assertTrue(restoredItemImage.exists());

        File restoredItemThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL), items.get(0).getItemImages().get(0).fileName);
        assertTrue(restoredItemThumb.exists());

        assertEquals(1, items.get(0).getItemTags().size());
        assertEquals("fullimport", items.get(0).getItemTags().first().tag);
        assertEquals(Long.valueOf(newItemId), items.get(0).getItemTags().first().itemId);

        List<ItemMaintenance> maintenances = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances();
        assertEquals(1, maintenances.size());
        assertEquals(Long.valueOf(newItemId), maintenances.get(0).itemId);
        assertEquals("Repair", maintenances.get(0).description);
        assertEquals(new BigDecimal("120.00"), maintenances.get(0).cost);

        List<ItemMaintenanceImage> maintImages = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages();
        assertEquals(1, maintImages.size());
        assertTrue(maintImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("maint.jpg", maintImages.get(0).fileName);
        assertEquals(maintenances.get(0).id, maintImages.get(0).itemMaintenanceId);

        File restoredMaintImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE), maintImages.get(0).fileName);
        assertTrue(restoredMaintImage.exists());

        File restoredMaintThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL), maintImages.get(0).fileName);
        assertTrue(restoredMaintThumb.exists());

        List<ItemUsage> usages = mUsageDb.itemUsageDao().findAllItemUsages();
        assertEquals(1, usages.size());
        assertEquals(Long.valueOf(newItemId), usages.get(0).itemId);
        assertEquals("Daily use", usages.get(0).description);
        assertEquals(1, usages.get(0).amount);

        List<ItemUsageImage> usageImages = mUsageDb.itemUsageDao().findAllItemUsageImages();
        assertEquals(1, usageImages.size());
        assertTrue(usageImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("usage.jpg", usageImages.get(0).fileName);
        assertEquals(usages.get(0).id, usageImages.get(0).itemUsageId);

        File restoredUsageImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE), usageImages.get(0).fileName);
        assertTrue(restoredUsageImage.exists());

        File restoredUsageThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL), usageImages.get(0).fileName);
        assertTrue(restoredUsageThumb.exists());

        List<ItemPurchase> purchases = mPurchaseDb.itemPurchaseDao().findAllItemPurchases();
        assertEquals(1, purchases.size());
        assertEquals(Long.valueOf(newItemId), purchases.get(0).itemId);
        assertEquals("Test purchase", purchases.get(0).description);
        assertEquals(5, purchases.get(0).amount);
        assertEquals(new BigDecimal("25.00"), purchases.get(0).cost);

        List<ItemPurchaseImage> purchaseImages = mPurchaseDb.itemPurchaseDao().findAllItemPurchaseImages();
        assertEquals(1, purchaseImages.size());
        assertTrue(purchaseImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("purchase.jpg", purchaseImages.get(0).fileName);
        assertEquals(purchases.get(0).id, purchaseImages.get(0).itemPurchaseId);

        File restoredPurchaseImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseImage.exists());

        File restoredPurchaseThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseThumb.exists());

        List<ItemReminder> reminders = mReminderDb.itemReminderDao().findAllItemReminders();
        assertEquals(1, reminders.size());
        assertEquals(Long.valueOf(newItemId), reminders.get(0).itemId);
        assertEquals("Reminder message", reminders.get(0).message);
        assertTrue(!"old-task".equals(reminders.get(0).taskId));

        zipFile.delete();
    }

    @Test
    public void perContributorRoundTripRestoresRowsAndImages() throws Exception {
        // Per-contributor round-trip template: seed every module, export,
        // WIPE all module tables, restore, and assert each module's rows and
        // images came back. A future module that forgets to register its
        // backup contributor fails this test with its rows missing.
        Date now = new Date();

        Item item = TestSeeds.item("Round Trip Template Item", now);
        item.amount = 2;
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        File usageImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE);
        usageImageDir.mkdirs();
        File usageImageFile = new File(usageImageDir, "rt_usage.jpg");
        writeBytes(usageImageFile, "rt-usage-data".getBytes());
        File usageThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL);
        usageThumbDir.mkdirs();
        File usageThumbFile = new File(usageThumbDir, "rt_usage.jpg");
        writeBytes(usageThumbFile, "rt-usage-thumb".getBytes());

        ItemUsage usage = TestSeeds.itemUsage(itemId, "RT usage", now);
        long usageId = mUsageDb.itemUsageDao().insert(usage);
        ItemUsageImage usageImg = new ItemUsageImage();
        usageImg.itemUsageId = usageId;
        usageImg.fileName = "rt_usage.jpg";
        usageImg.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usageImg);

        File purchaseImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE);
        purchaseImageDir.mkdirs();
        File purchaseImageFile = new File(purchaseImageDir, "rt_purchase.jpg");
        writeBytes(purchaseImageFile, "rt-purchase-data".getBytes());
        File purchaseThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL);
        purchaseThumbDir.mkdirs();
        File purchaseThumbFile = new File(purchaseThumbDir, "rt_purchase.jpg");
        writeBytes(purchaseThumbFile, "rt-purchase-thumb".getBytes());

        ItemPurchase purchase = TestSeeds.itemPurchase(itemId, new BigDecimal("40.00"), now, now);
        purchase.description = "RT purchase";
        purchase.amount = 4;
        long purchaseId = mPurchaseDb.itemPurchaseDao().insert(purchase);
        ItemPurchaseImage purchaseImg = new ItemPurchaseImage();
        purchaseImg.itemPurchaseId = purchaseId;
        purchaseImg.fileName = "rt_purchase.jpg";
        purchaseImg.createdDateTime = now;
        mPurchaseDb.itemPurchaseDao().insert(purchaseImg);

        File maintImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE);
        maintImageDir.mkdirs();
        File maintImageFile = new File(maintImageDir, "rt_maint.jpg");
        writeBytes(maintImageFile, "rt-maint-data".getBytes());
        File maintThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL);
        maintThumbDir.mkdirs();
        File maintThumbFile = new File(maintThumbDir, "rt_maint.jpg");
        writeBytes(maintThumbFile, "rt-maint-thumb".getBytes());

        ItemMaintenance maintenance = TestSeeds.itemMaintenance(itemId, "RT maintenance",
                new BigDecimal("75.00"), now);
        long maintId = mMaintenanceDb.itemMaintenanceDao().insert(maintenance);
        ItemMaintenanceImage maintImg = new ItemMaintenanceImage();
        maintImg.itemMaintenanceId = maintId;
        maintImg.fileName = "rt_maint.jpg";
        maintImg.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintImg);

        ItemReminder reminder = TestSeeds.itemReminder(itemId, "rt-task", "RT reminder",
                new Date(now.getTime() + 172800000), now);
        mReminderDb.itemReminderDao().insertItemReminder(reminder);

        File lendingImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE);
        lendingImageDir.mkdirs();
        File lendingImageFile = new File(lendingImageDir, "rt_lending.jpg");
        writeBytes(lendingImageFile, "rt-lending-data".getBytes());
        File lendingThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE_THUMBNAIL);
        lendingThumbDir.mkdirs();
        File lendingThumbFile = new File(lendingThumbDir, "rt_lending.jpg");
        writeBytes(lendingThumbFile, "rt-lending-thumb".getBytes());

        ItemLending lending = TestSeeds.itemLending(itemId, "RT borrower", now);
        lending.taskId = "rt-lend-task";
        lending.dueDateTime = new Date(now.getTime() + 172800000);
        long lendingId = mLendingDb.itemLendingDao().insert(lending);
        ItemLendingImage lendingImg = new ItemLendingImage();
        lendingImg.itemLendingId = lendingId;
        lendingImg.fileName = "rt_lending.jpg";
        lendingImg.createdDateTime = now;
        mLendingDb.itemLendingDao().insert(lendingImg);

        ItemChecklist checklist = TestSeeds.itemChecklist("RT checklist", now);
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);
        long checklistId = checklistState.getChecklistId();
        ItemChecklistItem checklistItem = TestSeeds.itemChecklistItem(checklistId, itemId, now, now);
        mChecklistDb.itemChecklistDao().insertItemChecklistItems(Collections.singletonList(checklistItem));

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();

        // wipe every module table (in-memory): only the contributor pipeline
        // can bring the rows back
        mUsageDb.clearAllTables();
        mPurchaseDb.clearAllTables();
        mMaintenanceDb.clearAllTables();
        mReminderDb.clearAllTables();
        mChecklistDb.clearAllTables();
        mLendingDb.clearAllTables();
        assertTrue(mUsageDb.itemUsageDao().findAllItemUsages().isEmpty());
        assertTrue(mPurchaseDb.itemPurchaseDao().findAllItemPurchases().isEmpty());
        assertTrue(mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances().isEmpty());
        assertTrue(mReminderDb.itemReminderDao().findAllItemReminders().isEmpty());
        assertTrue(mChecklistDb.itemChecklistDao().findAllItemChecklists().isEmpty());
        assertTrue(mLendingDb.itemLendingDao().findAllItemLendings().isEmpty());

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        // the zip's items core is re-imported as NEW rows (only module tables
        // were wiped), so every module row must reference the REMAPPED item
        // id, not the seeded one
        List<ItemState> importedItems = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(2, importedItems.size());
        long restoredItemId = Long.MIN_VALUE;
        for (ItemState imported : importedItems) {
            if (imported.getItemId() != itemId) {
                restoredItemId = imported.getItemId();
            }
        }
        assertTrue("item id must be remapped on import", restoredItemId != itemId);

        List<ItemUsage> usages = mUsageDb.itemUsageDao().findAllItemUsages();
        assertEquals(1, usages.size());
        assertEquals("RT usage", usages.get(0).description);
        assertEquals(Long.valueOf(restoredItemId), usages.get(0).itemId);
        List<ItemUsageImage> usageImages = mUsageDb.itemUsageDao().findAllItemUsageImages();
        assertEquals(1, usageImages.size());
        assertEquals(usages.get(0).id, usageImages.get(0).itemUsageId);
        File restoredUsageImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE), usageImages.get(0).fileName);
        assertTrue(restoredUsageImage.exists());
        File restoredUsageThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL), usageImages.get(0).fileName);
        assertTrue(restoredUsageThumb.exists());

        List<ItemPurchase> purchases = mPurchaseDb.itemPurchaseDao().findAllItemPurchases();
        assertEquals(1, purchases.size());
        assertEquals("RT purchase", purchases.get(0).description);
        assertEquals(Long.valueOf(restoredItemId), purchases.get(0).itemId);
        List<ItemPurchaseImage> purchaseImages = mPurchaseDb.itemPurchaseDao().findAllItemPurchaseImages();
        assertEquals(1, purchaseImages.size());
        assertEquals(purchases.get(0).id, purchaseImages.get(0).itemPurchaseId);
        File restoredPurchaseImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseImage.exists());
        File restoredPurchaseThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseThumb.exists());

        List<ItemMaintenance> maintenances = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances();
        assertEquals(1, maintenances.size());
        assertEquals("RT maintenance", maintenances.get(0).description);
        assertEquals(Long.valueOf(restoredItemId), maintenances.get(0).itemId);
        List<ItemMaintenanceImage> maintImages = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages();
        assertEquals(1, maintImages.size());
        assertEquals(maintenances.get(0).id, maintImages.get(0).itemMaintenanceId);
        File restoredMaintImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE), maintImages.get(0).fileName);
        assertTrue(restoredMaintImage.exists());
        File restoredMaintThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL), maintImages.get(0).fileName);
        assertTrue(restoredMaintThumb.exists());

        List<ItemReminder> reminders = mReminderDb.itemReminderDao().findAllItemReminders();
        assertEquals(1, reminders.size());
        assertEquals("RT reminder", reminders.get(0).message);
        assertEquals(Long.valueOf(restoredItemId), reminders.get(0).itemId);
        assertNotEquals("rt-task", reminders.get(0).taskId);

        List<ItemLending> lendings = mLendingDb.itemLendingDao().findAllItemLendings();
        assertEquals(1, lendings.size());
        assertEquals("RT borrower", lendings.get(0).borrowerName);
        assertEquals(Long.valueOf(restoredItemId), lendings.get(0).itemId);
        // import must regenerate the unique-work id so the re-enqueued return
        // reminder cannot collide with a stale WorkManager job
        assertNotEquals("rt-lend-task", lendings.get(0).taskId);
        List<ItemLendingImage> lendingImages = mLendingDb.itemLendingDao().findAllItemLendingImages();
        assertEquals(1, lendingImages.size());
        assertEquals(lendings.get(0).id, lendingImages.get(0).itemLendingId);
        File restoredLendingImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE), lendingImages.get(0).fileName);
        assertTrue(restoredLendingImage.exists());
        File restoredLendingThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_LENDING_IMAGE_THUMBNAIL), lendingImages.get(0).fileName);
        assertTrue(restoredLendingThumb.exists());
        // the future-due unreturned lending's return reminder is re-enqueued
        // under the NEW task id
        List<WorkInfo> lendingWorkInfos = WorkManager.getInstance(mContext)
                .getWorkInfosForUniqueWork(lendings.get(0).taskId).get();
        assertEquals(1, lendingWorkInfos.size());
        assertEquals(WorkInfo.State.ENQUEUED, lendingWorkInfos.get(0).getState());

        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(1, checklists.size());
        assertEquals("RT checklist", checklists.get(0).title);
        assertEquals(now.getTime(), checklists.get(0).createdDateTime.getTime());
        assertEquals(now.getTime() + 1000, checklists.get(0).updatedDateTime.getTime());
        List<ItemChecklistItem> checklistItems = mChecklistDb.itemChecklistDao().findAllItemChecklistItems();
        assertEquals(1, checklistItems.size());
        assertEquals(checklists.get(0).id, checklistItems.get(0).itemChecklistId);
        assertEquals(Long.valueOf(restoredItemId), checklistItems.get(0).itemId);
        assertNotNull(checklistItems.get(0).checkedDateTime);

        zipFile.delete();
    }

    @Test
    public void roundTrip() throws Exception {
        Date now = new Date();

        // capture every payload written below so that the files restored by
        // ImportCmd can be byte-compared against the originals after import
        Map<File, byte[]> originalPayloads = new HashMap<>();

        File itemImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE);
        itemImageDir.mkdirs();
        File itemImageFile = new File(itemImageDir, "roundtrip.jpg");
        byte[] itemImagePayload = "roundtrip-item-data".getBytes();
        originalPayloads.put(itemImageFile, itemImagePayload);
        writeBytes(itemImageFile, itemImagePayload);

        File itemThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL);
        itemThumbDir.mkdirs();
        File itemThumbFile = new File(itemThumbDir, "roundtrip.jpg");
        byte[] itemThumbPayload = "roundtrip-item-thumb".getBytes();
        originalPayloads.put(itemThumbFile, itemThumbPayload);
        writeBytes(itemThumbFile, itemThumbPayload);

        File maintImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE);
        maintImageDir.mkdirs();
        File maintImageFile = new File(maintImageDir, "roundtrip_maint.jpg");
        byte[] maintImagePayload = "roundtrip-maint-data".getBytes();
        originalPayloads.put(maintImageFile, maintImagePayload);
        writeBytes(maintImageFile, maintImagePayload);

        File maintThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL);
        maintThumbDir.mkdirs();
        File maintThumbFile = new File(maintThumbDir, "roundtrip_maint.jpg");
        byte[] maintThumbPayload = "roundtrip-maint-thumb".getBytes();
        originalPayloads.put(maintThumbFile, maintThumbPayload);
        writeBytes(maintThumbFile, maintThumbPayload);

        File usageImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE);
        usageImageDir.mkdirs();
        File usageImageFile = new File(usageImageDir, "roundtrip_usage.jpg");
        byte[] usageImagePayload = "roundtrip-usage-data".getBytes();
        originalPayloads.put(usageImageFile, usageImagePayload);
        writeBytes(usageImageFile, usageImagePayload);

        File usageThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL);
        usageThumbDir.mkdirs();
        File usageThumbFile = new File(usageThumbDir, "roundtrip_usage.jpg");
        byte[] usageThumbPayload = "roundtrip-usage-thumb".getBytes();
        originalPayloads.put(usageThumbFile, usageThumbPayload);
        writeBytes(usageThumbFile, usageThumbPayload);

        File purchaseImageDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE);
        purchaseImageDir.mkdirs();
        File purchaseImageFile = new File(purchaseImageDir, "roundtrip_purchase.jpg");
        byte[] purchaseImagePayload = "roundtrip-purchase-data".getBytes();
        originalPayloads.put(purchaseImageFile, purchaseImagePayload);
        writeBytes(purchaseImageFile, purchaseImagePayload);

        File purchaseThumbDir = new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL);
        purchaseThumbDir.mkdirs();
        File purchaseThumbFile = new File(purchaseThumbDir, "roundtrip_purchase.jpg");
        byte[] purchaseThumbPayload = "roundtrip-purchase-thumb".getBytes();
        originalPayloads.put(purchaseThumbFile, purchaseThumbPayload);
        writeBytes(purchaseThumbFile, purchaseThumbPayload);

        Item item = TestSeeds.item("Round Trip Item", now);
        item.amount = 8;
        item.minAmount = 5;
        item.price = new BigDecimal("123.45");
        item.description = "Round trip test";
        item.barcode = "1234567890";
        item.expiredDateTime = new Date(now.getTime() + 2592000000L);
        TreeSet<ItemTag> itemTags = new TreeSet<>();
        itemTags.add(TestSeeds.itemTag("roundtrip", now));
        ItemImage itemImg = TestSeeds.itemImage("roundtrip.jpg", now);
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, itemTags,
                new ArrayList<>(Arrays.asList(itemImg)));

        ItemMaintenance maintenance = TestSeeds.itemMaintenance(itemId, "Round trip maintenance",
                new BigDecimal("75.00"), now);
        long maintId = mMaintenanceDb.itemMaintenanceDao().insert(maintenance);

        ItemMaintenanceImage maintImg = new ItemMaintenanceImage();
        maintImg.itemMaintenanceId = maintId;
        maintImg.fileName = "roundtrip_maint.jpg";
        maintImg.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintImg);

        ItemUsage usage = TestSeeds.itemUsage(itemId, "Round trip usage", now);
        usage.amount = 2;
        long usageId = mUsageDb.itemUsageDao().insert(usage);

        ItemUsageImage usageImg = new ItemUsageImage();
        usageImg.itemUsageId = usageId;
        usageImg.fileName = "roundtrip_usage.jpg";
        usageImg.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usageImg);

        ItemPurchase purchase = TestSeeds.itemPurchase(itemId, new BigDecimal("40.00"), now, now);
        purchase.description = "Round trip purchase";
        purchase.amount = 4;
        long purchaseId = mPurchaseDb.itemPurchaseDao().insert(purchase);

        ItemPurchaseImage purchaseImg = new ItemPurchaseImage();
        purchaseImg.itemPurchaseId = purchaseId;
        purchaseImg.fileName = "roundtrip_purchase.jpg";
        purchaseImg.createdDateTime = now;
        mPurchaseDb.itemPurchaseDao().insert(purchaseImg);

        ItemReminder reminder = TestSeeds.itemReminder(itemId, "roundtrip-task", "Round trip reminder",
                new Date(now.getTime() + 172800000), now);
        mReminderDb.itemReminderDao().insertItemReminder(reminder);

        // Create item checklist
        ItemChecklist checklist = TestSeeds.itemChecklist("Round trip checklist", now);
        checklist.description = "Round trip description";
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);
        long checklistId = checklistState.getChecklistId();

        // Add items to checklist
        // null checkedDateTime = not checked
        ItemChecklistItem checklistItem1 =
                TestSeeds.itemChecklistItem(checklistId, itemId, null, now);
        mChecklistDb.itemChecklistDao().insertItemChecklistItems(Collections.singletonList(checklistItem1));

        // Add a second item to the checklist
        Item item2 = TestSeeds.item("Round Trip Item 2", now);
        item2.amount = 3;
        long itemId2 = TestSeeds.insertItemWithRelations(mAppDb, item2, null, null);

        ItemChecklistItem checklistItem2 =
                TestSeeds.itemChecklistItem(checklistId, itemId2, now, now); // this one is checked
        mChecklistDb.itemChecklistDao().insertItemChecklistItems(Collections.singletonList(checklistItem2));

        // Update checklist timestamp
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        mChecklistDb.itemChecklistDao().updateItemChecklist(checklist);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();

        mAppDb.close();
        mAppDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();

        mMaintenanceDb.close();
        mMaintenanceDb = Room.inMemoryDatabaseBuilder(mContext, ItemMaintenanceDatabase.class)
                .allowMainThreadQueries().build();

        mUsageDb.close();
        mUsageDb = Room.inMemoryDatabaseBuilder(mContext, ItemUsageDatabase.class)
                .allowMainThreadQueries().build();

        mReminderDb.close();
        mReminderDb = Room.inMemoryDatabaseBuilder(mContext, ItemReminderDatabase.class)
                .allowMainThreadQueries().build();

        mPurchaseDb.close();
        mPurchaseDb = Room.inMemoryDatabaseBuilder(mContext, ItemPurchaseDatabase.class)
                .allowMainThreadQueries().build();

        mChecklistDb.close();
        mChecklistDb = Room.inMemoryDatabaseBuilder(mContext, ItemChecklistDatabase.class)
                .allowMainThreadQueries().build();

        // note: this second provider lazily creates its own executor pool which tearDown does not track; the leak is accepted (bounded to one pool per roundTrip run)
        mProvider = Provider.createProvider(mContext, new TestBackupProviderModule());

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(2, items.size());
        ItemState restoredItemState = items.stream()
                .filter(is -> "Round Trip Item".equals(is.getItem().name))
                .findFirst()
                .orElse(null);
        assertNotNull(restoredItemState);
        Item restoredItem = restoredItemState.getItem();
        assertEquals("Round Trip Item", restoredItem.name);
        assertEquals(8, restoredItem.amount);
        assertEquals(Integer.valueOf(5), restoredItem.minAmount);
        assertEquals(new BigDecimal("123.45"), restoredItem.price);
        assertEquals("Round trip test", restoredItem.description);
        assertEquals("1234567890", restoredItem.barcode);
        assertNotNull(restoredItem.expiredDateTime);

        assertEquals(1, restoredItemState.getItemImages().size());
        assertTrue(restoredItemState.getItemImages().get(0).fileName.endsWith(".jpg"));
        assertNotEquals("roundtrip.jpg", restoredItemState.getItemImages().get(0).fileName);

        File restoredItemImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE), restoredItemState.getItemImages().get(0).fileName);
        assertTrue(restoredItemImage.exists());

        File restoredItemThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_IMAGE_THUMBNAIL), restoredItemState.getItemImages().get(0).fileName);
        assertTrue(restoredItemThumb.exists());

        assertRestoredFileMatches(originalPayloads.get(itemImageFile), restoredItemImage);
        assertRestoredFileMatches(originalPayloads.get(itemThumbFile), restoredItemThumb);

        assertEquals(1, restoredItemState.getItemTags().size());
        assertEquals("roundtrip", restoredItemState.getItemTags().first().tag);

        ItemState restoredItemState2 = items.stream()
                .filter(is -> "Round Trip Item 2".equals(is.getItem().name))
                .findFirst()
                .orElse(null);
        assertNotNull(restoredItemState2);
        assertEquals(3, restoredItemState2.getItem().amount);
        assertNull(restoredItemState2.getItem().minAmount);

        List<ItemMaintenance> maintenances = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances();
        assertEquals(1, maintenances.size());
        assertEquals("Round trip maintenance", maintenances.get(0).description);
        assertEquals(new BigDecimal("75.00"), maintenances.get(0).cost);

        List<ItemMaintenanceImage> maintImages = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages();
        assertEquals(1, maintImages.size());
        assertTrue(maintImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("roundtrip_maint.jpg", maintImages.get(0).fileName);
        File restoredMaintImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE), maintImages.get(0).fileName);
        assertTrue(restoredMaintImage.exists());
        File restoredMaintThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_MAINTENANCE_IMAGE_THUMBNAIL), maintImages.get(0).fileName);
        assertTrue(restoredMaintThumb.exists());
        assertRestoredFileMatches(originalPayloads.get(maintImageFile), restoredMaintImage);
        assertRestoredFileMatches(originalPayloads.get(maintThumbFile), restoredMaintThumb);

        List<ItemUsage> usages = mUsageDb.itemUsageDao().findAllItemUsages();
        assertEquals(1, usages.size());
        assertEquals("Round trip usage", usages.get(0).description);
        assertEquals(2, usages.get(0).amount);
        assertNotNull(usages.get(0).usageDateTime);
        assertEquals(now.getTime(), usages.get(0).usageDateTime.getTime());
        assertNotNull(usages.get(0).createdDateTime);
        assertEquals(now.getTime(), usages.get(0).createdDateTime.getTime());

        List<ItemUsageImage> usageImages = mUsageDb.itemUsageDao().findAllItemUsageImages();
        assertEquals(1, usageImages.size());
        assertTrue(usageImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("roundtrip_usage.jpg", usageImages.get(0).fileName);
        File restoredUsageImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE), usageImages.get(0).fileName);
        assertTrue(restoredUsageImage.exists());
        File restoredUsageThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_USAGE_IMAGE_THUMBNAIL), usageImages.get(0).fileName);
        assertTrue(restoredUsageThumb.exists());
        assertRestoredFileMatches(originalPayloads.get(usageImageFile), restoredUsageImage);
        assertRestoredFileMatches(originalPayloads.get(usageThumbFile), restoredUsageThumb);

        List<ItemPurchase> purchases = mPurchaseDb.itemPurchaseDao().findAllItemPurchases();
        assertEquals(1, purchases.size());
        assertEquals("Round trip purchase", purchases.get(0).description);
        assertEquals(4, purchases.get(0).amount);
        assertEquals(new BigDecimal("40.00"), purchases.get(0).cost);

        List<ItemPurchaseImage> purchaseImages = mPurchaseDb.itemPurchaseDao().findAllItemPurchaseImages();
        assertEquals(1, purchaseImages.size());
        assertTrue(purchaseImages.get(0).fileName.endsWith(".jpg"));
        assertNotEquals("roundtrip_purchase.jpg", purchaseImages.get(0).fileName);
        File restoredPurchaseImage = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseImage.exists());
        File restoredPurchaseThumb = new File(new File(mContext.getFilesDir(), Constants.FILE_DIR_ITEM_PURCHASE_IMAGE_THUMBNAIL), purchaseImages.get(0).fileName);
        assertTrue(restoredPurchaseThumb.exists());
        assertRestoredFileMatches(originalPayloads.get(purchaseImageFile), restoredPurchaseImage);
        assertRestoredFileMatches(originalPayloads.get(purchaseThumbFile), restoredPurchaseThumb);

        List<ItemReminder> reminders = mReminderDb.itemReminderDao().findAllItemReminders();
        assertEquals(1, reminders.size());
        assertEquals("Round trip reminder", reminders.get(0).message);

        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(1, checklists.size());
        assertEquals("Round trip checklist", checklists.get(0).title);
        assertEquals("Round trip description", checklists.get(0).description);
        assertNotNull(checklists.get(0).createdDateTime);
        assertNotNull(checklists.get(0).updatedDateTime);

        List<ItemChecklistItem> checklistItems = mChecklistDb.itemChecklistDao().findAllItemChecklistItems();
        assertEquals(2, checklistItems.size());

        // Verify one item is checked and one is not
        ItemChecklistItem uncheckedItem = checklistItems.stream()
                .filter(ci -> ci.checkedDateTime == null)
                .findFirst()
                .orElse(null);
        assertNotNull(uncheckedItem);
        assertNotNull(uncheckedItem.itemChecklistId);
        assertNotNull(uncheckedItem.itemId);

        ItemChecklistItem checkedItem = checklistItems.stream()
                .filter(ci -> ci.checkedDateTime != null)
                .findFirst()
                .orElse(null);
        assertNotNull(checkedItem);
        assertNotNull(checkedItem.checkedDateTime);
        assertNotNull(checkedItem.itemChecklistId);
        assertNotNull(checkedItem.itemId);

        // Verify all checklist items belong to the same checklist
        assertEquals(1L, checklistItems.stream()
                .map(ci -> ci.itemChecklistId)
                .distinct()
                .count());

        // Verify both items are referenced (both should have valid itemId mappings)
        assertEquals(2L, checklistItems.stream()
                .filter(ci -> ci.itemId != null)
                .count());

        zipFile.delete();
    }

    @Test
    public void importSameBackupTwice() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Duplicate Item";
        item.amount = 3;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        File zipFile = createBackupZip(data);

        new ImportCmd(mProvider).execute(zipFile).blockingGet();
        int count2 = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count2);
        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(2, items.size());

        zipFile.delete();
    }

    @Test
    public void importRemapsIds() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 999L;
        item.name = "Old ID Item";
        item.amount = 1;
        item.createdDateTime = now;
        data.items.add(item);

        ItemImage img = new ItemImage();
        img.id = 888L;
        img.itemId = 999L;
        img.fileName = "img.jpg";
        img.createdDateTime = now;
        data.itemImages.add(img);

        File zipFile = createBackupZip(data);

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, items.size());
        long newItemId = items.get(0).getItemId();
        assertTrue(newItemId != 999L);
        assertEquals(1, items.get(0).getItemImages().size());
        assertTrue(items.get(0).getItemImages().get(0).id != 888L);
        assertEquals(Long.valueOf(newItemId), items.get(0).getItemImages().get(0).itemId);

        zipFile.delete();
    }

    @Test
    public void importWithNullFileName() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "No Image Item";
        item.amount = 1;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        ItemImage img = new ItemImage();
        img.id = 1L;
        img.itemId = 1L;
        img.fileName = null;
        img.createdDateTime = now;
        data.itemImages.add(img);

        List<ItemMaintenance> maintEntries = new ArrayList<>();
        ItemMaintenance maint = new ItemMaintenance();
        maint.id = 1L;
        maint.itemId = 1L;
        maint.description = "No image maint";
        maint.cost = new BigDecimal("10.00");
        maint.maintenanceDateTime = now;
        maint.createdDateTime = now;
        maintEntries.add(maint);

        List<ItemMaintenanceImage> maintImgEntries = new ArrayList<>();
        ItemMaintenanceImage maintImg = new ItemMaintenanceImage();
        maintImg.id = 1L;
        maintImg.itemMaintenanceId = 1L;
        maintImg.fileName = null;
        maintImg.createdDateTime = now;
        maintImgEntries.add(maintImg);

        File zipFile = createBackupZip(data,
                sections(
                        ItemMaintenanceBackupContributor.maintenancesSection(maintEntries),
                        ItemMaintenanceBackupContributor.maintenanceImagesSection(maintImgEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count);

        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, items.size());
        assertEquals(1, items.get(0).getItemImages().size());
        assertNull(items.get(0).getItemImages().get(0).fileName);

        List<ItemMaintenance> maintenances = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances();
        assertEquals(1, maintenances.size());

        List<ItemMaintenanceImage> maintImages = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages();
        assertEquals(1, maintImages.size());
        assertNull(maintImages.get(0).fileName);

        zipFile.delete();
    }

    @Test
    public void importGeneratesNewTaskIds() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Reminder Item";
        item.amount = 1;
        item.createdDateTime = now;
        data.items.add(item);

        List<ItemReminder> reminderEntries = new ArrayList<>();
        ItemReminder reminder1 = new ItemReminder();
        reminder1.id = 1L;
        reminder1.itemId = 1L;
        reminder1.taskId = "original-task-1";
        reminder1.reminderDateTime = new Date(now.getTime() + 86400000);
        reminder1.message = "Reminder 1";
        reminder1.createdDateTime = now;
        reminderEntries.add(reminder1);

        ItemReminder reminder2 = new ItemReminder();
        reminder2.id = 2L;
        reminder2.itemId = 1L;
        reminder2.taskId = "original-task-2";
        reminder2.reminderDateTime = new Date(now.getTime() + 172800000);
        reminder2.message = "Reminder 2";
        reminder2.createdDateTime = now;
        reminderEntries.add(reminder2);

        File zipFile = createBackupZip(data,
                sections(ItemReminderBackupContributor.remindersSection(reminderEntries)));

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemReminder> reminders = mReminderDb.itemReminderDao().findAllItemReminders();
        assertEquals(2, reminders.size());
        for (ItemReminder r : reminders) {
            assertTrue(!"original-task-1".equals(r.taskId));
            assertTrue(!"original-task-2".equals(r.taskId));
        }
        assertTrue(!reminders.get(0).taskId.equals(reminders.get(1).taskId));

        zipFile.delete();
    }

    @Test
    public void importSkipsOrphans() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();

        List<ItemMaintenance> maintEntries = new ArrayList<>();
        ItemMaintenance orphanMaint = new ItemMaintenance();
        orphanMaint.id = 1L;
        orphanMaint.itemId = 999L;
        orphanMaint.description = "Orphan maintenance";
        orphanMaint.cost = new BigDecimal("10.00");
        orphanMaint.maintenanceDateTime = now;
        orphanMaint.createdDateTime = now;
        maintEntries.add(orphanMaint);

        List<ItemMaintenanceImage> maintImgEntries = new ArrayList<>();
        ItemMaintenanceImage orphanMaintImg = new ItemMaintenanceImage();
        orphanMaintImg.id = 1L;
        orphanMaintImg.itemMaintenanceId = 1L;
        orphanMaintImg.fileName = "orphan_maint.jpg";
        orphanMaintImg.createdDateTime = now;
        maintImgEntries.add(orphanMaintImg);

        List<ItemUsage> usageEntries = new ArrayList<>();
        ItemUsage orphanUsage = new ItemUsage();
        orphanUsage.id = 1L;
        orphanUsage.itemId = 999L;
        orphanUsage.description = "Orphan usage";
        orphanUsage.amount = 1;
        orphanUsage.createdDateTime = now;
        usageEntries.add(orphanUsage);

        List<ItemUsageImage> usageImgEntries = new ArrayList<>();
        ItemUsageImage orphanUsageImg = new ItemUsageImage();
        orphanUsageImg.id = 1L;
        orphanUsageImg.itemUsageId = 1L;
        orphanUsageImg.fileName = "orphan_usage.jpg";
        orphanUsageImg.createdDateTime = now;
        usageImgEntries.add(orphanUsageImg);

        List<ItemReminder> reminderEntries = new ArrayList<>();
        ItemReminder orphanReminder = new ItemReminder();
        orphanReminder.id = 1L;
        orphanReminder.itemId = 999L;
        orphanReminder.taskId = "orphan-task";
        orphanReminder.reminderDateTime = new Date(now.getTime() + 86400000);
        orphanReminder.message = "Orphan reminder";
        orphanReminder.createdDateTime = now;
        reminderEntries.add(orphanReminder);

        File zipFile = createBackupZip(data,
                sections(
                        ItemMaintenanceBackupContributor.maintenancesSection(maintEntries),
                        ItemMaintenanceBackupContributor.maintenanceImagesSection(maintImgEntries),
                        ItemUsageBackupContributor.usagesSection(usageEntries),
                        ItemUsageBackupContributor.usageImagesSection(usageImgEntries),
                        ItemReminderBackupContributor.remindersSection(reminderEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(0, count);
        assertTrue(mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances().isEmpty());
        assertTrue(mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages().isEmpty());
        assertTrue(mUsageDb.itemUsageDao().findAllItemUsages().isEmpty());
        assertTrue(mUsageDb.itemUsageDao().findAllItemUsageImages().isEmpty());
        assertTrue(mReminderDb.itemReminderDao().findAllItemReminders().isEmpty());

        zipFile.delete();
    }

    @Test
    public void importSkipsOrphanImages() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();

        Item item = new Item();
        item.id = 1L;
        item.name = "Parent Item";
        item.amount = 1;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        List<ItemMaintenance> maintEntries = new ArrayList<>();
        ItemMaintenance orphanMaint = new ItemMaintenance();
        orphanMaint.id = 99L;
        orphanMaint.itemId = 999L;
        orphanMaint.description = "Orphan";
        orphanMaint.cost = new BigDecimal("10.00");
        orphanMaint.maintenanceDateTime = now;
        orphanMaint.createdDateTime = now;
        maintEntries.add(orphanMaint);

        List<ItemMaintenanceImage> maintImgEntries = new ArrayList<>();
        ItemMaintenanceImage orphanMaintImg = new ItemMaintenanceImage();
        orphanMaintImg.id = 1L;
        orphanMaintImg.itemMaintenanceId = 99L;
        orphanMaintImg.fileName = "orphan_maint.jpg";
        orphanMaintImg.createdDateTime = now;
        maintImgEntries.add(orphanMaintImg);

        List<ItemUsage> usageEntries = new ArrayList<>();
        ItemUsage orphanUsage = new ItemUsage();
        orphanUsage.id = 99L;
        orphanUsage.itemId = 999L;
        orphanUsage.description = "Orphan usage";
        orphanUsage.amount = 1;
        orphanUsage.createdDateTime = now;
        usageEntries.add(orphanUsage);

        List<ItemUsageImage> usageImgEntries = new ArrayList<>();
        ItemUsageImage orphanUsageImg = new ItemUsageImage();
        orphanUsageImg.id = 1L;
        orphanUsageImg.itemUsageId = 99L;
        orphanUsageImg.fileName = "orphan_usage.jpg";
        orphanUsageImg.createdDateTime = now;
        usageImgEntries.add(orphanUsageImg);

        File zipFile = createBackupZip(data,
                sections(
                        ItemMaintenanceBackupContributor.maintenancesSection(maintEntries),
                        ItemMaintenanceBackupContributor.maintenanceImagesSection(maintImgEntries),
                        ItemUsageBackupContributor.usagesSection(usageEntries),
                        ItemUsageBackupContributor.usageImagesSection(usageImgEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count);

        List<ItemMaintenance> maintList = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenances();
        assertTrue(maintList.isEmpty());
        List<ItemMaintenanceImage> maintImgList = mMaintenanceDb.itemMaintenanceDao().findAllItemMaintenanceImages();
        assertTrue(maintImgList.isEmpty());

        List<ItemUsage> usageList = mUsageDb.itemUsageDao().findAllItemUsages();
        assertTrue(usageList.isEmpty());
        List<ItemUsageImage> usageImgList = mUsageDb.itemUsageDao().findAllItemUsageImages();
        assertTrue(usageImgList.isEmpty());

        zipFile.delete();
    }

    @Test
    public void backupDataJsonRoundTrip() throws Exception {
        // BackupData owns only the items core; per-module sections are
        // round-tripped by the per-contributor template and fixture tests.
        Date now = new Date();

        BackupData original = new BackupData();
        original.version = 3;
        original.exportedAt = now.getTime();

        Item item = new Item();
        item.id = 1L;
        item.name = "Test Item";
        item.amount = 10;
        item.minAmount = 7;
        item.price = new BigDecimal("99.99");
        item.description = "Test description";
        item.barcode = "9876543210";
        item.expiredDateTime = new Date(now.getTime() + 2592000000L);
        item.createdDateTime = now;
        item.updatedDateTime = now;
        original.items.add(item);

        ItemImage img = new ItemImage();
        img.id = 1L;
        img.itemId = 1L;
        img.fileName = "test.jpg";
        img.createdDateTime = now;
        original.itemImages.add(img);

        ItemTag tag = new ItemTag();
        tag.id = 1L;
        tag.itemId = 1L;
        tag.tag = "testtag";
        tag.createdDateTime = now;
        original.itemTags.add(tag);

        JSONObject json = original.toJson();
        BackupData restored = BackupData.fromJson(json);

        assertEquals(original.version, restored.version);
        assertEquals(original.exportedAt, restored.exportedAt);

        assertEquals(1, restored.items.size());
        assertEquals(Long.valueOf(1L), restored.items.get(0).id);
        assertEquals("Test Item", restored.items.get(0).name);
        assertEquals(10, restored.items.get(0).amount);
        assertEquals(Integer.valueOf(7), restored.items.get(0).minAmount);
        assertEquals(new BigDecimal("99.99"), restored.items.get(0).price);
        assertEquals("Test description", restored.items.get(0).description);
        assertEquals("9876543210", restored.items.get(0).barcode);
        assertNotNull(restored.items.get(0).expiredDateTime);
        assertEquals(item.expiredDateTime.getTime(), restored.items.get(0).expiredDateTime.getTime());
        assertNotNull(restored.items.get(0).createdDateTime);
        assertEquals(now.getTime(), restored.items.get(0).createdDateTime.getTime());
        assertNotNull(restored.items.get(0).updatedDateTime);
        assertEquals(now.getTime(), restored.items.get(0).updatedDateTime.getTime());

        assertEquals(1, restored.itemImages.size());
        assertEquals(Long.valueOf(1L), restored.itemImages.get(0).id);
        assertEquals(Long.valueOf(1L), restored.itemImages.get(0).itemId);
        assertEquals("test.jpg", restored.itemImages.get(0).fileName);
        assertNotNull(restored.itemImages.get(0).createdDateTime);

        assertEquals(1, restored.itemTags.size());
        assertEquals(Long.valueOf(1L), restored.itemTags.get(0).id);
        assertEquals(Long.valueOf(1L), restored.itemTags.get(0).itemId);
        assertEquals("testtag", restored.itemTags.get(0).tag);
        assertNotNull(restored.itemTags.get(0).createdDateTime);
    }

    @Test
    public void importOldBackupWithoutUsageDateTimeFallsBackToCreatedDateTime() throws Exception {
        // Simulates an old backup (pre usage_date_time) where the itemUsage
        // entry omits the usageDateTime key entirely. The usage contributor's
        // import must fall back to createdDateTime so the row keeps a usage
        // date.
        Date now = new Date();
        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Old Backup Item";
        item.amount = 1;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        JSONObject usageObj = new JSONObject();
        usageObj.put("id", 1L);
        usageObj.put("itemId", 1L);
        usageObj.put("description", "Old backup usage");
        usageObj.put("amount", 3);
        usageObj.put("createdDateTime", now.getTime());
        // intentionally NO usageDateTime key
        JSONArray usages = new JSONArray();
        usages.put(usageObj);

        File zipFile = createBackupZip(data, sections(
                ItemUsageBackupContributor.usagesSection(
                        ItemUsageBackupContributor.usagesFromJson(usages))));

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemUsage> importedUsages = mUsageDb.itemUsageDao().findAllItemUsages();
        assertEquals(1, importedUsages.size());
        assertEquals("Old backup usage", importedUsages.get(0).description);
        assertEquals(3, importedUsages.get(0).amount);
        assertNotNull(importedUsages.get(0).createdDateTime);
        assertEquals(now.getTime(), importedUsages.get(0).createdDateTime.getTime());
        assertNotNull("Old backups without usageDateTime must fall back to createdDateTime",
                importedUsages.get(0).usageDateTime);
        assertEquals(now.getTime(), importedUsages.get(0).usageDateTime.getTime());

        zipFile.delete();
    }

    @Test
    public void backupDataJsonRoundTripOldBackupWithoutMinAmount() throws Exception {
        // Simulates a v1 backup (pre min_amount) where the item entry omits the
        // minAmount key entirely. BackupData.fromJson must yield minAmount == null
        // so ImportCmd imports the item with no threshold set.
        Date now = new Date();
        JSONObject itemObj = new JSONObject();
        itemObj.put("id", 1L);
        itemObj.put("name", "Old backup item");
        itemObj.put("amount", 4);
        itemObj.put("createdDateTime", now.getTime());
        // intentionally NO minAmount key
        JSONArray items = new JSONArray();
        items.put(itemObj);

        JSONObject json = new JSONObject();
        json.put("version", 1);
        json.put("exportedAt", now.getTime());
        json.put("items", items);

        BackupData restored = BackupData.fromJson(json);
        assertEquals(1, restored.items.size());
        assertEquals("Old backup item", restored.items.get(0).name);
        assertEquals(4, restored.items.get(0).amount);
        assertNull("Old backups without minAmount must deserialize to null",
                restored.items.get(0).minAmount);
    }

    @Test
    public void archivedFlagRoundTripsThroughBackupImport() throws Exception {
        // the backup must carry the archived flag (and the export must include
        // archived rows at all) so a restore does not silently reactivate
        // archived items
        Date now = new Date();
        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Archived Import Item";
        item.amount = 2;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        item.archived = true;
        data.items.add(item);

        File zipFile = createBackupZip(data);
        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        // import asserts through the UNFILTERED query family: the imported
        // row is archived, so the active-only queries would (correctly) hide it
        List<ItemState> importedStates =
                mAppDb.itemDao().findAllItemStatesWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, importedStates.size());
        assertTrue("archived flag must survive the backup round trip",
                importedStates.get(0).getItem().archived);
        assertTrue("an archived import must NOT surface in the active list",
                mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null).isEmpty());

        zipFile.delete();
    }

    @Test
    public void preArchiveBackupWithoutArchivedKeyImportsAsActive() throws Exception {
        // a pre-archive backup's item entry omits the "archived" key entirely;
        // it must import ACTIVE (optBoolean default false), not fail
        Date now = new Date();
        JSONObject itemObj = new JSONObject();
        itemObj.put("id", 1L);
        itemObj.put("name", "Pre-archive item");
        itemObj.put("amount", 1);
        itemObj.put("createdDateTime", now.getTime());
        itemObj.put("updatedDateTime", now.getTime());
        // intentionally NO archived key
        JSONArray items = new JSONArray();
        items.put(itemObj);

        JSONObject json = new JSONObject();
        json.put("version", 2);
        json.put("exportedAt", now.getTime());
        json.put("items", items);

        BackupData restored = BackupData.fromJson(json);
        assertEquals(1, restored.items.size());
        assertFalse("missing archived key must deserialize to false",
                restored.items.get(0).archived);

        File zipFile = createBackupZip(restored);
        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemState> importedStates =
                mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, importedStates.size());
        assertFalse("pre-archive backups must import as active",
                importedStates.get(0).getItem().archived);

        zipFile.delete();
    }

    @Test
    public void locationRoundTripRestoresTreeAndItemLinks() throws Exception {
        // locations round trip: export → wipe the base DB (fresh in-memory
        // instance, the roundTrip pattern) → import → the tree must come
        // back with NEW ids, the child re-parented to the NEW root, and
        // every item's locationId remapped onto the restored rows
        Date now = new Date();

        ItemLocation root = new ItemLocation();
        root.name = "Kitchen";
        root.createdDateTime = now;
        mAppDb.itemLocationDao().insertLocation(root);
        long oldRootId = root.id;

        ItemLocation child = new ItemLocation();
        child.name = "Fridge";
        child.parentLocationId = oldRootId;
        child.createdDateTime = new Date(now.getTime() + 1000);
        mAppDb.itemLocationDao().insertLocation(child);
        long oldChildId = child.id;

        Item itemInRoot = TestSeeds.item("Root Item", now);
        itemInRoot.locationId = oldRootId;
        TestSeeds.insertItemWithRelations(mAppDb, itemInRoot, null, null);

        Item itemInChild = TestSeeds.item("Child Item", now);
        itemInChild.locationId = oldChildId;
        TestSeeds.insertItemWithRelations(mAppDb, itemInChild, null, null);

        Item unlocatedItem = TestSeeds.item("Unlocated Item", now);
        TestSeeds.insertItemWithRelations(mAppDb, unlocatedItem, null, null);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();

        JSONObject json = extractJsonFromZip(zipFile);
        assertEquals(3, json.getInt("version"));
        JSONArray locationsJson = json.getJSONArray("itemLocations");
        assertEquals(2, locationsJson.length());
        // the child travels with its (old) parent id and the breadcrumb
        // root → leaf order is reconstructable from it
        JSONObject rootJson = locationsJson.getJSONObject(0).getString("name").equals("Kitchen")
                ? locationsJson.getJSONObject(0) : locationsJson.getJSONObject(1);
        JSONObject childJson = rootJson == locationsJson.getJSONObject(0)
                ? locationsJson.getJSONObject(1) : locationsJson.getJSONObject(0);
        assertTrue(childJson.getLong("parentLocationId") == oldRootId);
        assertTrue(rootJson.isNull("parentLocationId"));

        // fresh in-memory DB state per the roundTrip pattern: the import
        // must rebuild everything from the zip alone
        mAppDb.close();
        mAppDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        // note: this second provider lazily creates its own executor pool
        // which tearDown does not track; the leak is accepted (bounded to
        // one pool per location round-trip run)
        mProvider = Provider.createProvider(mContext, new TestBackupProviderModule());

        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        // locations restored with NEW ids
        List<ItemLocation> locations = mAppDb.itemLocationDao().findAll();
        assertEquals(2, locations.size());
        ItemLocation restoredRoot = null;
        ItemLocation restoredChild = null;
        for (ItemLocation location : locations) {
            if ("Kitchen".equals(location.name)) {
                restoredRoot = location;
            } else if ("Fridge".equals(location.name)) {
                restoredChild = location;
            }
        }
        assertNotNull(restoredRoot);
        assertNotNull(restoredChild);
        assertNotEquals("root must be re-inserted under a new id", oldRootId, (long) restoredRoot.id);
        assertNotEquals("child must be re-inserted under a new id", oldChildId, (long) restoredChild.id);
        assertEquals("child must be re-parented onto the NEW root id",
                restoredRoot.id, restoredChild.parentLocationId);
        assertNotNull(restoredRoot.createdDateTime);

        // item location links remapped onto the restored rows
        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(3, items.size());
        ItemState restoredRootItem = null;
        ItemState restoredChildItem = null;
        ItemState restoredUnlocatedItem = null;
        for (ItemState itemState : items) {
            String name = itemState.getItem().name;
            if ("Root Item".equals(name)) {
                restoredRootItem = itemState;
            } else if ("Child Item".equals(name)) {
                restoredChildItem = itemState;
            } else if ("Unlocated Item".equals(name)) {
                restoredUnlocatedItem = itemState;
            }
        }
        assertNotNull(restoredRootItem);
        assertNotNull(restoredChildItem);
        assertNotNull(restoredUnlocatedItem);
        assertEquals("item in the root location must point at the NEW root id",
                Long.valueOf(restoredRoot.id), restoredRootItem.getItem().locationId);
        assertEquals("item in the child location must point at the NEW child id",
                Long.valueOf(restoredChild.id), restoredChildItem.getItem().locationId);
        assertNull("the unlocated item must stay unlocated",
                restoredUnlocatedItem.getItem().locationId);

        zipFile.delete();
    }

    @Test
    public void importDanglingLocationReferencesAreTolerated() throws Exception {
        // a hand-built backup whose location references point at rows that
        // are NOT in the backup (corrupt/truncated source): the child
        // location degrades to a root and the item imports unlocated,
        // instead of the import crashing on foreign keys that do not exist
        Date now = new Date();
        BackupData data = new BackupData();

        ItemLocation location = new ItemLocation();
        location.id = 10L;
        location.name = "Orphan Child";
        location.parentLocationId = 999L; // parent row not in the backup
        location.createdDateTime = now;
        data.itemLocations.add(location);

        Item item = new Item();
        item.id = 1L;
        item.name = "Dangling Location Item";
        item.amount = 1;
        item.locationId = 4242L; // location row not in the backup
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        File zipFile = createBackupZip(data);
        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        List<ItemLocation> locations = mAppDb.itemLocationDao().findAll();
        assertEquals(1, locations.size());
        assertEquals("Orphan Child", locations.get(0).name);
        assertNotEquals("row must be re-inserted under a new id", 10L, (long) locations.get(0).id);
        assertNull("dangling parent id must degrade to a root location",
                locations.get(0).parentLocationId);

        List<ItemState> importedItems = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, importedItems.size());
        assertNull("dangling item location id must import unlocated",
                importedItems.get(0).getItem().locationId);

        zipFile.delete();
    }

    @Test
    public void v2BackupWithoutLocationsKeyImportsUnlocated() throws Exception {
        // a v2 (pre-locations) backup has no itemLocations root key and no
        // per-item locationId key: fromJson must yield an empty location
        // list and null item links, and the import must complete with zero
        // locations and unlocated items
        Date now = new Date();
        JSONObject itemObj = new JSONObject();
        itemObj.put("id", 1L);
        itemObj.put("name", "V2 Item");
        itemObj.put("amount", 1);
        itemObj.put("createdDateTime", now.getTime());
        itemObj.put("updatedDateTime", now.getTime());
        // intentionally NO locationId key and NO itemLocations root key
        JSONArray items = new JSONArray();
        items.put(itemObj);

        JSONObject json = new JSONObject();
        json.put("version", 2);
        json.put("exportedAt", now.getTime());
        json.put("items", items);

        BackupData restored = BackupData.fromJson(json);
        assertEquals(2, restored.version);
        assertTrue("v2 backups carry no locations section",
                restored.itemLocations.isEmpty());
        assertNull("v2 items must deserialize unlocated",
                restored.items.get(0).locationId);

        File zipFile = createBackupZip(restored);
        new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertTrue("a v2 restore must not invent locations",
                mAppDb.itemLocationDao().findAll().isEmpty());
        List<ItemState> importedStates =
                mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(1, importedStates.size());
        assertNull(importedStates.get(0).getItem().locationId);

        zipFile.delete();
    }

    @Test
    public void exportWithItemChecklists() throws Exception {
        Date now = new Date();

        // Create items
        Item item1 = TestSeeds.item("Item A", now);
        item1.amount = 5;
        long itemId1 = TestSeeds.insertItemWithRelations(mAppDb, item1, null, null);

        Item item2 = TestSeeds.item("Item B", now);
        item2.amount = 3;
        long itemId2 = TestSeeds.insertItemWithRelations(mAppDb, item2, null, null);

        // Create item checklist
        ItemChecklist checklist = TestSeeds.itemChecklist("Moving home", now);
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);
        long checklistId = checklistState.getChecklistId();

        // Add all items to checklist
        ItemChecklistItem checklistItem1 =
                TestSeeds.itemChecklistItem(checklistId, itemId1, null, now);
        mChecklistDb.itemChecklistDao().insertItemChecklistItems(Collections.singletonList(checklistItem1));

        ItemChecklistItem checklistItem2 =
                TestSeeds.itemChecklistItem(checklistId, itemId2, now, now); // checked
        mChecklistDb.itemChecklistDao().insertItemChecklistItems(Collections.singletonList(checklistItem2));

        // Update checklist timestamp
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        mChecklistDb.itemChecklistDao().updateItemChecklist(checklist);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        JSONObject json = extractJsonFromZip(zipFile);

        JSONArray checklistsJson = json.getJSONArray("itemChecklists");
        assertEquals(1, checklistsJson.length());
        assertEquals("Moving home", checklistsJson.getJSONObject(0).getString("title"));
        assertFalse(checklistsJson.getJSONObject(0).isNull("createdDateTime"));
        assertFalse(checklistsJson.getJSONObject(0).isNull("updatedDateTime"));

        JSONArray checklistItemsJson = json.getJSONArray("itemChecklistItems");
        assertEquals(2, checklistItemsJson.length());
        // Verify one checked and one unchecked
        boolean hasCheckedItem = false;
        boolean hasUncheckedItem = false;
        for (int i = 0; i < checklistItemsJson.length(); i++) {
            JSONObject item = checklistItemsJson.getJSONObject(i);
            if (item.isNull("checkedDateTime")) {
                hasUncheckedItem = true;
            } else {
                hasCheckedItem = true;
            }
            assertFalse(item.isNull("itemChecklistId"));
            assertFalse(item.isNull("itemId"));
        }
        assertTrue(hasCheckedItem);
        assertTrue(hasUncheckedItem);

        zipFile.delete();
    }

    @Test
    public void importItemChecklists() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item1 = new Item();
        item1.id = 1L;
        item1.name = "Import Item 1";
        item1.amount = 2;
        item1.createdDateTime = now;
        item1.updatedDateTime = now;
        data.items.add(item1);

        Item item2 = new Item();
        item2.id = 2L;
        item2.name = "Import Item 2";
        item2.amount = 4;
        item2.createdDateTime = now;
        item2.updatedDateTime = now;
        data.items.add(item2);

        List<ItemChecklist> checklistEntries = new ArrayList<>();
        ItemChecklist checklist = new ItemChecklist();
        checklist.id = 1L;
        checklist.title = "Moving home";
        checklist.createdDateTime = now;
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        checklistEntries.add(checklist);

        List<ItemChecklistItem> checklistItemEntries = new ArrayList<>();
        ItemChecklistItem checklistItem1 = new ItemChecklistItem();
        checklistItem1.id = 1L;
        checklistItem1.itemChecklistId = 1L;
        checklistItem1.itemId = 1L;
        checklistItem1.createdDateTime = now;
        checklistItem1.checkedDateTime = null;
        checklistItemEntries.add(checklistItem1);

        ItemChecklistItem checklistItem2 = new ItemChecklistItem();
        checklistItem2.id = 2L;
        checklistItem2.itemChecklistId = 1L;
        checklistItem2.itemId = 2L;
        checklistItem2.createdDateTime = now;
        checklistItem2.checkedDateTime = now;
        checklistItemEntries.add(checklistItem2);

        File zipFile = createBackupZip(data,
                sections(
                        ItemChecklistBackupContributor.checklistsSection(checklistEntries),
                        ItemChecklistBackupContributor.checklistItemsSection(checklistItemEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(2, count);

        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(1, checklists.size());
        assertEquals("Moving home", checklists.get(0).title);
        assertNotNull(checklists.get(0).createdDateTime);
        assertNotNull(checklists.get(0).updatedDateTime);

        List<ItemChecklistItem> checklistItems = mChecklistDb.itemChecklistDao().findAllItemChecklistItems();
        assertEquals(2, checklistItems.size());

        // Verify one checked and one unchecked
        ItemChecklistItem uncheckedItem = checklistItems.stream()
                .filter(ci -> ci.checkedDateTime == null)
                .findFirst()
                .orElse(null);
        assertNotNull(uncheckedItem);
        assertNotNull(uncheckedItem.itemChecklistId);
        assertNotNull(uncheckedItem.itemId);

        ItemChecklistItem checkedItem = checklistItems.stream()
                .filter(ci -> ci.checkedDateTime != null)
                .findFirst()
                .orElse(null);
        assertNotNull(checkedItem);
        assertNotNull(checkedItem.checkedDateTime);
        assertNotNull(checkedItem.itemChecklistId);
        assertNotNull(checkedItem.itemId);

        // Verify foreign keys were remapped to the imported rows' new ids
        List<ItemState> importedItems = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(2, importedItems.size());
        Long importedItemId1 = importedItems.stream()
                .filter(is -> "Import Item 1".equals(is.getItem().name))
                .findFirst().map(ItemState::getItemId).orElse(null);
        Long importedItemId2 = importedItems.stream()
                .filter(is -> "Import Item 2".equals(is.getItem().name))
                .findFirst().map(ItemState::getItemId).orElse(null);
        assertNotNull(importedItemId1);
        assertNotNull(importedItemId2);
        Long importedChecklistId = checklists.get(0).id;
        for (ItemChecklistItem ci : checklistItems) {
            assertEquals(importedChecklistId, ci.itemChecklistId);
            assertTrue(importedItemId1.equals(ci.itemId) || importedItemId2.equals(ci.itemId));
        }
        assertEquals(importedItemId1, uncheckedItem.itemId);
        assertEquals(importedItemId2, checkedItem.itemId);

        // Verify all items belong to the same checklist
        assertEquals(1L, checklistItems.stream()
                .map(ci -> ci.itemChecklistId)
                .distinct()
                .count());

        // Verify date preservation
        assertEquals(now.getTime(), checklists.get(0).createdDateTime.getTime());
        assertEquals(now.getTime() + 1000, checklists.get(0).updatedDateTime.getTime());

        zipFile.delete();
    }

    @Test
    public void importSkipsOrphanItemChecklistItems() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();

        // Add items for valid references
        Item item = new Item();
        item.id = 1L;
        item.name = "Valid Item";
        item.amount = 1;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        List<ItemChecklistItem> checklistItemEntries = new ArrayList<>();
        // Orphan checklist item with non-existent checklist
        ItemChecklistItem orphanChecklistItem = new ItemChecklistItem();
        orphanChecklistItem.id = 1L;
        orphanChecklistItem.itemChecklistId = 999L; // non-existent checklist
        orphanChecklistItem.itemId = 1L;
        orphanChecklistItem.createdDateTime = now;
        checklistItemEntries.add(orphanChecklistItem);

        // Orphan checklist item with non-existent item
        ItemChecklistItem orphanItem = new ItemChecklistItem();
        orphanItem.id = 2L;
        orphanItem.itemChecklistId = 1L; // this checklist doesn't exist in backup
        orphanItem.itemId = 888L; // non-existent item
        orphanItem.createdDateTime = now;
        checklistItemEntries.add(orphanItem);

        File zipFile = createBackupZip(data,
                sections(ItemChecklistBackupContributor.checklistItemsSection(checklistItemEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count); // only the item should be imported

        // No checklists should be imported since none were in the backup
        assertTrue(mChecklistDb.itemChecklistDao().findAllItemChecklists().isEmpty());
        // No checklist items should be imported since their checklist doesn't exist
        assertTrue(mChecklistDb.itemChecklistDao().findAllItemChecklistItems().isEmpty());

        zipFile.delete();
    }

    @Test
    public void exportChecklistWithZeroItems() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Zero Checklist Item", now);
        item.amount = 2;
        TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        ItemChecklist checklist = TestSeeds.itemChecklist("Empty checklist", now);
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);

        File zipFile = new ExportCmd(mProvider).execute().blockingGet();
        JSONObject json = extractJsonFromZip(zipFile);

        assertSectionSize(json, "items", 1);
        JSONArray checklistsJson = json.getJSONArray("itemChecklists");
        assertEquals(1, checklistsJson.length());
        assertEquals("Empty checklist", checklistsJson.getJSONObject(0).getString("title"));
        assertFalse(checklistsJson.getJSONObject(0).isNull("createdDateTime"));
        assertFalse(checklistsJson.getJSONObject(0).isNull("updatedDateTime"));
        assertSectionSize(json, "itemChecklistItems", 0);

        zipFile.delete();
    }

    @Test
    public void importChecklistWithZeroItems() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Zero Checklist Item";
        item.amount = 2;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        List<ItemChecklist> checklistEntries = new ArrayList<>();
        ItemChecklist checklist = new ItemChecklist();
        checklist.id = 1L;
        checklist.title = "Empty checklist";
        checklist.createdDateTime = now;
        checklist.updatedDateTime = new Date(now.getTime() + 1000);
        checklistEntries.add(checklist);

        File zipFile = createBackupZip(data,
                sections(ItemChecklistBackupContributor.checklistsSection(checklistEntries)));

        int count = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count);

        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(1, checklists.size());
        assertEquals("Empty checklist", checklists.get(0).title);
        assertEquals(now.getTime(), checklists.get(0).createdDateTime.getTime());
        assertEquals(now.getTime() + 1000, checklists.get(0).updatedDateTime.getTime());
        assertTrue(mChecklistDb.itemChecklistDao().findAllItemChecklistItems().isEmpty());

        zipFile.delete();
    }

    @Test
    public void importSameBackupTwiceWithChecklists() throws Exception {
        Date now = new Date();

        BackupData data = new BackupData();
        Item item = new Item();
        item.id = 1L;
        item.name = "Checklist Duplicate Item";
        item.amount = 1;
        item.createdDateTime = now;
        item.updatedDateTime = now;
        data.items.add(item);

        List<ItemChecklist> checklistEntries = new ArrayList<>();
        ItemChecklist checklist = new ItemChecklist();
        checklist.id = 1L;
        checklist.title = "Duplicate checklist";
        checklist.createdDateTime = now;
        checklist.updatedDateTime = now;
        checklistEntries.add(checklist);

        List<ItemChecklistItem> checklistItemEntries = new ArrayList<>();
        ItemChecklistItem checklistItem = new ItemChecklistItem();
        checklistItem.id = 1L;
        checklistItem.itemChecklistId = 1L;
        checklistItem.itemId = 1L;
        checklistItem.createdDateTime = now;
        checklistItem.checkedDateTime = null;
        checklistItemEntries.add(checklistItem);

        File zipFile = createBackupZip(data,
                sections(
                        ItemChecklistBackupContributor.checklistsSection(checklistEntries),
                        ItemChecklistBackupContributor.checklistItemsSection(checklistItemEntries)));

        new ImportCmd(mProvider).execute(zipFile).blockingGet();
        Long firstPassItemId = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null).get(0).getItemId();
        Long firstPassChecklistId = mChecklistDb.itemChecklistDao().findAllItemChecklists().get(0).id;

        int count2 = new ImportCmd(mProvider).execute(zipFile).blockingGet();

        assertEquals(1, count2);
        List<ItemState> items = mAppDb.itemDao().findItemStateWithLimit(Integer.MAX_VALUE, null);
        assertEquals(2, items.size());
        Long secondPassItemId = null;
        for (ItemState itemState : items) {
            if (!itemState.getItemId().equals(firstPassItemId)) {
                secondPassItemId = itemState.getItemId();
            }
        }
        assertNotNull(secondPassItemId);

        List<ItemChecklist> checklists = mChecklistDb.itemChecklistDao().findAllItemChecklists();
        assertEquals(2, checklists.size());
        Long secondPassChecklistId = null;
        for (ItemChecklist imported : checklists) {
            if (!imported.id.equals(firstPassChecklistId)) {
                secondPassChecklistId = imported.id;
            }
        }
        assertNotNull(secondPassChecklistId);
        assertEquals(2, checklists.stream().map(c -> c.id).distinct().count());

        List<ItemChecklistItem> checklistItems = mChecklistDb.itemChecklistDao().findAllItemChecklistItems();
        assertEquals(2, checklistItems.size());
        ItemChecklistItem firstPassItem = null;
        ItemChecklistItem secondPassItem = null;
        for (ItemChecklistItem ci : checklistItems) {
            if (firstPassChecklistId.equals(ci.itemChecklistId)) {
                firstPassItem = ci;
            } else if (secondPassChecklistId.equals(ci.itemChecklistId)) {
                secondPassItem = ci;
            }
        }
        assertNotNull(firstPassItem);
        assertNotNull(secondPassItem);
        assertEquals(firstPassItemId, firstPassItem.itemId);
        assertEquals(secondPassItemId, secondPassItem.itemId);
        assertEquals(2, checklistItems.stream().map(ci -> ci.itemId).distinct().count());

        zipFile.delete();
    }

    private static void assertSectionSize(JSONObject json, String key, int expected) {
        JSONArray arr = json.optJSONArray(key);
        assertEquals("section " + key, expected, arr == null ? 0 : arr.length());
    }

    /**
     * Merges the given module sections (one JSONObject per section, each
     * carrying its contributor-owned top-level keys) into one section bundle
     * for {@link #createBackupZip(BackupData, JSONObject, Map)}.
     */
    private static JSONObject sections(JSONObject... moduleSections) throws Exception {
        JSONObject bundle = new JSONObject();
        ModuleExport.ofSections(moduleSections).mergeInto(bundle);
        return bundle;
    }

    private File createBackupZip(BackupData data, JSONObject sectionBundle) throws Exception {
        return createBackupZip(data, sectionBundle, null);
    }

    private File createBackupZip(BackupData data) throws Exception {
        return createBackupZip(data, new JSONObject(), null);
    }

    private File createBackupZip(BackupData data, JSONObject sectionBundle, Map<String, byte[]> extraFiles) throws Exception {
        File zipFile = new File(mTempZipDir, "test_backup_" + System.currentTimeMillis() + ".zip");
        FileOutputStream fos = new FileOutputStream(zipFile);
        ZipOutputStream zos = new ZipOutputStream(fos);
        try {
            JSONObject json = data.toJson();
            // same merge path production uses (duplicate keys abort)
            ModuleExport.ofSections(sectionBundle).mergeInto(json);
            ZipEntry jsonEntry = new ZipEntry("backup.json");
            zos.putNextEntry(jsonEntry);
            byte[] jsonBytes = json.toString().getBytes(StandardCharsets.UTF_8);
            zos.write(jsonBytes);
            zos.closeEntry();
            if (extraFiles != null) {
                for (Map.Entry<String, byte[]> entry : extraFiles.entrySet()) {
                    ZipEntry fileEntry = new ZipEntry(entry.getKey());
                    zos.putNextEntry(fileEntry);
                    zos.write(entry.getValue());
                    zos.closeEntry();
                }
            }
        } finally {
            zos.close();
            fos.close();
        }
        return zipFile;
    }

    private File createBackupZip(BackupData data, Map<String, byte[]> extraFiles) throws Exception {
        return createBackupZip(data, new JSONObject(), extraFiles);
    }

    private JSONObject extractJsonFromZip(File zipFile) throws Exception {
        FileInputStream fis = new FileInputStream(zipFile);
        ZipInputStream zis = new ZipInputStream(fis);
        ZipEntry entry;
        while ((entry = zis.getNextEntry()) != null) {
            if ("backup.json".equals(entry.getName())) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(zis, "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                zis.closeEntry();
                zis.close();
                return new JSONObject(sb.toString());
            }
            zis.closeEntry();
        }
        zis.close();
        fis.close();
        throw new Exception("backup.json not found in zip");
    }

    private Set<String> getZipEntryNames(File zipFile) throws Exception {
        Set<String> entries = new HashSet<>();
        FileInputStream fis = new FileInputStream(zipFile);
        ZipInputStream zis = new ZipInputStream(fis);
        ZipEntry entry;
        while ((entry = zis.getNextEntry()) != null) {
            entries.add(entry.getName());
            zis.closeEntry();
        }
        zis.close();
        fis.close();
        return entries;
    }

    private byte[] readBytes(File file) throws Exception {
        FileInputStream fis = new FileInputStream(file);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            while ((read = fis.read(chunk, 0, 4096)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toByteArray();
        } finally {
            fis.close();
        }
    }

    private void writeBytes(File file, byte[] data) throws Exception {
        FileOutputStream fos = new FileOutputStream(file);
        try {
            fos.write(data);
        } finally {
            fos.close();
        }
    }

    private void assertRestoredFileMatches(byte[] expectedPayload, File restoredFile) throws Exception {
        assertTrue("Restored file not found: " + restoredFile.getAbsolutePath(), restoredFile.exists());
        assertArrayEquals("Restored file content mismatch: " + restoredFile.getAbsolutePath(),
                expectedPayload, readBytes(restoredFile));
    }

    private void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        file.delete();
    }

    // no-op cleanUp() file helpers: the real helpers fire an async cleanup from
    // their constructor that can outlive the test, so skip it entirely during tests
    private static class NoOpCleanUpItemFileHelper extends ItemFileHelper {
        public NoOpCleanUpItemFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private static class NoOpCleanUpItemMaintenanceFileHelper extends ItemMaintenanceFileHelper {
        public NoOpCleanUpItemMaintenanceFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private static class NoOpCleanUpItemUsageFileHelper extends ItemUsageFileHelper {
        public NoOpCleanUpItemUsageFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private static class NoOpCleanUpItemPurchaseFileHelper extends ItemPurchaseFileHelper {
        public NoOpCleanUpItemPurchaseFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private static class NoOpCleanUpItemLendingFileHelper extends ItemLendingFileHelper {
        public NoOpCleanUpItemLendingFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private class TestBackupProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, this::getExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            // eager contributor registry (mirrors BaseProviderModule) + the
            // REAL module backup contributors, so every import/export in this
            // suite exercises the production contributor contract
            providerRegistry.register(ModuleContributorRegistry.class, ModuleContributorRegistry::new);
            providerRegistry.register(ItemDao.class, this::getItemDao);
            providerRegistry.register(ItemLocationDao.class, this::getItemLocationDao);
            providerRegistry.register(ItemMaintenanceDao.class, this::getItemMaintenanceDao);
            providerRegistry.register(ItemUsageDao.class, this::getItemUsageDao);
            providerRegistry.register(ItemReminderDao.class, this::getItemReminderDao);
            providerRegistry.register(ItemChangeNotifier.class, this::getItemChangeNotifier);
            providerRegistry.register(ItemMaintenanceChangeNotifier.class, this::getItemMaintenanceChangeNotifier);
            providerRegistry.register(ItemUsageChangeNotifier.class, this::getItemUsageChangeNotifier);
            providerRegistry.register(ItemReminderChangeNotifier.class, this::getItemReminderChangeNotifier);
            providerRegistry.register(ItemPurchaseDao.class, this::getItemPurchaseDao);
            providerRegistry.register(ItemPurchaseChangeNotifier.class, this::getItemPurchaseChangeNotifier);
            providerRegistry.register(WorkManager.class, this::getWorkManager);
            providerRegistry.register(ItemChecklistDao.class, this::getItemChecklistDao);
            providerRegistry.register(ItemChecklistChangeNotifier.class, this::getItemChecklistChangeNotifier);
            providerRegistry.register(ItemLendingDao.class, this::getItemLendingDao);
            providerRegistry.register(ItemLendingChangeNotifier.class, this::getItemLendingChangeNotifier);
            providerRegistry.registerLazy(FileHelper.class, () -> new FileHelper(provider));
            providerRegistry.registerLazy(ItemFileHelper.class, () -> new NoOpCleanUpItemFileHelper(provider));
            providerRegistry.registerLazy(ItemMaintenanceFileHelper.class, () -> new NoOpCleanUpItemMaintenanceFileHelper(provider));
            providerRegistry.registerLazy(ItemUsageFileHelper.class, () -> new NoOpCleanUpItemUsageFileHelper(provider));
            providerRegistry.registerLazy(ItemPurchaseFileHelper.class, () -> new NoOpCleanUpItemPurchaseFileHelper(provider));
            providerRegistry.registerLazy(ItemLendingFileHelper.class, () -> new NoOpCleanUpItemLendingFileHelper(provider));
            providerRegistry.registerLazy(ExportService.class, () -> new ExportService(provider));
            ModuleContributorRegistry contributorRegistry = provider.get(ModuleContributorRegistry.class);
            contributorRegistry.register(new ItemUsageBackupContributor(provider));
            contributorRegistry.register(new ItemPurchaseBackupContributor(provider));
            contributorRegistry.register(new ItemMaintenanceBackupContributor(provider));
            contributorRegistry.register(new ItemReminderBackupContributor(provider));
            contributorRegistry.register(new ItemChecklistBackupContributor(provider));
            contributorRegistry.register(new ItemLendingBackupContributor(provider));
        }

        private ExecutorService getExecutorService() {
            // thread pool to be used throughout this app lifecycle
            WeightedThreadPool weightedThreadPool = new WeightedThreadPool();
            weightedThreadPool.setMaxWeight(5);
            return weightedThreadPool;
        }

        private ItemDao getItemDao() {
            return mAppDb.itemDao();
        }

        private ItemLocationDao getItemLocationDao() {
            return mAppDb.itemLocationDao();
        }

        private ItemMaintenanceDao getItemMaintenanceDao() {
            return mMaintenanceDb.itemMaintenanceDao();
        }

        private ItemUsageDao getItemUsageDao() {
            return mUsageDb.itemUsageDao();
        }

        private ItemReminderDao getItemReminderDao() {
            return mReminderDb.itemReminderDao();
        }

        private ItemChangeNotifier getItemChangeNotifier() {
            return new ItemChangeNotifier();
        }

        private ItemMaintenanceChangeNotifier getItemMaintenanceChangeNotifier() {
            return new ItemMaintenanceChangeNotifier();
        }

        private ItemUsageChangeNotifier getItemUsageChangeNotifier() {
            return new ItemUsageChangeNotifier();
        }

        private ItemReminderChangeNotifier getItemReminderChangeNotifier() {
            return new ItemReminderChangeNotifier();
        }

        private ItemPurchaseDao getItemPurchaseDao() {
            return mPurchaseDb.itemPurchaseDao();
        }

        private ItemPurchaseChangeNotifier getItemPurchaseChangeNotifier() {
            return new ItemPurchaseChangeNotifier();
        }

        private WorkManager getWorkManager() {
            return WorkManager.getInstance(mContext);
        }

        private ItemChecklistDao getItemChecklistDao() {
            return mChecklistDb.itemChecklistDao();
        }

        private ItemChecklistChangeNotifier getItemChecklistChangeNotifier() {
            return new ItemChecklistChangeNotifier();
        }

        private ItemLendingDao getItemLendingDao() {
            return mLendingDb.itemLendingDao();
        }

        private ItemLendingChangeNotifier getItemLendingChangeNotifier() {
            return new ItemLendingChangeNotifier();
        }
    }
}
