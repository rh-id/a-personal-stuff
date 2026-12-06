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
 * Bulk tag add for the items list's select-all action. Every tag is added
 * to every given item per {@link ItemDao#addTagToItemIds} chunk call
 * (tag x chunk), whose INSERT...SELECT skips items already carrying the tag
 * (binary-exact dedup, same case-sensitivity contract as the single-item
 * add in {@link NewItemTagCmd}). Deliberately NO per-tag
 * {@code itemTagAdded} events: that flow's only subscriber is ItemListSV's
 * tag-event row-patch pipeline (it re-reads the touched item and patches
 * its list row), which the ONE batch {@code itemsUpdated} emission below
 * already covers - the payloads are the post-write RE-FETCHED states
 * carrying the new tag rows, so the row patches arrive the same way
 * without a per-tag burst (the tag filter page likewise re-reads the tag
 * set fresh on open). Any
 * failure rolls the whole bulk op back (ONE ItemDao @Transaction spanning
 * fetch, writes and re-fetch) and throws BEFORE any emission - the
 * database shows no trace. An empty/null id OR tag list is a no-op
 * resolving to an empty list without touching the database (nothing
 * changed, nothing to broadcast).
 */
public class AddItemsTagsCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public AddItemsTagsCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    /**
     * Adds every tag to every given item; the Single resolves to the
     * complete post-write states (the same objects the batch emission
     * carried, uncloned for the caller).
     */
    public Single<List<ItemState>> add(List<Long> itemIds, List<String> tags) {
        return Single.fromCallable(() -> {
            if (itemIds == null || itemIds.isEmpty()
                    || tags == null || tags.isEmpty()) {
                return Collections.<ItemState>emptyList();
            }
            Date now = new Date();
            // the whole write phase (tag x chunk inserts + post-write
            // re-fetch) runs in ONE ItemDao @Transaction: all-or-nothing -
            // any failure rolls back every insert and throws before any
            // emission; the payloads are re-fetched INSIDE the transaction
            // so they carry the NEW tag rows
            List<ItemState> itemStates = mItemDao.addTagStatesToItemIds(itemIds, tags, now);
            List<ItemState> payloads = new ArrayList<>(itemStates.size());
            for (ItemState itemState : itemStates) {
                payloads.add(itemState.clone());
            }
            mItemChangeNotifier.itemsUpdated(payloads);
            return itemStates;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
