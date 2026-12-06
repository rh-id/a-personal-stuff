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
 * Bulk tag remove for the items list's select-all action - the exact mirror
 * of {@link AddItemsTagsCmd}: every tag is removed from every given item
 * per {@link ItemDao#removeTagFromItemIds} chunk call (tag x chunk);
 * removing a tag an item does not carry is a silent no-op, not an error.
 * Deliberately NO per-tag {@code itemTagDeleted} events (same reasoning as
 * the add side: the only subscriber is ItemListSV's tag-event row-patch
 * pipeline, which the ONE batch {@code itemsUpdated} emission below already
 * covers with its post-write RE-FETCHED states carrying the reduced tag
 * sets). Any failure rolls the whole bulk op back (ONE ItemDao @Transaction
 * spanning fetch, writes and re-fetch) and throws BEFORE any emission -
 * the database shows no trace. An empty/null id OR tag list is a no-op
 * resolving to an empty list without touching the database (nothing
 * changed, nothing to broadcast).
 */
public class RemoveItemsTagsCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public RemoveItemsTagsCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    /**
     * Removes every tag from every given item; the Single resolves to the
     * complete post-write states (the same objects the batch emission
     * carried, uncloned for the caller).
     */
    public Single<List<ItemState>> remove(List<Long> itemIds, List<String> tags) {
        return Single.fromCallable(() -> {
            if (itemIds == null || itemIds.isEmpty()
                    || tags == null || tags.isEmpty()) {
                return Collections.<ItemState>emptyList();
            }
            // the whole write phase (tag x chunk deletes + post-write
            // re-fetch) runs in ONE ItemDao @Transaction: all-or-nothing -
            // any failure rolls back every delete and throws before any
            // emission; the payloads are re-fetched INSIDE the transaction
            // so they carry the REDUCED tag rows
            List<ItemState> itemStates = mItemDao.removeTagStatesFromItemIds(itemIds, tags);
            List<ItemState> payloads = new ArrayList<>(itemStates.size());
            for (ItemState itemState : itemStates) {
                payloads.add(itemState.clone());
            }
            mItemChangeNotifier.itemsUpdated(payloads);
            return itemStates;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
