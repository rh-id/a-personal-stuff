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
 * Bulk archive/unarchive for the items list's select-all action - the
 * IN(...)-based sibling of {@link ArchiveItemCmd}: the rows are toggled IN
 * PLACE (per {@link ItemDao#setArchivedByIds} chunk, which bumps
 * updated_date_time like any other update) and the result is published ONCE
 * per operation on the batch archived/unarchived flows. Like the singular
 * cmd it must NEVER publish on {@link ItemChangeNotifier#getDeletedItemFlow()}
 * (nor {@link ItemChangeNotifier#getDeletedItemsFlow()}): the six module
 * event handlers listen only to the deleted flows and would wipe every
 * item's child data on an archive. Emission payload contract: the complete
 * states are fetched inside the transaction, then patched in the command
 * (in-memory only - the rows are already committed) to the EXACT post-write
 * row content (archived flag + the ONE shared updated_date_time stamped
 * into every chunk's UPDATE), so the batch payload mirrors the persisted
 * rows field for field (cloned - subscribers get their own copy). Any
 * failure rolls the whole bulk op back (ONE ItemDao @Transaction spanning
 * fetch and writes) and throws BEFORE any emission - the database shows no
 * trace.
 */
public class ArchiveItemsCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemChangeNotifier mItemChangeNotifier;

    public ArchiveItemsCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
    }

    /**
     * Archives every given item; an empty/null id list is a no-op resolving
     * to an empty list. The Single resolves to the complete post-write
     * states (the same objects the batch emission carried, uncloned for the
     * caller).
     */
    public Single<List<ItemState>> archive(List<Long> itemIds) {
        return Single.fromCallable(() -> setArchived(itemIds, true))
                .subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * Unarchives every given item; the exact mirror of
     * {@link #archive(List)}.
     */
    public Single<List<ItemState>> unarchive(List<Long> itemIds) {
        return Single.fromCallable(() -> setArchived(itemIds, false))
                .subscribeOn(Schedulers.from(mExecutorService));
    }

    private List<ItemState> setArchived(List<Long> itemIds, boolean archived) {
        if (itemIds == null || itemIds.isEmpty()) {
            return Collections.emptyList();
        }
        // ONE timestamp for the whole operation: the transactional write
        // (fetch + every chunked UPDATE) stamps it into the DB and the
        // payload patch below stamps the identical value, so the emitted
        // states match the DB rows field for field
        Date now = new Date();
        // the whole write phase (pre-fetch + every chunked UPDATE) runs in
        // ONE ItemDao @Transaction: all-or-nothing - any failure rolls back
        // every write and throws before any emission
        List<ItemState> itemStates = mItemDao.setArchivedStatesByIds(itemIds, archived, now);
        // patch the fetched payloads to the exact post-write row content
        // (the bulk UPDATE bypassed these in-memory rows; in-memory only -
        // the rows are already committed) and hand out clones
        List<ItemState> payloads = new ArrayList<>(itemStates.size());
        for (ItemState itemState : itemStates) {
            itemState.getItem().archived = archived;
            itemState.getItem().updatedDateTime = now;
            payloads.add(itemState.clone());
        }
        if (archived) {
            mItemChangeNotifier.itemsArchived(payloads);
        } else {
            mItemChangeNotifier.itemsUnarchived(payloads);
        }
        return itemStates;
    }
}
