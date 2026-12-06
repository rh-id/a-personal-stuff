package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.aprovider.Provider;

/**
 * Bulk delete for the items list's select-all action. The whole write
 * phase - the pre-fetch of the payload states AND every per-state
 * {@link ItemDao#deleteItem(ItemState)} (item row + base child rows,
 * identical semantics to {@link DeleteItemCmd}) - runs in ONE ItemDao
 * @Transaction ({@link ItemDao#deleteItemStatesByIds}): all-or-nothing, so
 * any failure rolls back every delete and throws BEFORE any emission, and
 * the batch deleted emission happens strictly AFTER that one commit. The
 * six module event handlers listening to the deleted flows keep owning
 * each module's own child-data wipe (driven by the ONE batch deleted
 * emission below; {@code OrphanSweep} backstops a crash between the ONE
 * commit and the emission). The batch emission happens ONCE per operation
 * with the complete PRE-delete states (cloned - subscribers get their own
 * copy of the wiped rows).
 */
public class DeleteItemsCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public DeleteItemsCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    /**
     * Deletes every given item; an empty/null id list is a no-op resolving
     * to an empty list. The Single resolves to the complete pre-delete
     * states (the same objects the batch emission carried, uncloned for the
     * caller).
     */
    public Single<List<ItemState>> delete(List<Long> itemIds) {
        return Single.fromCallable(() -> {
            if (itemIds == null || itemIds.isEmpty()) {
                return Collections.<ItemState>emptyList();
            }
            // the whole write phase (pre-fetch + every per-state delete)
            // runs in ONE ItemDao @Transaction: all-or-nothing - any
            // failure rolls back every delete and throws before any
            // emission
            List<ItemState> itemStates = mItemDao.deleteItemStatesByIds(itemIds);
            List<ItemState> payloads = new ArrayList<>(itemStates.size());
            for (ItemState itemState : itemStates) {
                payloads.add(itemState.clone());
            }
            mItemChangeNotifier.itemsDeleted(payloads);
            return itemStates;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
