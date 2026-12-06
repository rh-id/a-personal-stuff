package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.util.ItemLocationPaths;
import m.co.rh.id.aprovider.Provider;

public class QueryItemCmd {
    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;

    public QueryItemCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
    }

    public Single<List<ItemState>> findItemStateByItemIds(List<Long> itemIds) {
        return Single.fromCallable(() ->
                mItemDao.findItemStatesByIds(itemIds)).subscribeOn(Schedulers.from(mExecutorService));
    }

    public Single<ItemState> findItemStateByItemId(long itemId) {
        return Single.fromCallable(() ->
                mItemDao.findItemStatesByIds(Collections.singletonList(itemId)).get(0)).subscribeOn(Schedulers.from(mExecutorService));
    }

    public Single<List<ItemState>> findItemStatesByBarcode(String barcode) {
        return Single.fromCallable(() -> {
            if (barcode == null) return Collections.<ItemState>emptyList();
            return mItemDao.findItemStatesByBarcode(barcode.trim());
        }).subscribeOn(Schedulers.from(mExecutorService));
    }

    public Single<LinkedHashSet<String>> searchItemTag(String search) {
        return Single.fromCallable(() ->
        {
            LinkedHashSet<String> linkedHashSet = new LinkedHashSet<>();
            List<ItemTag> itemTags = mItemDao.searchItemTag(search);
            if (!itemTags.isEmpty()) {
                for (ItemTag itemTag : itemTags) {
                    linkedHashSet.add(itemTag.tag);
                }
            }
            return linkedHashSet;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }

    public Single<List<String>> findDistinctTags() {
        return Single.fromCallable(() ->
                mItemDao.findDistinctTags()).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * The DISTINCT tag strings carried by ANY of the given items (the bulk
     * remove-tags picker's candidate union). Chunked through
     * {@link ItemDao#chunkIds}: a selection is user-data-sized and one
     * IN () statement would hit the SQLite bind cap. Binary-exact
     * distinctness (the LinkedHashSet), matching the app-wide tag
     * semantics; empty/null input resolves to an empty list.
     */
    public Single<List<String>> findTagsByItemIds(List<Long> itemIds) {
        return Single.fromCallable(() -> {
            LinkedHashSet<String> tags = new LinkedHashSet<>();
            if (itemIds != null && !itemIds.isEmpty()) {
                for (List<Long> chunk : ItemDao.chunkIds(itemIds)) {
                    for (ItemTag itemTag : mItemDao.findItemTagsByItemIds(chunk)) {
                        tags.add(itemTag.tag);
                    }
                }
            }
            List<String> tagList = new ArrayList<>(tags);
            return tagList;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * Every location row for pickers/filters, in the DAO's NOCASE order (the
     * tree structure is rebuilt by the caller from parent_location_id).
     */
    public Single<List<ItemLocation>> findItemLocations() {
        return Single.fromCallable(() ->
                mItemLocationDao.findAll()).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * id → breadcrumb path ("Kitchen > Fridge") for every location, built
     * from one {@code findAll()} on the executor: locations are user-created
     * and small in number, so consumers may keep the map and refresh it on
     * the location flows (or simply re-fetch per refresh) instead of
     * resolving one path per row. The walk itself lives in the shared
     * {@link ItemLocationPaths#buildPaths(List)} so the queries and the
     * spreadsheet export's Location column render identical strings; only
     * the Rx wrapping is owned here.
     */
    public Single<Map<Long, String>> findLocationPaths() {
        return Single.fromCallable(() ->
                        ItemLocationPaths.buildPaths(mItemLocationDao.findAll()))
                .subscribeOn(Schedulers.from(mExecutorService));
    }

    public Single<LinkedHashSet<Item>> searchItemBarcode(String search) {
        return Single.fromCallable(() ->
        {
            LinkedHashSet<Item> linkedHashSet = new LinkedHashSet<>();
            List<Item> itemBarcodes = mItemDao.searchItemBarcode(search);
            if (!itemBarcodes.isEmpty()) {
                LinkedHashSet<String> barCodeHashSet = new LinkedHashSet<>();
                for (Item item : itemBarcodes) {
                    boolean added = barCodeHashSet.add(item.barcode + "\n(" + item.name + ")");
                    if (added) {
                        linkedHashSet.add(item);
                    }
                }
            }
            return linkedHashSet;
        }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
