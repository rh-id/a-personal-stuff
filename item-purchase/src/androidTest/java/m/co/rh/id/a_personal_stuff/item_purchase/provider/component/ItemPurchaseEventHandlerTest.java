package m.co.rh.id.a_personal_stuff.item_purchase.provider.component;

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
import m.co.rh.id.a_personal_stuff.item_purchase.dao.ItemPurchaseDao;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchase;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchaseImage;
import m.co.rh.id.a_personal_stuff.item_purchase.room.ItemPurchaseDatabase;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

@RunWith(AndroidJUnit4.class)
public class ItemPurchaseEventHandlerTest {

    private Context mContext;
    private ItemPurchaseDatabase mDb;
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mNotifier;
    private Provider mProvider;
    private ItemPurchaseEventHandler mHandler;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, ItemPurchaseDatabase.class)
                .allowMainThreadQueries().build();
        mExecutorService = Executors.newSingleThreadExecutor();
        mNotifier = new ItemChangeNotifier();
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
        mHandler = new ItemPurchaseEventHandler(mProvider);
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
    public void deletedItemEventDeletesPurchaseAndImageRows() throws Exception {
        long deletedItemId = 1L;
        long survivingItemId = 2L;
        Date now = new Date();

        ItemPurchase deletedPurchase = new ItemPurchase();
        deletedPurchase.itemId = deletedItemId;
        deletedPurchase.description = "deleted purchase";
        deletedPurchase.amount = 1;
        deletedPurchase.cost = new BigDecimal("9.99");
        deletedPurchase.purchaseDateTime = now;
        deletedPurchase.createdDateTime = now;
        long deletedPurchaseId = mDb.itemPurchaseDao().insert(deletedPurchase);

        ItemPurchaseImage deletedImage = new ItemPurchaseImage();
        deletedImage.itemPurchaseId = deletedPurchaseId;
        deletedImage.fileName = "deleted_purchase.jpg";
        deletedImage.createdDateTime = now;
        mDb.itemPurchaseDao().insert(deletedImage);

        ItemPurchase survivingPurchase = new ItemPurchase();
        survivingPurchase.itemId = survivingItemId;
        survivingPurchase.description = "surviving purchase";
        survivingPurchase.amount = 1;
        survivingPurchase.cost = new BigDecimal("4.99");
        survivingPurchase.purchaseDateTime = now;
        survivingPurchase.createdDateTime = now;
        long survivingPurchaseId = mDb.itemPurchaseDao().insert(survivingPurchase);

        ItemPurchaseImage survivingImage = new ItemPurchaseImage();
        survivingImage.itemPurchaseId = survivingPurchaseId;
        survivingImage.fileName = "surviving_purchase.jpg";
        survivingImage.createdDateTime = now;
        mDb.itemPurchaseDao().insert(survivingImage);

        mNotifier.itemDeleted(deletedItemState(deletedItemId));

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() -> mDb.itemPurchaseDao().findItemPurchaseByItemId(deletedItemId).isEmpty()));
        // the second-level image row must be gone with its parent
        assertNull(mDb.itemPurchaseDao().findItemPurchaseImageByFileName("deleted_purchase.jpg"));
        // other items' rows survive untouched
        assertEquals(1, mDb.itemPurchaseDao().findItemPurchaseByItemId(survivingItemId).size());
        assertNotNull(mDb.itemPurchaseDao().findItemPurchaseImageByFileName("surviving_purchase.jpg"));
    }

    @Test
    public void deletedItemsEventDeletesAllBatchedPurchaseRows() throws Exception {
        Date now = new Date();

        ItemPurchase firstPurchase = new ItemPurchase();
        firstPurchase.itemId = 1L;
        firstPurchase.description = "first batch purchase";
        firstPurchase.amount = 1;
        firstPurchase.cost = new BigDecimal("9.99");
        firstPurchase.purchaseDateTime = now;
        firstPurchase.createdDateTime = now;
        mDb.itemPurchaseDao().insert(firstPurchase);

        ItemPurchase secondPurchase = new ItemPurchase();
        secondPurchase.itemId = 3L;
        secondPurchase.description = "second batch purchase";
        secondPurchase.amount = 1;
        secondPurchase.cost = new BigDecimal("4.99");
        secondPurchase.purchaseDateTime = now;
        secondPurchase.createdDateTime = now;
        mDb.itemPurchaseDao().insert(secondPurchase);

        // one batch emission (once per bulk delete) whose ids include one
        // with NO child rows at all: the bulk wipe must tolerate it
        List<ItemState> batch = new ArrayList<>(Arrays.asList(
                deletedItemState(1L),
                deletedItemState(3L),
                deletedItemState(5L)));

        mNotifier.itemsDeleted(batch);

        // the handler processes the event on its executor thread, so poll
        assertTrue(AndroidTestUtils.await(() -> mDb.itemPurchaseDao().findAllItemPurchases().isEmpty()));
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
            providerRegistry.register(ItemPurchaseDao.class, () -> mDb.itemPurchaseDao());
        }
    }
}
