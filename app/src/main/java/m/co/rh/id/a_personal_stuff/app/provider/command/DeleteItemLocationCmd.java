package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.aprovider.Provider;

/**
 * Deletes a location and signals every data change it caused. The location
 * row's own delete (child promotion + unlocating of its items) happens
 * atomically inside {@link ItemLocationDao#deleteLocation(ItemLocation)};
 * the affected ITEM rows are then broadcast individually on the UPDATED
 * flow with freshly re-fetched {@link ItemState}s so subscribers refresh
 * their rows.
 * <p>
 * INVARIANT (same contract as {@link ArchiveItemCmd}): the affected items
 * must NEVER be broadcast on {@link ItemChangeNotifier#getDeletedItemFlow()}.
 * That flow means "item + all module child data wiped" and the module event
 * handlers listen only to it - an unlocated item still EXISTS with all of
 * its child data, so it goes out on the updated flow only. The location
 * itself is broadcast on the dedicated deleted-location flow with its
 * pre-delete snapshot.
 */
public class DeleteItemLocationCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public DeleteItemLocationCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    public Single<ItemLocation> execute(ItemLocation itemLocation) {
        return Single.fromCallable(() -> {
            // collect the affected item ids BEFORE the transaction: the
            // transaction's unlocate UPDATE clears location_id, so after it
            // there is no way left to find which items were affected
            List<Long> unlocatedItemIds = mItemDao.findItemIdsByLocationIds(
                    Collections.singletonList(itemLocation.id));
            mItemLocationDao.deleteLocation(itemLocation);
            mItemChangeNotifier.itemLocationDeleted(itemLocation.clone());
            reBroadcastUnlocatedItems(unlocatedItemIds);
            return itemLocation;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * Re-fetches full {@link ItemState}s for the unlocated items (chunked,
     * the unlocated set can be arbitrarily large) and broadcasts each on
     * the UPDATED flow - NEVER the deleted flow, see the class javadoc.
     */
    private void reBroadcastUnlocatedItems(List<Long> unlocatedItemIds) {
        if (unlocatedItemIds.isEmpty()) {
            return;
        }
        List<ItemState> itemStates = mItemDao.findItemStatesByIdsChunked(
                unlocatedItemIds, null);
        for (ItemState itemState : itemStates) {
            mItemChangeNotifier.itemUpdated(itemState.clone());
        }
    }
}
