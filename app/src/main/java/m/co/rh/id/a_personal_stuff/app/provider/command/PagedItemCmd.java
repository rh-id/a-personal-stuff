package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import io.reactivex.rxjava3.subjects.Subject;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.util.ItemLocationPaths;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;

public class PagedItemCmd {
    private static final String TAG = PagedItemCmd.class.getName();

    private ExecutorService mExecutorService;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ILogger mLogger;
    private int mLimit;
    private String mSearch;
    private ItemDao.QueryOrderBy mQueryOrderBy;
    /**
     * Nullable — when non-null, only these items are shown (filtered
     * items-list mode). Null means no filter. An EMPTY list is also a valid
     * state: it filters everything out (used when all matching alerts have
     * resolved) and must never reach a Room IN () query, which throws on an
     * empty collection.
     */
    private List<Long> mFilterItemIds;
    /**
     * Nullable tag filter (OR semantics: an item matches when it carries
     * ANY of these tags). Null means no tag filter; an empty selection is
     * normalized to null (unlike {@link #mFilterItemIds}, an empty tag set
     * has no "match nothing" meaning - the picker simply has nothing
     * checked). The LinkedHashSet keeps the user's selection order so the
     * filter chips can re-show it the same way. The filter-page selections
     * (tags, locations, match-all) are TRANSIENT by design: deliberately
     * NOT restored across process death - only the deep-link pin is (the
     * hosting page re-applies it in initState from the frozen route args)
     * - restore support is a follow-up.
     */
    private LinkedHashSet<String> mFilterTags;
    /**
     * How {@link #mFilterTags} combine: false (default) = OR — an item
     * matches when it carries ANY selected tag; true = AND — an item must
     * carry EVERY selected tag (the filter page's "match all tags" toggle).
     * Deliberately TAGS ONLY: location is a single-valued column on the
     * item row, so an AND across locations is always the empty set and the
     * location filter keeps its OR semantics in both modes. Transient with
     * the selections it configures - not restored across process death
     * (see {@link #mFilterTags}).
     */
    private boolean mFilterTagsMatchAll;
    /**
     * Nullable location filter (OR semantics: an item matches when it sits
     * in ANY of these locations OR in one of their DESCENDANTS - the
     * selected ids are expanded down the tree at query time, so filtering
     * by "Kitchen" also matches items filed under "Kitchen > Fridge").
     * Null means no location filter; an empty selection is normalized to
     * null (same reasoning as {@link #mFilterTags}). The LinkedHashSet keeps
     * the user's selection order so the filter chips can re-show it the
     * same way. Transient like the tag selection - deliberately not
     * restored across process death (see {@link #mFilterTags}).
     */
    private LinkedHashSet<Long> mFilterLocationIds;
    /**
     * When true this cmd serves the ARCHIVED list (archived = 1 rows only)
     * instead of the active one (archived = 0). Must be set BEFORE the first
     * refresh (each page sub-provider owns its own PagedItemCmd instance, so
     * the flag never needs to flip mid-life).
     */
    private boolean mArchivedOnly;
    private final BehaviorSubject<ArrayList<ItemState>> mItemStatesSubject;
    private final BehaviorSubject<Boolean> mIsLoadingSubject;
    private final Subject<ArrayList<ItemState>> mItemStatesEmitter;
    private final Subject<Boolean> mIsLoadingEmitter;

    public PagedItemCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemDao = provider.get(ItemDao.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
        mLogger = provider.get(ILogger.class);
        mItemStatesSubject = BehaviorSubject.createDefault(new ArrayList<>());
        mItemStatesEmitter = mItemStatesSubject.toSerialized();
        mIsLoadingSubject = BehaviorSubject.createDefault(false);
        mIsLoadingEmitter = mIsLoadingSubject.toSerialized();
        resetPage();
    }

    private boolean isSearching() {
        return mSearch != null && !mSearch.isEmpty();
    }

    public void search(String search) {
        mSearch = search;
        mExecutorService.execute(() -> {
            if (!isSearching()) {
                load();
            } else {
                mIsLoadingEmitter.onNext(true);
                try {
                    Set<Long> itemIds = resolveSearchItemIds(search);
                    // an empty union (or a retention that filtered everything
                    // out) emits an empty page without touching the DAO -
                    // Room's IN () throws on an empty collection
                    if (itemIds.isEmpty()) {
                        mItemStatesEmitter.onNext(new ArrayList<>());
                        return;
                    }
                    // The tag- and location-search unions are unfiltered by
                    // design (searchItemTag / searchItemLocation have no
                    // archive filter), so the post-filter below is what
                    // keeps a search from leaking rows across the archive
                    // boundary. The union is user-data-sized (a tag or
                    // location name can match arbitrarily many items), so
                    // the fetch goes through the chunked wrapper - a single
                    // IN () statement would exceed the SQLite bind cap and
                    // the catch below would silently swallow it into an
                    // empty page. The page limit is applied AFTER the
                    // archive post-filter (truncated in Java), so a page
                    // holds up to mLimit VISIBLE results - consistent with
                    // the unfiltered path, whose SQL applies the
                    // archived = 0 filter before its LIMIT; the former
                    // LIMIT-then-filter fetch let archived matches
                    // silently shrink the page.
                    List<ItemState> visibleStates = filterByArchiveMode(
                            mItemDao.findItemStatesByIdsChunked(
                                    new ArrayList<>(itemIds), mQueryOrderBy));
                    mItemStatesEmitter.onNext(new ArrayList<>(
                            visibleStates.size() > mLimit
                                    ? visibleStates.subList(0, mLimit)
                                    : visibleStates));
                } catch (Throwable throwable) {
                    mLogger.e(TAG, throwable.getMessage(), throwable);
                    mItemStatesEmitter.onNext(new ArrayList<>());
                } finally {
                    mIsLoadingEmitter.onNext(false);
                }
            }
        });
    }

    /**
     * The search id-resolution core shared by {@link #search(String)} and
     * {@link #getAllMatchingItemIds()}: the three-leg executor union (tag
     * matches, mode-aware text matches, location-name matches expanded to
     * their descendants) retained against the active location/tag/deep-link
     * filters. Archive-UNFILTERED by design - the callers own the archive
     * boundary through their post-filters. Runs on this cmd's executor
     * (the callers' worker thread); must only be called in search mode.
     */
    private Set<Long> resolveSearchItemIds(String search) throws Exception {
        Future<List<Long>> itemTagSearchResult = mExecutorService.submit(
                () -> {
                    List<ItemTag> itemTags = mItemDao.searchItemTag(search);
                    List<Long> itemIds = new ArrayList<>();
                    if (!itemTags.isEmpty()) {
                        for (ItemTag itemTag : itemTags) {
                            itemIds.add(itemTag.itemId);
                        }
                    }

                    return itemIds;
                }
        );
        Future<List<Long>> itemSearchResult = mExecutorService.submit(
                () -> {
                    // the text query is mode-aware: searchItem is
                    // active-only, so the archived page must search
                    // with searchArchivedItem instead or it could
                    // never match by name/description/barcode
                    List<Item> items = mArchivedOnly
                            ? mItemDao.searchArchivedItem(search)
                            : mItemDao.searchItem(search);
                    List<Long> itemIds = new ArrayList<>();
                    if (!items.isEmpty()) {
                        for (Item item : items) {
                            itemIds.add(item.id);
                        }
                    }
                    return itemIds;
                }
        );
        Future<List<Long>> itemLocationSearchResult = mExecutorService.submit(
                () -> {
                    // location-name query: a match expands to the
                    // matched locations' DESCENDANTS before the
                    // item lookup, so searching "Kitchen" also
                    // finds the items filed under "Kitchen >
                    // Fridge" (same expansion contract as the
                    // location filter). The search union is
                    // archive-unfiltered by design; the shared
                    // post-filter below drops rows across the
                    // archive boundary.
                    List<ItemLocation> itemLocations =
                            mItemLocationDao.searchItemLocation(search);
                    if (itemLocations.isEmpty()) {
                        return new ArrayList<Long>();
                    }
                    List<Long> locationIds = new ArrayList<>();
                    for (ItemLocation itemLocation : itemLocations) {
                        locationIds.add(itemLocation.id);
                    }
                    return mItemDao.findItemIdsByLocationIds(
                            ItemLocationPaths.expandWithDescendants(
                                    mItemLocationDao.findAll(), locationIds));
                }
        );
        Set<Long> itemIds = new LinkedHashSet<>();
        itemIds.addAll(itemTagSearchResult.get());
        itemIds.addAll(itemSearchResult.get());
        itemIds.addAll(itemLocationSearchResult.get());
        if (mFilterLocationIds != null) {
            // a search within location-filtered mode keeps only
            // matches in the selected locations or their
            // descendants (findItemIdsByLocationIds is never
            // empty here: a null/empty location set is
            // normalized to no filter)
            itemIds.retainAll(mItemDao.findItemIdsByLocationIds(
                    expandLocationIdsWithDescendants()));
        }
        if (mFilterTags != null) {
            // a search within tag-filtered mode keeps only tag
            // matches (the resolution never returns an empty
            // list here: a null/empty tag set is normalized to
            // no filter)
            itemIds.retainAll(resolveTagFilterItemIds());
        }
        if (mFilterItemIds != null) {
            // a search within filtered mode cannot escape the filtered item set
            itemIds.retainAll(mFilterItemIds);
        }
        return itemIds;
    }

    public void loadNextPage() {
        if (getAllItems().size() < mLimit) {
            return;
        }
        mLimit += mLimit;
        refresh();
    }

    public void refresh() {
        if (isSearching()) {
            doSearch();
        } else {
            load();
        }
    }

    private void doSearch() {
        search(mSearch);
    }

    private void load() {
        executeLoad(this::loadItems);
    }

    private void executeLoad(Callable<ArrayList<ItemState>> callable) {
        mExecutorService.execute(() -> {
            mIsLoadingEmitter.onNext(true);
            try {
                mItemStatesEmitter.onNext(
                        callable.call());
            } catch (Throwable throwable) {
                mLogger.e(TAG, throwable.getMessage(), throwable);
                mItemStatesEmitter.onNext(mItemStatesSubject.getValue());
            } finally {
                mIsLoadingEmitter.onNext(false);
            }
        });
    }

    private ArrayList<ItemState> loadItems() {
        if (mArchivedOnly) {
            // archived-items page: archived rows only
            return new ArrayList<>(mItemDao.findArchivedItemStatesWithLimit(mLimit, mQueryOrderBy));
        }
        Set<Long> scopedItemIds = resolveFilterScopedItemIds();
        if (scopedItemIds != null) {
            // an empty match (or an empty intersection) filters everything
            // out; Room's IN () throws on an empty list, so short-circuit
            // without touching the DAO
            if (scopedItemIds.isEmpty()) {
                return new ArrayList<>();
            }
            // Every filtered branch (tag / location / deep-link pin) ends in
            // the same unbounded chunked fetch: the filtered set IS the
            // result the user asked for, so the page limit is ignored here.
            // The unions are archive-unfiltered by design, so the
            // post-filter keeps a match from crossing the archive boundary -
            // same contract as the search() post-filter. The unions are
            // user-data-sized (one tag/location can match arbitrarily many
            // items), so the fetch goes through the chunked DAO wrapper -
            // the single-statement IN () would exceed the SQLite bind cap
            // and executeLoad's catch would swallow it into an empty page.
            return new ArrayList<>(filterByArchiveMode(mItemDao.findItemStatesByIdsChunked(
                    new ArrayList<>(scopedItemIds), mQueryOrderBy)));
        }
        return new ArrayList<>(mItemDao.findItemStateWithLimit(mLimit, mQueryOrderBy));
    }

    /**
     * The non-search id-resolution core shared by {@link #loadItems()} and
     * {@link #getAllMatchingItemIds()}: running scope across the
     * user-facing id-set filters. Each filter TYPE OR-unions its own
     * matches (any selected location / any selected tag), while every
     * active type then intersects the running set - so choices within a
     * type widen the result and different types narrow it.
     * mFilterItemIds (the deep-link filtered mode) is folded in at the
     * first step: nothing a user picks on top can escape that pinned set.
     * Archive-UNFILTERED - the callers own the archive boundary through
     * their post-filters. Returns null when NO id-set filter is active
     * (the caller's plain path); an EMPTY set filters everything out and
     * must never reach a Room IN () query.
     */
    private Set<Long> resolveFilterScopedItemIds() {
        Set<Long> scopedItemIds = null;
        if (mFilterLocationIds != null) {
            scopedItemIds = new LinkedHashSet<>(mItemDao.findItemIdsByLocationIds(
                    expandLocationIdsWithDescendants()));
            if (mFilterItemIds != null) {
                // a location filter within filtered mode cannot escape the filtered item set
                scopedItemIds.retainAll(mFilterItemIds);
            }
            // an empty match (or an empty intersection) filters everything
            // out; Room's IN () throws on an empty list, so short-circuit
            // without touching the DAO
            if (scopedItemIds.isEmpty()) {
                return scopedItemIds;
            }
        }
        if (mFilterTags != null) {
            // tag filter: the ids matching the selected tags (OR-union, or
            // the AND-intersection when match-all is on - see
            // {@link #resolveTagFilterItemIds}), retained against the scoped
            // set (locations + deep-link ids) when one is active
            Set<Long> tagItemIds = new LinkedHashSet<>(resolveTagFilterItemIds());
            if (scopedItemIds != null) {
                tagItemIds.retainAll(scopedItemIds);
            } else if (mFilterItemIds != null) {
                // a tag filter within filtered mode cannot escape the filtered item set
                tagItemIds.retainAll(mFilterItemIds);
            }
            return tagItemIds;
        }
        if (scopedItemIds != null) {
            return scopedItemIds;
        }
        if (mFilterItemIds != null) {
            // an empty filter matches nothing; Room's IN () throws on an empty
            // list, so short-circuit without touching the DAO
            return new LinkedHashSet<>(mFilterItemIds);
        }
        return null;
    }

    /**
     * Resolves the FULL id set matching the CURRENT query state with NO
     * page limit - the bulk-action select-all's source of truth. Branches
     * exactly like {@link #refresh()}: search mode reuses the
     * {@link #resolveSearchItemIds} union (with the same deep-link
     * retention) and post-filters it through the fetched states; otherwise
     * the archived side or the extracted loadItems() filter core is
     * resolved to ids, with the plain path's LIMIT query replaced by the
     * archive-aware {@link ItemDao#findAllItemIds}. Returns a
     * LinkedHashSet-backed list (deduplicated, stable order: sort order for
     * the state-filtered paths, rowid order for the plain archive-side
     * fetches).
     */
    public Single<List<Long>> getAllMatchingItemIds() {
        return Single.fromCallable(() -> {
            if (isSearching()) {
                Set<Long> itemIds = resolveSearchItemIds(mSearch);
                if (itemIds.isEmpty()) {
                    return new ArrayList<Long>();
                }
                return filterByArchiveModeToIds(itemIds);
            }
            return resolveNonSearchMatchingItemIds();
        }).subscribeOn(Schedulers.from(mExecutorService));
    }

    /**
     * The non-search side of {@link #getAllMatchingItemIds()}: the
     * extracted {@link #loadItems()} id-resolution core with the plain
     * path's LIMIT query replaced by the unbounded archive-aware id list.
     */
    private List<Long> resolveNonSearchMatchingItemIds() {
        if (mArchivedOnly) {
            // archived-items page: archived rows only (the filters the
            // active page applies are loadItems-invisible here too)
            return new ArrayList<>(new LinkedHashSet<>(mItemDao.findAllItemIds(true)));
        }
        Set<Long> scopedItemIds = resolveFilterScopedItemIds();
        if (scopedItemIds != null) {
            // an empty match (or an empty intersection) filters everything
            // out; Room's IN () throws on an empty list, so short-circuit
            // without touching the DAO
            if (scopedItemIds.isEmpty()) {
                return new ArrayList<>();
            }
            // the filter unions are archive-unfiltered by design, so the
            // archive post-filter must run here too - same contract as
            // loadItems()
            return filterByArchiveModeToIds(scopedItemIds);
        }
        return new ArrayList<>(new LinkedHashSet<>(mItemDao.findAllItemIds(false)));
    }

    /**
     * Applies {@link #filterByArchiveMode(List)} to an id set by fetching
     * the states (chunked, user-data-sized union) and mapping the
     * surviving ones back to ids - the archive boundary of the union
     * queries is the caller's post-filter, and the flag needed for it
     * lives on the states, not the ids.
     */
    private List<Long> filterByArchiveModeToIds(Set<Long> itemIds) {
        List<ItemState> itemStates = filterByArchiveMode(
                mItemDao.findItemStatesByIdsChunked(new ArrayList<>(itemIds), mQueryOrderBy));
        Set<Long> matchingItemIds = new LinkedHashSet<>();
        for (ItemState itemState : itemStates) {
            matchingItemIds.add(itemState.getItemId());
        }
        return new ArrayList<>(matchingItemIds);
    }

    public ArrayList<ItemState> getAllItems() {
        return mItemStatesSubject.getValue();
    }

    public Flowable<ArrayList<ItemState>> getItemsFlow() {
        return Flowable.fromObservable(mItemStatesEmitter, BackpressureStrategy.BUFFER);
    }

    public Flowable<Boolean> getLoadingFlow() {
        return Flowable.fromObservable(mIsLoadingEmitter, BackpressureStrategy.BUFFER);
    }

    private void resetPage() {
        mLimit = 100;
    }

    /**
     * Optional item-ID-set filter (filtered items-list mode). Null clears the
     * filter and restores normal behavior; an EMPTY list filters everything
     * out. A defensive copy is stored so later caller-side mutations cannot
     * leak into an in-flight load. Callers refresh after changing it.
     */
    public void setItemFilter(List<Long> filterItemIds) {
        if (filterItemIds == null) {
            mFilterItemIds = null;
        } else {
            mFilterItemIds = new ArrayList<>(filterItemIds);
        }
    }

    /**
     * Current item-ID-set filter (null when no filtered mode is active —
     * including after an in-place chip dismissal cleared it); a defensive
     * copy so caller-side mutations cannot leak into this cmd.
     */
    public List<Long> getItemFilter() {
        return mFilterItemIds == null ? null : new ArrayList<>(mFilterItemIds);
    }

    /**
     * Expands the selected location ids to include every DESCENDANT
     * (filtering by "Kitchen" must also match items in "Kitchen > Fridge").
     * One {@code findAll()} per load/search call plus an in-memory tree
     * walk (shared {@link ItemLocationPaths#expandWithDescendants} so the
     * dashboard's locations row cannot drift from this filter's notion of
     * a subtree): location counts are small (user-created rows, no bulk
     * import path), so this is cheaper than a recursive SQL CTE and needs
     * no new DAO query. Computed once per load/search call (the callers'
     * refresh cadence), not cached across calls.
     */
    private List<Long> expandLocationIdsWithDescendants() {
        return ItemLocationPaths.expandWithDescendants(
                mItemLocationDao.findAll(), mFilterLocationIds);
    }

    /**
     * Optional tag filter (see {@link #mFilterTags}); null or an EMPTY
     * collection clears the filter and restores normal behavior. A defensive
     * copy is stored so later caller-side mutations cannot leak into an
     * in-flight load. Callers refresh after changing it.
     */
    public void setFilterTags(Collection<String> filterTags) {
        if (filterTags == null || filterTags.isEmpty()) {
            mFilterTags = null;
        } else {
            mFilterTags = new LinkedHashSet<>(filterTags);
        }
    }

    /**
     * Switches how {@link #mFilterTags} combine (see
     * {@link #mFilterTagsMatchAll}); callers refresh after changing it.
     */
    public void setFilterTagsMatchAll(boolean filterTagsMatchAll) {
        mFilterTagsMatchAll = filterTagsMatchAll;
    }

    /**
     * Current tag-combination mode (see {@link #mFilterTagsMatchAll}); the
     * hosting page re-shows it as the filter picker's initial toggle state.
     */
    public boolean isFilterTagsMatchAll() {
        return mFilterTagsMatchAll;
    }

    /**
     * Resolves the active tag filter to its item-id set: OR mode unions the
     * ids carrying ANY selected tag (one chunked DAO call), AND mode
     * (match-all) intersects the PER-TAG id sets — {@code findItemIdsByTags}
     * unions its input by design, so the intersection is built by querying
     * one tag at a time and retaining (an early exit once a set empties
     * keeps a no-overlap pair from querying the remaining tags). The result
     * is archive-unfiltered like every other scope union; the callers'
     * post-filter owns the archive boundary. Locations are deliberately
     * excluded from the AND (see {@link #mFilterTagsMatchAll}).
     */
    private List<Long> resolveTagFilterItemIds() {
        List<String> tags = new ArrayList<>(mFilterTags);
        if (!mFilterTagsMatchAll) {
            return mItemDao.findItemIdsByTags(tags);
        }
        Set<Long> intersection = null;
        for (String tag : tags) {
            Set<Long> perTagItemIds = new LinkedHashSet<>(
                    mItemDao.findItemIdsByTags(Collections.singletonList(tag)));
            if (intersection == null) {
                intersection = perTagItemIds;
            } else {
                intersection.retainAll(perTagItemIds);
            }
            if (intersection.isEmpty()) {
                break;
            }
        }
        return intersection == null ? new ArrayList<>() : new ArrayList<>(intersection);
    }

    /**
     * Optional location filter (see {@link #mFilterLocationIds}); null or an
     * EMPTY collection clears the filter and restores normal behavior. A
     * defensive copy is stored so later caller-side mutations cannot leak
     * into an in-flight load. Callers refresh after changing it.
     */
    public void setFilterLocationIds(Collection<Long> filterLocationIds) {
        if (filterLocationIds == null || filterLocationIds.isEmpty()) {
            mFilterLocationIds = null;
        } else {
            mFilterLocationIds = new LinkedHashSet<>(filterLocationIds);
        }
    }

    /**
     * Current location filter selection (null when no location filter is
     * active); a defensive copy so caller-side mutations cannot leak into
     * this cmd.
     */
    public LinkedHashSet<Long> getFilterLocationIds() {
        return mFilterLocationIds == null ? null : new LinkedHashSet<>(mFilterLocationIds);
    }

    /**
     * Current tag filter selection (null when no tag filter is active); a
     * defensive copy so caller-side mutations cannot leak into this cmd.
     */
    public LinkedHashSet<String> getFilterTags() {
        return mFilterTags == null ? null : new LinkedHashSet<>(mFilterTags);
    }

    /**
     * Switches this cmd between the active list (false) and the archived
     * list (true), see {@link #mArchivedOnly}. Must be set before the first
     * refresh; no refresh is triggered here.
     */
    public void setArchivedOnly(boolean archivedOnly) {
        mArchivedOnly = archivedOnly;
    }

    /**
     * Keeps only the rows matching this cmd's archive side: active mode
     * drops archived rows, archived mode keeps archived rows only. Applied
     * to search results in BOTH modes because the tag- and location-search
     * unions ({@code searchItemTag} / {@code searchItemLocation}) are
     * unfiltered by design.
     */
    private List<ItemState> filterByArchiveMode(List<ItemState> itemStates) {
        if (itemStates.isEmpty()) {
            return itemStates;
        }
        List<ItemState> filtered = new ArrayList<>(itemStates.size());
        for (ItemState itemState : itemStates) {
            if (itemState.isArchived() == mArchivedOnly) {
                filtered.add(itemState);
            }
        }
        return filtered;
    }

    public void refreshWithItemId(long itemId) {
        executeLoad(() -> new ArrayList<>(
                mItemDao.findItemStatesByIds(Collections.singletonList(itemId), mQueryOrderBy)
        ));
    }

    private void orderItem(ItemDao.QueryOrderBy queryOrderBy) {
        mQueryOrderBy = queryOrderBy;
        refresh();
    }

    public void orderItemByExpiredTimeDate() {
        orderItem(ItemDao.QueryOrderBy.EXPIRED_DATE_TIME_ASC);
    }

    public void orderItemByExpiredDateTimeDesc() {
        orderItem(ItemDao.QueryOrderBy.EXPIRED_DATE_TIME_DESC);
    }

    public void orderItemByUpdatedDateTime() {
        orderItem(ItemDao.QueryOrderBy.UPDATED_DATE_TIME_ASC);
    }

    public void orderItemByUpdatedDateTimeDesc() {
        orderItem(ItemDao.QueryOrderBy.UPDATED_DATE_TIME_DESC);
    }

    public void orderItemByCreatedDateTime() {
        orderItem(ItemDao.QueryOrderBy.CREATED_DATE_TIME_ASC);
    }

    public void orderItemByCreatedDateTimeDesc() {
        orderItem(ItemDao.QueryOrderBy.CREATED_DATE_TIME_DESC);
    }

    public void orderItemByTag() {
        orderItem(ItemDao.QueryOrderBy.TAG_ASC);
    }

    public void orderItemByTagDesc() {
        orderItem(ItemDao.QueryOrderBy.TAG_DESC);
    }

    public void resetOrder() {
        orderItem(null);
    }
}
