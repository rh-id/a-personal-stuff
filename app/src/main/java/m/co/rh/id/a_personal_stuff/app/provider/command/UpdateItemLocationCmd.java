package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.aprovider.Provider;

/**
 * Updates a location row (name and/or parent). Before the write it rejects
 * any re-parenting that would turn the tree cyclic: the new parent must not
 * be the location itself and must not be one of its descendants (walking up
 * the PROPOSED parent's parent chain must never reach the location being
 * moved). Locations are user-created and small in number, so the per-update
 * walk up the chain is fine.
 */
public class UpdateItemLocationCmd {
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mItemChangeNotifier;
    private ItemLocationDao mItemLocationDao;

    public UpdateItemLocationCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
    }

    public Single<ItemLocation> execute(ItemLocation itemLocation) {
        return Single.fromCallable(() -> {
                    validateNoCycle(itemLocation);
                    // item_location has no updated_date_time column, so unlike
                    // ItemDao#updateItem there is no freshness timestamp to bump
                    mItemLocationDao.update(itemLocation);
                    mItemChangeNotifier.itemLocationUpdated(itemLocation.clone());
                    return itemLocation;
                }).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * Rejects a self-parent and any parent that sits BELOW the location
     * (making the location an ancestor of itself). Checked BEFORE the DAO
     * write so a rejected update leaves the persisted tree untouched.
     */
    private void validateNoCycle(ItemLocation itemLocation) {
        Long parentId = itemLocation.parentLocationId;
        if (parentId == null) {
            return;
        }
        if (parentId.equals(itemLocation.id)) {
            throw new IllegalArgumentException(
                    "A location cannot be its own parent (id " + itemLocation.id + ")");
        }
        // walk the proposed parent's chain up to the root: if it reaches the
        // location being moved, the move would create a cycle. The visited
        // set additionally breaks out of a pre-existing (data-corrupting)
        // cycle in the stored chain instead of looping forever.
        Set<Long> visited = new HashSet<>();
        Long cursor = parentId;
        while (cursor != null) {
            if (!visited.add(cursor)) {
                throw new IllegalArgumentException(
                        "The stored parent chain around location " + itemLocation.id
                                + " is already cyclic");
            }
            if (cursor.equals(itemLocation.id)) {
                throw new IllegalArgumentException(
                        "Cannot move location " + itemLocation.id + " under its own descendant "
                                + parentId);
            }
            ItemLocation parent = mItemLocationDao.findItemLocationById(cursor);
            cursor = parent == null ? null : parent.parentLocationId;
        }
    }
}
