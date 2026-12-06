package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.aprovider.Provider;

/**
 * Bulk location move/clear for the items list's select-all action - the
 * IN(...)-based sibling of the location edit in the item form: a non-null
 * {@code locationId} moves every given item INTO that location, a null one
 * clears their location (per {@link ItemDao#setLocationIdByIds} chunk,
 * which bumps updated_date_time like any other update). The payload
 * contract differs from the archive/delete batch commands: the affected
 * states are RE-FETCHED INSIDE the transaction, because the emitted states
 * feed UI row patches - a pre-write payload would render stale location
 * breadcrumbs (the item rows changed underneath the fetched snapshot). The
 * re-fetched fresh states are emitted ONCE per operation on the batch
 * updated flow (cloned - subscribers get their own copy). Any failure
 * rolls the whole bulk op back (ONE ItemDao @Transaction spanning fetch,
 * writes and re-fetch) and throws BEFORE any emission - the database shows
 * no trace.
 */
public class SetItemsLocationCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public SetItemsLocationCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    /**
     * Moves every given item into {@code locationId} (null clears their
     * location); an empty/null id list is a no-op resolving to an empty
     * list. The Single resolves to the complete post-write states (the
     * same objects the batch emission carried, uncloned for the caller).
     */
    public Single<List<ItemState>> move(List<Long> itemIds, Long locationId) {
        return Single.fromCallable(() -> {
            if (itemIds == null || itemIds.isEmpty()) {
                return Collections.<ItemState>emptyList();
            }
            Date now = new Date();
            // the whole write phase (chunked writes + post-write re-fetch)
            // runs in ONE ItemDao @Transaction: all-or-nothing - any
            // failure rolls back the move and throws before any emission;
            // the payloads are re-fetched INSIDE the transaction so they
            // carry the NEW location (and its resolved ItemLocation row)
            List<ItemState> itemStates = mItemDao.setLocationIdStatesByIds(itemIds, locationId, now);
            List<ItemState> payloads = new ArrayList<>(itemStates.size());
            for (ItemState itemState : itemStates) {
                payloads.add(itemState.clone());
            }
            mItemChangeNotifier.itemsUpdated(payloads);
            return itemStates;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
