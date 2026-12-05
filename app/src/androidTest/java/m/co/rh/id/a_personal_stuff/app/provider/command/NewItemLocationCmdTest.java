package m.co.rh.id.a_personal_stuff.app.provider.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * Component tests for {@link NewItemLocationCmd} against a REAL in-memory
 * AppDatabase and a REAL {@link ItemChangeNotifier} shared with the command
 * (same structure as {@link ArchiveItemCmdTest}): the row persistence runs
 * through actual Room SQL while the emissions are observed on the shared
 * notifier. Subscriptions happen BEFORE execute because the flows are
 * backed by PublishSubjects, which do not replay.
 */
@RunWith(AndroidJUnit4.class)
public class NewItemLocationCmdTest {

    private Context mContext;
    private AppDatabase mDb;
    private ExecutorService mExecutorService;
    private Provider mProvider;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ItemChangeNotifier mItemChangeNotifier;
    private CompositeDisposable mCompositeDisposable;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mDb = Room.inMemoryDatabaseBuilder(mContext, AppDatabase.class)
                .allowMainThreadQueries().build();
        mItemDao = mDb.itemDao();
        mItemLocationDao = mDb.itemLocationDao();
        mExecutorService = new DirectExecutorService();
        // ONE notifier instance per test, shared by the command and the
        // test's subscriptions
        mItemChangeNotifier = new ItemChangeNotifier();
        mCompositeDisposable = new CompositeDisposable();
        mProvider = Provider.createProvider(mContext, new TestProviderModule());
    }

    @After
    public void tearDown() {
        if (mCompositeDisposable != null) {
            mCompositeDisposable.dispose();
        }
        if (mDb != null) {
            mDb.close();
        }
    }

    @Test
    public void executePersistsRowAndEmitsAddedWithClone() {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = "Garage";
        assertNull(itemLocation.id);

        List<ItemLocation> addedEvents = new ArrayList<>();
        List<ItemLocation> updatedEvents = new ArrayList<>();
        List<ItemLocation> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getAddedItemLocationFlow()
                    .subscribe(addedEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                    .subscribe(deletedEvents::add));

            // the direct executor runs the command inline, so the emissions
            // have already happened when blockingGet() returns
            ItemLocation result = new NewItemLocationCmd(mProvider)
                    .execute(itemLocation).blockingGet();

            // the generated id is assigned back onto the caller's instance
            assertNotNull(result.id);
            assertEquals("Garage", result.name);
            assertNull(result.parentLocationId);
            ItemLocation persisted =
                    mItemLocationDao.findItemLocationById(result.id);
            assertNotNull(persisted);
            assertEquals("Garage", persisted.name);
            assertNotNull(persisted.createdDateTime);

            assertEquals(1, addedEvents.size());
            ItemLocation emission = addedEvents.get(0);
            // subscribers get their own copy carrying the generated id
            assertNotSame(itemLocation, emission);
            assertEquals(result.id, emission.id);
            assertEquals("Garage", emission.name);
            assertTrue(updatedEvents.isEmpty());
            assertTrue(deletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void executeCarriesParentReferenceAndTouchesNoItemFlows() {
        ItemLocation root = new ItemLocation();
        root.name = "Root";
        mItemLocationDao.insertLocation(root);

        List<ItemLocation> addedEvents = new ArrayList<>();
        List<ItemState> itemUpdatedEvents = new ArrayList<>();
        List<ItemState> itemDeletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getAddedItemLocationFlow()
                    .subscribe(addedEvents::add));
            disposables.add(mItemChangeNotifier.getUpdatedItemFlow()
                    .subscribe(itemUpdatedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemFlow()
                    .subscribe(itemDeletedEvents::add));

            ItemLocation child = new ItemLocation();
            child.name = "Child";
            child.parentLocationId = root.id;
            new NewItemLocationCmd(mProvider).execute(child).blockingGet();

            assertEquals(1, addedEvents.size());
            assertEquals(root.id, addedEvents.get(0).parentLocationId);
            // a location insert is NOT an item change
            assertTrue(itemUpdatedEvents.isEmpty());
            assertTrue(itemDeletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            // the direct executor runs the command inline on the calling
            // thread so the notifier emissions are deterministic without
            // latches
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            providerRegistry.register(ItemLocationDao.class, () -> mItemLocationDao);
            // the SAME instance the tests subscribe to
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }
}
