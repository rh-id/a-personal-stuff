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
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.room.AppDatabase;
import m.co.rh.id.a_personal_stuff.base.test.DirectExecutorService;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * Component tests for {@link UpdateItemLocationCmd} against a REAL
 * in-memory AppDatabase: the persisted rename/re-parent runs through actual
 * Room SQL and the cycle guard is pinned - a self-parent, a
 * descendant-parent and a pre-existing corrupt (stored) cycle must be
 * rejected BEFORE any DAO write (no event, row untouched), while
 * legitimate re-parenting (sibling/root) succeeds.
 */
@RunWith(AndroidJUnit4.class)
public class UpdateItemLocationCmdTest {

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

    private ItemLocation insertLocation(String name, Long parentLocationId) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        itemLocation.parentLocationId = parentLocationId;
        mItemLocationDao.insertLocation(itemLocation);
        return itemLocation;
    }

    @Test
    public void updatePersistsChangesAndEmitsUpdatedWithClone() {
        ItemLocation root = insertLocation("Root", null);
        ItemLocation box = insertLocation("Box", null);

        List<ItemLocation> updatedEvents = new ArrayList<>();
        List<ItemLocation> addedEvents = new ArrayList<>();
        List<ItemLocation> deletedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));
            disposables.add(mItemChangeNotifier.getAddedItemLocationFlow()
                    .subscribe(addedEvents::add));
            disposables.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                    .subscribe(deletedEvents::add));

            box.name = "Renamed box";
            box.parentLocationId = root.id;
            ItemLocation result = new UpdateItemLocationCmd(mProvider)
                    .execute(box).blockingGet();

            // persisted, not just mutated in memory
            ItemLocation persisted = mItemLocationDao.findItemLocationById(box.id);
            assertNotNull(persisted);
            assertEquals("Renamed box", persisted.name);
            assertEquals(root.id, persisted.parentLocationId);

            assertEquals(1, updatedEvents.size());
            ItemLocation emission = updatedEvents.get(0);
            // subscribers get their own copy, never the caller's instance
            assertNotSame(box, emission);
            assertEquals(box.id, emission.id);
            assertEquals("Renamed box", emission.name);
            assertEquals(root.id, emission.parentLocationId);
            assertTrue(addedEvents.isEmpty());
            assertTrue(deletedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void cycleGuardRejectsSelfParentBeforeAnyWriteOrEmission() {
        ItemLocation root = insertLocation("Root", null);

        List<ItemLocation> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));

            root.parentLocationId = root.id;
            Throwable thrown = null;
            try {
                new UpdateItemLocationCmd(mProvider).execute(root).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertTrue("expected the cycle guard to reject a self-parent, got "
                            + (thrown == null ? "no error" : thrown.toString()),
                    thrown instanceof IllegalArgumentException);
            // the guard runs BEFORE the DAO write: the row is untouched...
            ItemLocation persisted = mItemLocationDao.findItemLocationById(root.id);
            assertNotNull(persisted);
            assertNull(persisted.parentLocationId);
            // ...and no event was emitted (the rejection is not an update)
            assertTrue(updatedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void cycleGuardRejectsDescendantParent() {
        ItemLocation root = insertLocation("Root", null);
        ItemLocation child = insertLocation("Child", root.id);
        ItemLocation grandchild = insertLocation("Grandchild", child.id);

        List<ItemLocation> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));

            // moving child under its own descendant would make the tree cyclic
            child.parentLocationId = grandchild.id;
            Throwable thrown = null;
            try {
                new UpdateItemLocationCmd(mProvider).execute(child).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertTrue("expected the cycle guard to reject a descendant-parent, got "
                            + (thrown == null ? "no error" : thrown.toString()),
                    thrown instanceof IllegalArgumentException);
            // the stored tree still holds the original parent chain
            assertEquals(root.id,
                    mItemLocationDao.findItemLocationById(child.id).parentLocationId);
            assertEquals(child.id,
                    mItemLocationDao.findItemLocationById(grandchild.id).parentLocationId);
            assertTrue(updatedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void allowsReparentingToSiblingAndToRoot() {
        ItemLocation root = insertLocation("Root", null);
        ItemLocation siblingA = insertLocation("A", root.id);
        ItemLocation siblingB = insertLocation("B", root.id);

        List<ItemLocation> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));

            // B under its sibling A: A's parent chain (A -> Root) never
            // reaches B, so this is a legitimate move
            siblingB.parentLocationId = siblingA.id;
            new UpdateItemLocationCmd(mProvider).execute(siblingB).blockingGet();
            assertEquals(siblingA.id,
                    mItemLocationDao.findItemLocationById(siblingB.id).parentLocationId);

            // back to root level (null parent)
            siblingB.parentLocationId = null;
            new UpdateItemLocationCmd(mProvider).execute(siblingB).blockingGet();
            assertNull(mItemLocationDao.findItemLocationById(siblingB.id).parentLocationId);

            assertEquals(2, updatedEvents.size());
        } finally {
            disposables.dispose();
        }
    }

    @Test
    public void cycleGuardSurvivesUnknownParentIdWithoutWrite() {
        ItemLocation root = insertLocation("Root", null);

        // a dangling parent id (row already gone) breaks the walk early:
        // the guard must not throw anything unexpected - it simply finds no
        // cycle - and the write proceeds like any other update
        root.parentLocationId = 987654321L;
        new UpdateItemLocationCmd(mProvider).execute(root).blockingGet();
        assertEquals(987654321L,
                mItemLocationDao.findItemLocationById(root.id).parentLocationId.longValue());
    }

    @Test
    public void cycleGuardRejectsPreExistingCorruptCycleWithoutLooping() {
        // a corrupt A→B→A chain in the STORED data (hand-inserted through
        // the raw DAO updates here, bypassing the command's guard) must not
        // send the guard into an infinite loop when a normal update walks
        // the parent chain: it has to fail fast instead
        ItemLocation a = insertLocation("A", null);
        ItemLocation b = insertLocation("B", null);
        b.parentLocationId = a.id;
        mItemLocationDao.update(b);
        a.parentLocationId = b.id;
        mItemLocationDao.update(a);

        List<ItemLocation> updatedEvents = new ArrayList<>();
        CompositeDisposable disposables = new CompositeDisposable();
        mCompositeDisposable.add(disposables);
        try {
            disposables.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                    .subscribe(updatedEvents::add));

            // an ordinary rename of B must fail fast (IAE from the
            // visited-set / descendant check) rather than looping forever
            b.name = "Renamed B";
            Throwable thrown = null;
            try {
                new UpdateItemLocationCmd(mProvider).execute(b).blockingGet();
            } catch (Throwable throwable) {
                thrown = throwable;
            }

            assertTrue("expected the cycle guard to reject the corrupt chain, got "
                            + (thrown == null ? "no error" : thrown.toString()),
                    thrown instanceof IllegalArgumentException);
            // the corrupt rows stay untouched (the guard runs BEFORE the
            // DAO write) and no event was emitted
            ItemLocation persistedB = mItemLocationDao.findItemLocationById(b.id);
            assertEquals("B", persistedB.name);
            assertEquals(a.id, persistedB.parentLocationId);
            assertTrue(updatedEvents.isEmpty());
        } finally {
            disposables.dispose();
        }
    }

    private class TestProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, () -> mExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            providerRegistry.register(ItemDao.class, () -> mItemDao);
            providerRegistry.register(ItemLocationDao.class, () -> mItemLocationDao);
            providerRegistry.register(ItemChangeNotifier.class, () -> mItemChangeNotifier);
        }
    }
}
