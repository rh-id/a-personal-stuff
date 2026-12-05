package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.math.BigDecimal;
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

import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.service.ExportService;
import m.co.rh.id.a_personal_stuff.app.testutil.TestSeeds;
import m.co.rh.id.a_personal_stuff.base.contributor.ModuleContributorRegistry;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.provider.FileHelper;
import m.co.rh.id.a_personal_stuff.base.provider.component.ItemFileHelper;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_checklist.dao.ItemChecklistDao;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklist;
import m.co.rh.id.a_personal_stuff.item_checklist.entity.ItemChecklistItem;
import m.co.rh.id.a_personal_stuff.item_checklist.model.ItemChecklistState;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.component.ItemChecklistSpreadsheetContributor;
import m.co.rh.id.a_personal_stuff.item_checklist.room.ItemChecklistDatabase;
import m.co.rh.id.a_personal_stuff.item_maintenance.dao.ItemMaintenanceDao;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenance;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenanceImage;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.component.ItemMaintenanceSpreadsheetContributor;
import m.co.rh.id.a_personal_stuff.item_maintenance.room.ItemMaintenanceDatabase;
import m.co.rh.id.a_personal_stuff.item_purchase.dao.ItemPurchaseDao;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchase;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchaseImage;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.component.ItemPurchaseSpreadsheetContributor;
import m.co.rh.id.a_personal_stuff.item_purchase.room.ItemPurchaseDatabase;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.component.ItemReminderSpreadsheetContributor;
import m.co.rh.id.a_personal_stuff.item_reminder.room.ItemReminderDatabase;
import m.co.rh.id.a_personal_stuff.item_usage.dao.ItemUsageDao;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsage;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsageImage;
import m.co.rh.id.a_personal_stuff.item_usage.provider.component.ItemUsageSpreadsheetContributor;
import m.co.rh.id.a_personal_stuff.item_usage.room.ItemUsageDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.apoi_spreadsheet.base.POISpreadsheetContext;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.ss.usermodel.Cell;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.ss.usermodel.CellType;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.ss.usermodel.DateUtil;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.ss.usermodel.Row;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.ss.usermodel.Sheet;
import m.co.rh.id.apoi_spreadsheet.org.apache.poi.xssf.usermodel.XSSFWorkbook;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

@RunWith(AndroidJUnit4.class)
public class ExportSpreadsheetCmdTest {
    private static final int EXPECTED_SHEET_COUNT = 7;
    private static final List<String> EXPECTED_SHEET_NAMES = Arrays.asList(
            "Items", "Usages", "Purchases", "Maintenances",
            "Reminders", "Checklists", "Checklist Items");

    private Context mContext;
    private AppDatabase mAppDb;
    private ItemMaintenanceDatabase mMaintenanceDb;
    private ItemUsageDatabase mUsageDb;
    private ItemReminderDatabase mReminderDb;
    private ItemPurchaseDatabase mPurchaseDb;
    private ItemChecklistDatabase mChecklistDb;
    private Provider mProvider;

    @Before
    public void setUp() {
        // POI needs java.nio.file (API 26+), same contract as the UI feature:
        // the XLSX export is runtime-guarded, so skip these tests on older devices.
        assumeTrue(ExportSpreadsheetCmd.isSupported());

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

        POISpreadsheetContext.getInstance().setAppContext(mContext);

        mProvider = Provider.createProvider(mContext, new TestExportSpreadsheetProviderModule());
    }

    @After
    public void tearDown() {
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
    }

    @Test
    public void exportEmptyDatabase() throws Exception {
        File xlsxFile = new ExportSpreadsheetCmd(mProvider).execute().blockingGet();
        try {
            assertNotNull(xlsxFile);
            assertTrue(xlsxFile.exists());
            assertTrue(xlsxFile.length() > 0);

            XSSFWorkbook workbook = openWorkbook(xlsxFile);
            try {
                assertEquals(EXPECTED_SHEET_COUNT, workbook.getNumberOfSheets());
                for (String sheetName : EXPECTED_SHEET_NAMES) {
                    Sheet sheet = workbook.getSheet(sheetName);
                    assertNotNull("Missing sheet: " + sheetName, sheet);
                    assertEquals("Sheet " + sheetName + " should only contain the header row",
                            1, sheet.getPhysicalNumberOfRows());
                }
            } finally {
                workbook.close();
            }
        } finally {
            xlsxFile.delete();
        }
    }

    @Test
    public void exportWithFullData() throws Exception {
        Date now = new Date();

        // location tree for the Location column: "Full Item" sits in the
        // child, "Full Item 2" stays unlocated
        ItemLocation kitchen = new ItemLocation();
        kitchen.name = "Kitchen";
        mAppDb.itemLocationDao().insertLocation(kitchen);
        ItemLocation fridge = new ItemLocation();
        fridge.name = "Fridge";
        fridge.parentLocationId = kitchen.id;
        mAppDb.itemLocationDao().insertLocation(fridge);

        Item item = TestSeeds.item("Full Item", now);
        item.amount = 3;
        item.minAmount = 5;
        item.price = new BigDecimal("29.99");
        item.description = "Complete test item";
        item.expiredDateTime = new Date(now.getTime() + 2592000000L);
        item.locationId = fridge.id;

        // TreeSet sorts the tags, so "another" is joined before "fulltest"
        TreeSet<ItemTag> itemTags = new TreeSet<>();
        itemTags.add(TestSeeds.itemTag("fulltest", now));
        itemTags.add(TestSeeds.itemTag("another", now));

        // Image metadata rows only (no actual files needed); img2 gets a later
        // timestamp because the export orders item images by created_date_time.
        ItemImage img1 = TestSeeds.itemImage("img1.jpg", now);
        ItemImage img2 = TestSeeds.itemImage("img2.jpg", now);
        img2.createdDateTime = new Date(now.getTime() + 1000);

        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, itemTags,
                new ArrayList<>(Arrays.asList(img1, img2)));

        // ItemChecklistItem has a unique index on (item_checklist_id, item_id),
        // so the checked checklist entry must reference a second item.
        Item item2 = TestSeeds.item("Full Item 2", now);
        // 300-char description drives the description column's auto-computed
        // width into its 100-char cap (see the width constants in ExportService).
        char[] longDescriptionChars = new char[300];
        Arrays.fill(longDescriptionChars, 'x');
        String longDescription = new String(longDescriptionChars);
        item2.description = longDescription;
        long itemId2 = TestSeeds.insertItemWithRelations(mAppDb, item2, null, null);

        ItemMaintenance maintenance = TestSeeds.itemMaintenance(itemId, "Oil change",
                new BigDecimal("50.00"), now);
        long maintenanceId = mMaintenanceDb.itemMaintenanceDao().insert(maintenance);

        ItemMaintenanceImage maintenanceImage = new ItemMaintenanceImage();
        maintenanceImage.itemMaintenanceId = maintenanceId;
        maintenanceImage.fileName = "mimg1.jpg";
        maintenanceImage.createdDateTime = now;
        mMaintenanceDb.itemMaintenanceDao().insert(maintenanceImage);

        ItemUsage usage = TestSeeds.itemUsage(itemId, "Used for project", now);
        long usageId = mUsageDb.itemUsageDao().insert(usage);

        ItemUsageImage usageImage = new ItemUsageImage();
        usageImage.itemUsageId = usageId;
        usageImage.fileName = "uimg1.jpg";
        usageImage.createdDateTime = now;
        mUsageDb.itemUsageDao().insert(usageImage);

        ItemPurchase purchase = TestSeeds.itemPurchase(itemId, new BigDecimal("12.50"), now, now);
        purchase.description = "Bought 3 units";
        purchase.amount = 3;
        long purchaseId = mPurchaseDb.itemPurchaseDao().insert(purchase);

        ItemPurchaseImage purchaseImage = new ItemPurchaseImage();
        purchaseImage.itemPurchaseId = purchaseId;
        purchaseImage.fileName = "pimg1.jpg";
        purchaseImage.createdDateTime = now;
        mPurchaseDb.itemPurchaseDao().insert(purchaseImage);

        ItemReminder reminder = TestSeeds.itemReminder(itemId, "task-123",
                "Check item status", new Date(now.getTime() + 86400000), now);
        mReminderDb.itemReminderDao().insertItemReminder(reminder);

        ItemChecklist checklist = TestSeeds.itemChecklist("Test Checklist", now);
        checklist.description = "Test description";
        ItemChecklistState checklistState = new ItemChecklistState();
        checklistState.updateItemChecklist(checklist);
        mChecklistDb.itemChecklistDao().insertItemChecklist(checklistState);
        long checklistId = checklistState.getChecklistId();

        ItemChecklistItem uncheckedChecklistItem =
                TestSeeds.itemChecklistItem(checklistId, itemId, null, now);
        // insertItemChecklistItems uses OnConflictStrategy.IGNORE and reports -1
        // per dropped row: fail fast at the seed site instead of surfacing the
        // collision later as a missing export row.
        List<Long> insertedUncheckedIds = mChecklistDb.itemChecklistDao()
                .insertItemChecklistItems(Collections.singletonList(uncheckedChecklistItem));
        assertTrue("checklist item seed was silently dropped",
                insertedUncheckedIds.get(0) != -1L);

        ItemChecklistItem checkedChecklistItem =
                TestSeeds.itemChecklistItem(checklistId, itemId2, now, now);
        List<Long> insertedCheckedIds = mChecklistDb.itemChecklistDao()
                .insertItemChecklistItems(Collections.singletonList(checkedChecklistItem));
        assertTrue("checklist item seed was silently dropped",
                insertedCheckedIds.get(0) != -1L);

        File xlsxFile = new ExportSpreadsheetCmd(mProvider).execute().blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxFile);
            try {
                assertEquals(EXPECTED_SHEET_COUNT, workbook.getNumberOfSheets());

                Sheet itemsSheet = workbook.getSheet("Items");
                assertNotNull(itemsSheet);
                assertEquals(3, itemsSheet.getPhysicalNumberOfRows());
                assertEquals(13, itemsSheet.getRow(0).getPhysicalNumberOfCells());
                // the new Min Amount column sits right after Amount, mirroring
                // the item detail form's field order
                assertEquals(mContext.getString(R.string.form_min_amount),
                        itemsSheet.getRow(0).getCell(3).getStringCellValue());
                // the Location column sits after Images (12th data column);
                // when archived rows are excluded it is the LAST column
                assertEquals(mContext.getString(R.string.header_locations),
                        itemsSheet.getRow(0).getCell(12).getStringCellValue());
                // Item rows are ordered by the export's expired_date_time DESC sort
                // (NULLs last), not insertion order: "Full Item" (future expiry) is
                // row 1, tagless "Full Item 2" (null expiry) is row 2.
                Row itemRow = itemsSheet.getRow(1);
                assertNotNull(itemRow);
                // fresh in-memory DB, so the first inserted item has id 1; pin
                // the TEXT-ID writer contract on it
                assertEquals(CellType.STRING, itemRow.getCell(0).getCellType());
                assertEquals("1", itemRow.getCell(0).getStringCellValue());
                assertEquals("Full Item", itemRow.getCell(1).getStringCellValue());
                assertEquals(3, itemRow.getCell(2).getNumericCellValue(), 0);
                assertEquals(5, itemRow.getCell(3).getNumericCellValue(), 0);
                assertEquals(29.99, itemRow.getCell(4).getNumericCellValue(), 0.001);
                assertTrue(!isCellBlank(itemRow.getCell(7)));
                assertTrue(!isCellBlank(itemRow.getCell(8)));
                // expiredDateTime (cell 7) round-trips the Excel date serial:
                // Room stores the Date as epoch millis, the serial is a double,
                // so a 1s tolerance covers the conversion precision.
                Date expectedExpiry = item.expiredDateTime;
                Date actualExpiry = DateUtil.getJavaDate(itemRow.getCell(7).getNumericCellValue());
                assertTrue(Math.abs(actualExpiry.getTime() - expectedExpiry.getTime()) <= 1000);
                assertEquals("another, fulltest", itemRow.getCell(10).getStringCellValue());
                assertEquals("img1.jpg, img2.jpg", itemRow.getCell(11).getStringCellValue());
                // "Full Item" sits in the child location: the breadcrumb joins
                // root → leaf with the shared " > " separator
                assertEquals("Kitchen > Fridge", itemRow.getCell(12).getStringCellValue());
                assertEquals("Full Item 2", itemsSheet.getRow(2).getCell(1).getStringCellValue());
                assertTrue(isCellBlank(itemsSheet.getRow(2).getCell(3)));
                assertTrue(isCellBlank(itemsSheet.getRow(2).getCell(10)));
                assertTrue(isCellBlank(itemsSheet.getRow(2).getCell(11)));
                assertTrue(isCellBlank(itemsSheet.getRow(2).getCell(12)));

                // Column widths are auto-computed from content length
                // (POI width unit is 1/256 of a character width):
                // - the 300-char description caps the description column at
                //   MAX_CHARS (100) and still reads back intact
                assertEquals(longDescription,
                        itemsSheet.getRow(2).getCell(5).getStringCellValue());
                assertEquals(100 * 256, itemsSheet.getColumnWidth(5));
                // - the name column fits its longest content ("Full Item 2")
                assertTrue(itemsSheet.getColumnWidth(1) >= ("Full Item 2".length() + 2) * 256);
                // - single-char TEXT ids get the 10-char width floor
                assertTrue(itemsSheet.getColumnWidth(0)
                        >= Math.min(Math.max("1".length() + 2, 10), 100) * 256);
                // - the joined tags column fits its longest content
                assertTrue(itemsSheet.getColumnWidth(10)
                        >= ("another, fulltest".length() + 2) * 256);

                Sheet usagesSheet = workbook.getSheet("Usages");
                assertNotNull(usagesSheet);
                assertEquals(2, usagesSheet.getPhysicalNumberOfRows());
                assertEquals(8, usagesSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Full Item", usagesSheet.getRow(1).getCell(2).getStringCellValue());
                assertEquals("uimg1.jpg", usagesSheet.getRow(1).getCell(7).getStringCellValue());

                Sheet purchasesSheet = workbook.getSheet("Purchases");
                assertNotNull(purchasesSheet);
                assertEquals(2, purchasesSheet.getPhysicalNumberOfRows());
                assertEquals(9, purchasesSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Full Item", purchasesSheet.getRow(1).getCell(2).getStringCellValue());
                // cost column (id, itemId, itemName, description, amount, cost, ...)
                assertEquals(12.50,
                        purchasesSheet.getRow(1).getCell(5).getNumericCellValue(), 0.001);
                assertEquals("pimg1.jpg", purchasesSheet.getRow(1).getCell(8).getStringCellValue());

                Sheet maintenancesSheet = workbook.getSheet("Maintenances");
                assertNotNull(maintenancesSheet);
                assertEquals(2, maintenancesSheet.getPhysicalNumberOfRows());
                assertEquals(8, maintenancesSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Full Item", maintenancesSheet.getRow(1).getCell(2).getStringCellValue());
                assertEquals("mimg1.jpg", maintenancesSheet.getRow(1).getCell(7).getStringCellValue());

                Sheet remindersSheet = workbook.getSheet("Reminders");
                assertNotNull(remindersSheet);
                assertEquals(2, remindersSheet.getPhysicalNumberOfRows());
                assertEquals(6, remindersSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Full Item", remindersSheet.getRow(1).getCell(2).getStringCellValue());
                // message column (id, itemId, itemName, message, ...)
                assertEquals("Check item status",
                        remindersSheet.getRow(1).getCell(3).getStringCellValue());

                Sheet checklistsSheet = workbook.getSheet("Checklists");
                assertNotNull(checklistsSheet);
                assertEquals(2, checklistsSheet.getPhysicalNumberOfRows());
                assertEquals(5, checklistsSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Test Checklist", checklistsSheet.getRow(1).getCell(1).getStringCellValue());

                Sheet checklistItemsSheet = workbook.getSheet("Checklist Items");
                assertNotNull(checklistItemsSheet);
                assertEquals(3, checklistItemsSheet.getPhysicalNumberOfRows());
                assertEquals(7, checklistItemsSheet.getRow(0).getPhysicalNumberOfCells());
                Row checklistItemRow1 = checklistItemsSheet.getRow(1);
                Row checklistItemRow2 = checklistItemsSheet.getRow(2);
                assertNotNull(checklistItemRow1);
                assertNotNull(checklistItemRow2);
                // ID columns (id at 0, checklistId at 1) are TEXT cells; rows are
                // written keyset id ASC, so row 1 = id 1 (unchecked, first insert)
                // and row 2 = id 2 (checked) — see the classification loop below.
                assertEquals(CellType.STRING, checklistItemRow1.getCell(0).getCellType());
                assertEquals("1", checklistItemRow1.getCell(0).getStringCellValue());
                assertEquals(CellType.STRING, checklistItemRow1.getCell(1).getCellType());
                assertEquals(CellType.STRING, checklistItemRow2.getCell(0).getCellType());
                assertEquals("2", checklistItemRow2.getCell(0).getStringCellValue());
                assertEquals(CellType.STRING, checklistItemRow2.getCell(1).getCellType());
                // Checklist item rows are written in keyset id ASC order (the
                // unchecked row was inserted first); classification is still
                // done via checked_date_time (cell 5) as a belt-and-braces guard.
                int checkedRows = 0;
                int uncheckedRows = 0;
                for (Row row : Arrays.asList(checklistItemRow1, checklistItemRow2)) {
                    assertEquals("Test Checklist", row.getCell(2).getStringCellValue());
                    if (isCellBlank(row.getCell(5))) {
                        uncheckedRows++;
                        assertEquals("Full Item", row.getCell(4).getStringCellValue());
                    } else {
                        checkedRows++;
                        assertEquals("Full Item 2", row.getCell(4).getStringCellValue());
                    }
                }
                assertEquals(1, checkedRows);
                assertEquals(1, uncheckedRows);
            } finally {
                workbook.close();
            }
        } finally {
            xlsxFile.delete();
        }
    }

    @Test
    public void exportWithNullValues() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Null Values Item", now);

        // An image row with a null file name must be skipped so the Images
        // cell exports as blank instead of a stray separator.
        ItemImage nullImage = TestSeeds.itemImage(null, now);
        // 2^31 exceeds Integer.MAX_VALUE: the empty in-memory DB has no
        // conflict and Room honors the explicit PK, pinning the TEXT-ID
        // scientific-notation guard above the int range. The image row must
        // reference the same id (insertItem re-parents images to the inserted
        // item's id anyway).
        long largeId = 2147483648L;
        item.id = largeId;
        nullImage.itemId = largeId;
        TestSeeds.insertItemWithRelations(mAppDb, item, null,
                new ArrayList<>(Arrays.asList(nullImage)));

        File xlsxFile = new ExportSpreadsheetCmd(mProvider).execute().blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxFile);
            try {
                Sheet itemsSheet = workbook.getSheet("Items");
                assertNotNull(itemsSheet);
                assertEquals(2, itemsSheet.getPhysicalNumberOfRows());
                Row itemRow = itemsSheet.getRow(1);
                assertNotNull(itemRow);
                // the large id exports as TEXT, never scientific notation
                assertEquals(CellType.STRING, itemRow.getCell(0).getCellType());
                assertEquals("2147483648", itemRow.getCell(0).getStringCellValue());
                assertEquals("Null Values Item", itemRow.getCell(1).getStringCellValue());
                assertTrue(isCellBlank(itemRow.getCell(3)));
                assertTrue(isCellBlank(itemRow.getCell(4)));
                assertTrue(isCellBlank(itemRow.getCell(5)));
                assertTrue(isCellBlank(itemRow.getCell(6)));
                assertTrue(isCellBlank(itemRow.getCell(7)));
                assertTrue(isCellBlank(itemRow.getCell(11)));
                // unlocated item: the Location cell exports blank too
                assertTrue(isCellBlank(itemRow.getCell(12)));
            } finally {
                workbook.close();
            }
        } finally {
            xlsxFile.delete();
        }
    }

    @Test
    public void exportWithLargeUsageCount() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Bulk Item", now);
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        for (int i = 1; i <= 150; i++) {
            mUsageDb.itemUsageDao().insert(TestSeeds.itemUsage(itemId, "Usage " + i, now));
        }

        File xlsxFile = new ExportSpreadsheetCmd(mProvider).execute().blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxFile);
            try {
                Sheet usagesSheet = workbook.getSheet("Usages");
                assertNotNull(usagesSheet);
                // 150 data rows + header; exercises the SXSSF 100-row window flush
                assertEquals(151, usagesSheet.getPhysicalNumberOfRows());
                // Usages column order: id, itemId, itemName, description, ...
                // Rows are written in keyset id ASC order; the order-insensitive
                // set assertion guards against duplication or loss within the
                // single-page write (page boundaries are covered by
                // exportWithMultiPageUsages).
                Set<String> descriptions = new HashSet<>();
                for (int i = 1; i <= 150; i++) {
                    descriptions.add(usagesSheet.getRow(i).getCell(3).getStringCellValue());
                }
                assertEquals(150, descriptions.size());
                assertTrue(descriptions.contains("Usage 1"));
                assertTrue(descriptions.contains("Usage 150"));
                // no usage images were seeded, so the Images column stays blank
                assertTrue(isCellBlank(usagesSheet.getRow(1).getCell(7)));
                // the description column fits the longest content ("Usage 150");
                // the all-blank Images column falls back to the 10-char width
                // floor unless a localized header is longer (derived from the
                // resource so the assertion tracks the device locale)
                assertTrue(usagesSheet.getColumnWidth(3) >= ("Usage 150".length() + 2) * 256);
                int imagesHeaderChars = mContext.getString(R.string.header_images).length();
                assertEquals(Math.min(Math.max(imagesHeaderChars + 2, 10), 100) * 256,
                        usagesSheet.getColumnWidth(7));
            } finally {
                workbook.close();
            }
        } finally {
            xlsxFile.delete();
        }
    }

    @Test
    public void exportWithMultiPageUsages() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Bulk Item", now);
        long itemId = TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        // 1200 rows = 500 + 500 + 200 keyset pages: proves pages are stitched
        // together with no row lost or duplicated at the page boundaries.
        seedUsages(itemId, 1200);

        File xlsxFile = new ExportSpreadsheetCmd(mProvider).execute().blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxFile);
            try {
                Sheet usagesSheet = workbook.getSheet("Usages");
                assertNotNull(usagesSheet);
                // 1200 data rows + header across 3 keyset pages
                assertEquals(1201, usagesSheet.getPhysicalNumberOfRows());
                // Rows are written in keyset id ASC order (500/500/200); the
                // order-insensitive set assertion guards against row loss or
                // duplication at the page boundaries.
                Set<String> descriptions = new HashSet<>();
                for (int i = 1; i <= 1200; i++) {
                    descriptions.add(usagesSheet.getRow(i).getCell(3).getStringCellValue());
                }
                assertEquals(1200, descriptions.size());
                assertTrue(descriptions.contains("Usage 1"));
                assertTrue(descriptions.contains("Usage 1200"));
                // no usage images were seeded, so the Images column stays blank
                assertTrue(isCellBlank(usagesSheet.getRow(1).getCell(7)));
            } finally {
                workbook.close();
            }
        } finally {
            xlsxFile.delete();
        }
    }

    @Test
    public void archivedRowsExcludedByDefaultAndIncludedWithArchivedColumn() throws Exception {
        Date now = new Date();

        Item activeItem = TestSeeds.item("Active Item", now);
        activeItem.price = new BigDecimal("1.00");
        TestSeeds.insertItemWithRelations(mAppDb, activeItem, null, null);

        // distinct timestamps so the default composite order (expired DESC,
        // updated DESC, created DESC) puts the archived row FIRST (row 1)
        Item archivedItem = TestSeeds.item("Archived Item", now);
        archivedItem.price = new BigDecimal("2.00");
        archivedItem.createdDateTime = new Date(now.getTime() + 1000);
        archivedItem.updatedDateTime = new Date(now.getTime() + 1000);
        archivedItem.archived = true;
        long archivedItemId = TestSeeds.insertItemWithRelations(mAppDb, archivedItem, null, null);

        // a usage of the archived item: the module sheet's item-name join is
        // built from the UNFILTERED item list, so the name must resolve in
        // BOTH modes
        mUsageDb.itemUsageDao().insert(
                TestSeeds.itemUsage(archivedItemId, "used while archived", now));

        // include=false (also the execute() default): archived row is NOT
        // written into the Items sheet, no Archived column exists and the
        // Location column is the LAST one, but the Usages sheet still
        // resolves the archived item's name
        File xlsxDefault = new ExportSpreadsheetCmd(mProvider).execute(false).blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxDefault);
            try {
                Sheet itemsSheet = workbook.getSheet("Items");
                assertEquals(2, itemsSheet.getPhysicalNumberOfRows());
                assertEquals(13, itemsSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals("Active Item",
                        itemsSheet.getRow(1).getCell(1).getStringCellValue());
                assertEquals(mContext.getString(R.string.header_locations),
                        itemsSheet.getRow(0).getCell(12).getStringCellValue());

                Sheet usagesSheet = workbook.getSheet("Usages");
                assertEquals(2, usagesSheet.getPhysicalNumberOfRows());
                assertEquals("Archived Item",
                        usagesSheet.getRow(1).getCell(2).getStringCellValue());
            } finally {
                workbook.close();
            }
        } finally {
            xlsxDefault.delete();
        }

        // include=true: archived row IS written with the trailing Archived
        // column (header + per-row 1/0) appended AFTER Location, so
        // Archived stays LAST
        File xlsxIncluded = new ExportSpreadsheetCmd(mProvider).execute(true).blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxIncluded);
            try {
                Sheet itemsSheet = workbook.getSheet("Items");
                assertEquals(3, itemsSheet.getPhysicalNumberOfRows());
                assertEquals(14, itemsSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals(mContext.getString(R.string.header_locations),
                        itemsSheet.getRow(0).getCell(12).getStringCellValue());
                assertEquals(mContext.getString(R.string.header_archived),
                        itemsSheet.getRow(0).getCell(13).getStringCellValue());
                assertEquals("Archived Item",
                        itemsSheet.getRow(1).getCell(1).getStringCellValue());
                assertEquals(1, itemsSheet.getRow(1).getCell(13).getNumericCellValue(), 0);
                assertEquals("Active Item",
                        itemsSheet.getRow(2).getCell(1).getStringCellValue());
                assertEquals(0, itemsSheet.getRow(2).getCell(13).getNumericCellValue(), 0);
            } finally {
                workbook.close();
            }
        } finally {
            xlsxIncluded.delete();
        }
    }

    @Test
    public void locationColumnShowsBreadcrumbAndArchivedStaysLast() throws Exception {
        Date now = new Date();

        ItemLocation kitchen = new ItemLocation();
        kitchen.name = "Kitchen";
        mAppDb.itemLocationDao().insertLocation(kitchen);
        ItemLocation fridge = new ItemLocation();
        fridge.name = "Fridge";
        fridge.parentLocationId = kitchen.id;
        mAppDb.itemLocationDao().insertLocation(fridge);

        Item inChild = TestSeeds.item("Child Item", now);
        inChild.locationId = fridge.id;
        TestSeeds.insertItemWithRelations(mAppDb, inChild, null, null);

        Item inRoot = TestSeeds.item("Root Item", now);
        inRoot.locationId = kitchen.id;
        TestSeeds.insertItemWithRelations(mAppDb, inRoot, null, null);

        Item unlocated = TestSeeds.item("Unlocated Item", now);
        TestSeeds.insertItemWithRelations(mAppDb, unlocated, null, null);

        // dangling locationId (no matching item_location row): the path
        // lookup misses and the cell must export blank, not crash
        Item dangling = TestSeeds.item("Dangling Item", now);
        dangling.locationId = 7777777L;
        TestSeeds.insertItemWithRelations(mAppDb, dangling, null, null);

        Item archived = TestSeeds.item("Archived Item", now);
        archived.archived = true;
        TestSeeds.insertItemWithRelations(mAppDb, archived, null, null);

        // include=false: Location is the LAST column (no trailing Archived)
        File xlsxDefault = new ExportSpreadsheetCmd(mProvider).execute(false).blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxDefault);
            try {
                Sheet itemsSheet = workbook.getSheet("Items");
                assertEquals(13, itemsSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals(mContext.getString(R.string.header_locations),
                        itemsSheet.getRow(0).getCell(12).getStringCellValue());
                // rows order under the export's composite sort is not pinned
                // here (equal timestamps), so classify by the Name column
                Map<String, String> pathByName = new HashMap<>();
                for (int r = 1; r <= itemsSheet.getLastRowNum(); r++) {
                    Row row = itemsSheet.getRow(r);
                    pathByName.put(row.getCell(1).getStringCellValue(),
                            isCellBlank(row.getCell(12)) ? "" : row.getCell(12).getStringCellValue());
                }
                assertEquals("Kitchen > Fridge", pathByName.get("Child Item"));
                assertEquals("Kitchen", pathByName.get("Root Item"));
                assertEquals("", pathByName.get("Unlocated Item"));
                assertEquals("dangling locationId must export blank",
                        "", pathByName.get("Dangling Item"));
            } finally {
                workbook.close();
            }
        } finally {
            xlsxDefault.delete();
        }

        // include=true: the Archived column is appended AFTER Location, so
        // the Archived-last contract holds with the Location column present
        File xlsxIncluded = new ExportSpreadsheetCmd(mProvider).execute(true).blockingGet();
        try {
            XSSFWorkbook workbook = openWorkbook(xlsxIncluded);
            try {
                Sheet itemsSheet = workbook.getSheet("Items");
                assertEquals(14, itemsSheet.getRow(0).getPhysicalNumberOfCells());
                assertEquals(mContext.getString(R.string.header_locations),
                        itemsSheet.getRow(0).getCell(12).getStringCellValue());
                assertEquals(mContext.getString(R.string.header_archived),
                        itemsSheet.getRow(0).getCell(13).getStringCellValue());
                Map<String, String> pathByName = new HashMap<>();
                Map<String, Double> archivedFlagByName = new HashMap<>();
                for (int r = 1; r <= itemsSheet.getLastRowNum(); r++) {
                    Row row = itemsSheet.getRow(r);
                    pathByName.put(row.getCell(1).getStringCellValue(),
                            isCellBlank(row.getCell(12)) ? "" : row.getCell(12).getStringCellValue());
                    archivedFlagByName.put(row.getCell(1).getStringCellValue(),
                            isCellBlank(row.getCell(13)) ? null : row.getCell(13).getNumericCellValue());
                }
                assertEquals("Kitchen > Fridge", pathByName.get("Child Item"));
                assertEquals("Kitchen", pathByName.get("Root Item"));
                assertEquals(1.0, archivedFlagByName.get("Archived Item"), 0);
                assertEquals(0.0, archivedFlagByName.get("Child Item"), 0);
            } finally {
                workbook.close();
            }
        } finally {
            xlsxIncluded.delete();
        }
    }

    @Test
    public void exportProgressFlow() throws Exception {
        Date now = new Date();

        Item item = TestSeeds.item("Progress Item", now);
        TestSeeds.insertItemWithRelations(mAppDb, item, null, null);

        List<String> progress = Collections.synchronizedList(new ArrayList<>());
        ExportSpreadsheetCmd cmd = new ExportSpreadsheetCmd(mProvider);
        // Subscribe BEFORE execute(): PublishSubject delivers synchronously to
        // observers on the emitting (POI) thread, and blockingGet's FutureTask
        // completion provides the happens-before edge, so the list is fully
        // populated and visible once blockingGet returns.
        cmd.getProgressFlow().subscribe(progress::add);

        File xlsxFile = cmd.execute().blockingGet();
        try {
            String gathering = mContext.getString(R.string.export_progress_gathering);
            String writing = mContext.getString(R.string.export_spreadsheet_progress_writing);
            // gathering + 7 sheet messages + writing
            assertEquals(9, progress.size());
            assertEquals(gathering, progress.get(0));
            for (int i = 1; i <= 7; i++) {
                assertEquals(String.format(
                        mContext.getString(R.string.export_spreadsheet_progress_sheet), i, 7),
                        progress.get(i));
            }
            assertEquals(writing, progress.get(8));
        } finally {
            xlsxFile.delete();
        }
    }

    /**
     * Seeds {@code count} usages for one item, each described "Usage i" (unique
     * per i — the multi-page test's set assertions rely on that), and returns
     * the seeded rows in insertion order.
     */
    private List<ItemUsage> seedUsages(long itemId, int count) {
        Date now = new Date();
        List<ItemUsage> usages = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            ItemUsage usage = TestSeeds.itemUsage(itemId, "Usage " + i, now);
            mUsageDb.itemUsageDao().insert(usage);
            usages.add(usage);
        }
        return usages;
    }

    private XSSFWorkbook openWorkbook(File xlsxFile) throws Exception {
        FileInputStream fis = new FileInputStream(xlsxFile);
        try {
            return new XSSFWorkbook(fis);
        } finally {
            fis.close();
        }
    }

    private boolean isCellBlank(Cell cell) {
        if (cell == null) {
            return true;
        }
        CellType cellType = cell.getCellType();
        if (cellType == CellType.BLANK) {
            return true;
        }
        if (cellType == CellType.STRING) {
            return cell.getStringCellValue().isEmpty();
        }
        return false;
    }

    private static class NoOpCleanUpItemFileHelper extends ItemFileHelper {
        public NoOpCleanUpItemFileHelper(Provider provider) {
            super(provider);
        }

        @Override
        protected void cleanUp() {
        }
    }

    private class TestExportSpreadsheetProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, this::getExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ModuleContributorRegistry.class, ModuleContributorRegistry::new);
            providerRegistry.register(ItemDao.class, this::getItemDao);
            providerRegistry.register(ItemLocationDao.class, this::getItemLocationDao);
            providerRegistry.register(ItemMaintenanceDao.class, this::getItemMaintenanceDao);
            providerRegistry.register(ItemUsageDao.class, this::getItemUsageDao);
            providerRegistry.register(ItemReminderDao.class, this::getItemReminderDao);
            providerRegistry.register(ItemPurchaseDao.class, this::getItemPurchaseDao);
            providerRegistry.register(ItemChecklistDao.class, this::getItemChecklistDao);
            providerRegistry.registerLazy(FileHelper.class, () -> new FileHelper(provider));
            providerRegistry.registerLazy(ItemFileHelper.class, () -> new NoOpCleanUpItemFileHelper(provider));
            providerRegistry.registerLazy(ExportService.class, () -> new ExportService(provider));
            // real per-module sheet contributors over this test's DAOs
            ModuleContributorRegistry contributorRegistry = provider.get(ModuleContributorRegistry.class);
            contributorRegistry.register(new ItemUsageSpreadsheetContributor(provider));
            contributorRegistry.register(new ItemPurchaseSpreadsheetContributor(provider));
            contributorRegistry.register(new ItemMaintenanceSpreadsheetContributor(provider));
            contributorRegistry.register(new ItemReminderSpreadsheetContributor(provider));
            contributorRegistry.register(new ItemChecklistSpreadsheetContributor(provider));
        }

        private ExecutorService getExecutorService() {
            // runs every task inline on the calling thread (shared androidTest
            // fixture): ItemFileHelper's one-shot cleanUp() submits its first
            // task before the outer one, so the nested Future.get() calls
            // never block under it
            return new DirectExecutorService();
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

        private ItemPurchaseDao getItemPurchaseDao() {
            return mPurchaseDb.itemPurchaseDao();
        }

        private ItemChecklistDao getItemChecklistDao() {
            return mChecklistDb.itemChecklistDao();
        }
    }
}
