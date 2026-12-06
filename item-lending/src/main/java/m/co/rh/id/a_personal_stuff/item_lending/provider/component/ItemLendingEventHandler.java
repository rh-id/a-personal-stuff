package m.co.rh.id.a_personal_stuff.item_lending.provider.component;

import android.content.Context;

import androidx.work.WorkManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_lending.dao.ItemLendingDao;
import m.co.rh.id.a_personal_stuff.item_lending.entity.ItemLending;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderDisposable;

public class ItemLendingEventHandler implements ProviderDisposable {

    private static final String TAG = ItemLendingEventHandler.class.getName();

    private ExecutorService mExecutorService;
    private WorkManager mWorkManager;
    private ItemChangeNotifier mItemChangeNotifier;
    private ItemLendingDao mItemLendingDao;
    private ILogger mLogger;
    private CompositeDisposable mCompositeDisposable;

    public ItemLendingEventHandler(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mWorkManager = provider.get(WorkManager.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
        mItemLendingDao = provider.get(ItemLendingDao.class);
        mLogger = provider.get(ILogger.class);
        mCompositeDisposable = new CompositeDisposable();
        init();
    }

    private void init() {
        // single delete: the singular flow carries one state per event
        mCompositeDisposable.add(mItemChangeNotifier.getDeletedItemFlow()
                .observeOn(Schedulers.from(mExecutorService))
                .subscribe(
                        itemState -> deleteCascades(
                                Collections.singletonList(itemState.getItemId())),
                        throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
        // bulk delete: the batch flow is emitted ONCE per bulk delete with the
        // pre-delete states of every wiped item (see ItemChangeNotifier), so
        // the whole module wipe runs per emission; threading is identical to
        // the singular subscription
        mCompositeDisposable.add(mItemChangeNotifier.getDeletedItemsFlow()
                .observeOn(Schedulers.from(mExecutorService))
                .subscribe(
                        this::deleteCascadesOfStates,
                        throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
    }

    private void deleteCascadesOfStates(List<ItemState> itemStates) {
        if (itemStates == null || itemStates.isEmpty()) {
            return;
        }
        List<Long> itemIds = new ArrayList<>(itemStates.size());
        for (ItemState itemState : itemStates) {
            itemIds.add(itemState.getItemId());
        }
        deleteCascades(itemIds);
    }

    /**
     * Deletes every lending row (and its lending images) whose item_id is in
     * the given ids - shared core of the singular and the batch deleted
     * flows. Per chunk, the live rows' return-reminder WorkManager unique
     * work is cancelled FIRST (via the singular per-item find, exactly like
     * the single-delete path), THEN the rows are deleted:
     * {@link ItemLendingDao#deleteItemLendingStatesByItemIds(List)}
     * intentionally skips WorkManager cancellation (see its javadoc -
     * ItemLendingReturnNotificationWorker no-ops when the lending row is
     * gone), so this handler owns the cancellation before the taskIds vanish
     * with the rows. The base-DB item delete itself happened (or happens)
     * outside this module: the wipe is purely event-driven, and
     * {@code OrphanSweep} remains the crash backstop for child rows left
     * behind when the app dies between the base delete and this handler. A
     * null or empty id list is a no-op. The DAO's IN clause has a SQLite
     * variable limit and no internal chunking, so the ids are chunked via
     * {@link ItemDao#chunkIds(List)} like {@code OrphanSweep} does.
     */
    private void deleteCascades(List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        for (List<Long> itemIdsChunk : ItemDao.chunkIds(itemIds)) {
            for (Long itemId : itemIdsChunk) {
                cancelLendingWork(itemId);
            }
            mItemLendingDao.deleteItemLendingStatesByItemIds(itemIdsChunk);
        }
    }

    /**
     * Cancels the pending return-reminder work of every lending row still
     * referencing the given item. Called BEFORE the row delete so the
     * taskIds can be read from the live rows.
     */
    private void cancelLendingWork(long itemId) {
        List<ItemLending> itemLendingList = mItemLendingDao.findItemLendingByItemId(itemId);
        for (ItemLending itemLending : itemLendingList) {
            mWorkManager.cancelUniqueWork(itemLending.taskId);
        }
    }

    @Override
    public void dispose(Context context) {
        mCompositeDisposable.dispose();
    }
}
