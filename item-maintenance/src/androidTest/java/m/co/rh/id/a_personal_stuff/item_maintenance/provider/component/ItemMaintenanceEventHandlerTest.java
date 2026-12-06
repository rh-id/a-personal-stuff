package m.co.rh.id.a_personal_stuff.item_maintenance.provider.component;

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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.test.AndroidTestUtils;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.item_maintenance.dao.ItemMaintenanceDao;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenance;
import m.co.rh.id.a_personal_stuff.item_maintenance.entity.ItemMaintenanceImage;
import m.co.rh.id.a_personal_stuff.item_maintenance.room.ItemMaintenanceDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

@RunWith(AndroidJUnit4.class)
public class ItemMaintenanceEventHandlerTest {

    private Context mContext;
    private ItemMaintenanceDatabase mDb;
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mNotifier;
    private Provider mProvider;
    private ItemMaintenanceEventHandler mHandler;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, ItemMaintenanceDatabase.class)
                .allowMainThreadQueries().build();
        mExecutorService = Executors.newSingleThreadExecutor();
        mNotifier = new ItemChangeNotifier();
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
        mHandler = new ItemMaintenanceEventHandler(mProvider);
    }

    @After
    public void tearDown() throws InterruptedException {
        if (mHandler != null) {
            mHandler.dispose(mContext);
        }
        if (mExecutorService != null) {
            mExecutorService.shutdown();
            if (!mExecutorService.awaitTermination(5, TimeUnit.SECONDS)) {
                mExecutorService.shutdownNow();
                if (!mExecutorService.awaitTermination(2, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "handler executor did not terminate; refusing to close DB while async work may be in flight");
                }
            }
        }
        if (mDb != null) {
            mDb.close();
        }
    }

    @Test
    public void deletedItemEventDeletesMaintenanceAndImageRows() throws Exception {
        long deletedItemId = 1L;
        long survivingItemId = 2L;
        Date now = new Date();

        ItemMaintenance deletedMaintenance = new ItemMaintenance();
        deletedMaintenance.itemId = deletedItemId;
        deletedMaintenance.description = "deleted maintenance";
        deletedMaintenance.cost = new BigDecimal("19.99");
        deletedMaintenance.maintenanceDateTime = now;
        deletedMaintenance.createdDateTime = now;
        long deletedMaintenanceId = mDb.itemMaintenanceDao().insert(deletedMaintenance);

        ItemMaintenanceImage deletedImage = new ItemMaintenanceImage();
        deletedImage.itemMaintenanceId = deletedMaintenanceId;
        deletedImage.fileName = "deleted_maintenance.jpg";
        deletedImage.createdDateTime = now;
        mDb.itemMaintenanceDao().insert(deletedImage);

        ItemMaintenance survivingMaintenance = new ItemMaintenance();
        survivingMaintenance.itemId = survivingItemId;
        survivingMaintenance.description = "surviving maintenance";
        survivingMaintenance.cost = new BigDecimal("14.99");
        survivingMaintenance.maintenanceDateTime = now;
        survivingMaintenance.createdDateTime = now;
        long survivingMaintenanceId = mDb.itemMaintenanceDao().insert(survivingMaintenance);

        ItemMaintenanceImage survivingImage = new ItemMaintenanceImage();
        survivingImage.itemMaintenanceId = survivingMaintenanceId;
        survivingImage.fileName = "surviving_maintenance.jpg";
        survivingImage.createdDateTime = now;
        mDb.itemMaintenanceDao().insert(survivingImage);

        mNotifier.itemDeleted(deletedItemState(deletedItemId));

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() -> findMaintenancesFor(deletedItemId).isEmpty()));
        // the second-level image row must be gone with its parent
        assertNull(mDb.itemMaintenanceDao().findItemMaintenanceImageByFileName("deleted_maintenance.jpg"));
        // other items' rows survive untouched
        assertEquals(1, findMaintenancesFor(survivingItemId).size());
        assertNotNull(mDb.itemMaintenanceDao().findItemMaintenanceImageByFileName("surviving_maintenance.jpg"));
    }

    @Test
    public void deletedItemsEventDeletesAllBatchedMaintenanceRows() throws Exception {
        Date now = new Date();

        ItemMaintenance firstMaintenance = new ItemMaintenance();
        firstMaintenance.itemId = 1L;
        firstMaintenance.description = "first batch maintenance";
        firstMaintenance.cost = new BigDecimal("19.99");
        firstMaintenance.maintenanceDateTime = now;
        firstMaintenance.createdDateTime = now;
        mDb.itemMaintenanceDao().insert(firstMaintenance);

        ItemMaintenance secondMaintenance = new ItemMaintenance();
        secondMaintenance.itemId = 3L;
        secondMaintenance.description = "second batch maintenance";
        secondMaintenance.cost = new BigDecimal("14.99");
        secondMaintenance.maintenanceDateTime = now;
        secondMaintenance.createdDateTime = now;
        mDb.itemMaintenanceDao().insert(secondMaintenance);

        // one batch emission (once per bulk delete) whose ids include one
        // with NO child rows at all: the bulk wipe must tolerate it
        List<ItemState> batch = new ArrayList<>(Arrays.asList(
                deletedItemState(1L),
                deletedItemState(3L),
                deletedItemState(5L)));

        mNotifier.itemsDeleted(batch);

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() ->
                mDb.itemMaintenanceDao().findAllItemMaintenances().isEmpty()));
    }

    // the DAO has no public per-item finder, so filter the public full-table
    // query here
    private List<ItemMaintenance> findMaintenancesFor(long itemId) {
        List<ItemMaintenance> result = new ArrayList<>();
        for (ItemMaintenance maintenance : mDb.itemMaintenanceDao().findAllItemMaintenances()) {
            if (maintenance.itemId != null && maintenance.itemId == itemId) {
                result.add(maintenance);
            }
        }
        return result;
    }

    private ItemState deletedItemState(long itemId) {
        Item item = new Item();
        item.id = itemId;
        item.name = "deleted item " + itemId;
        ItemState itemState = new ItemState();
        itemState.updateItem(item);
        return itemState;
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemChangeNotifier.class, () -> mNotifier);
            providerRegistry.register(ItemMaintenanceDao.class, () -> mDb.itemMaintenanceDao());
        }
    }
}
