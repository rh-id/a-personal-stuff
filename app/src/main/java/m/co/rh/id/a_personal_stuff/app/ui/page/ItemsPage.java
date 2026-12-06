package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.view.Menu;
import android.view.MenuItem;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.core.content.ContextCompat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

import androidx.appcompat.widget.Toolbar;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import co.rh.id.lib.rx3_utils.subject.SerialBehaviorSubject;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.AddItemsTagsCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.ArchiveItemsCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemsCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.RemoveItemsTagsCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.SetItemsLocationCmd;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.ui.component.item.ItemListSV;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.component.AppBarSV;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.SelectionPage;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavOnRouteChangedListener;
import m.co.rh.id.anavigator.component.NavPopCallback;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;

public class ItemsPage extends StatefulView<Activity> implements RequireComponent<Provider>, NavPopCallback<Activity>, Toolbar.OnMenuItemClickListener {

    private static final String TAG = ItemsPage.class.getName();

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient ILogger mLogger;
    private transient AppNotificationHandler mAppNotificationHandler;
    private transient RxDisposer mRxDisposer;
    private transient SettingsSharedPreferences mSettingsSharedPreferences;
    private transient QueryItemCmd mQueryItemCmd;
    private transient ItemChangeNotifier mItemChangeNotifier;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient DeleteItemsCmd mDeleteItemsCmd;
    private transient ArchiveItemsCmd mArchiveItemsCmd;
    private transient SetItemsLocationCmd mSetItemsLocationCmd;
    private transient AddItemsTagsCmd mAddItemsTagsCmd;
    private transient RemoveItemsTagsCmd mRemoveItemsTagsCmd;


    @NavInject
    private AppBarSV mAppBarSV;
    @NavInject
    private ItemListSV mItemListSV;
    private SerialBehaviorSubject<Integer> mSelectedSort;
    /**
     * The active selection contextual action bar, null when selection is
     * off. View-layer state: after process death the selection itself
     * (flag + checked ids) is restored from the serialized ItemListSV and
     * createView re-opens the bar from it.
     */
    private transient ActionMode mActionMode;
    private transient ActionMode.Callback mActionModeCallback;
    private transient ViewGroup mContainerAppBar;
    /**
     * Whether the current ActionMode.finish() is the pre-push suppression
     * (see {@link #suppressActionModeForPush()}): the bar closes but the
     * selection SURVIVES (flag + checked ids stay in ItemListSV) until the
     * pushed page pops and the route-changed listener re-opens the bar.
     * A user dismissal (back arrow / back key / action applied) finishes
     * with the flag unset and exits the selection normally.
     */
    private transient boolean mSuppressSelectionExit;
    /**
     * Route-change listener that re-opens the selection bar whenever this
     * page is the CURRENT top route with a surviving selection and no bar:
     * covers pop-from-picker (result or cancel), action-applied-then-pop
     * and the buried process-death restore (see createView). Transient
     * like every view callback; re-registered in createView, removed in
     * dispose.
     */
    private transient NavOnRouteChangedListener mRouteChangedListener;
    private transient HorizontalScrollView mFilterChipsScrollView;
    private transient ChipGroup mFilterChipGroup;
    private transient Chip mFilterItemChip;
    /**
     * id → breadcrumb PATH ("Kitchen > Fridge") for the location filter
     * chips' labels, fetched via {@link QueryItemCmd#findLocationPaths()}
     * and refreshed on the location flows (the list itself only needs ids;
     * the chips render paths, so two locations sharing a name stay
     * distinguishable).
     */
    private transient Map<Long, String> mLocationPaths;

    public ItemsPage() {
        mAppBarSV = new AppBarSV(R.menu.page_items);
        mItemListSV = new ItemListSV();
        mSelectedSort = new SerialBehaviorSubject<>(0);
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mLogger = mSvProvider.get(ILogger.class);
        mAppNotificationHandler = mSvProvider.get(AppNotificationHandler.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mSettingsSharedPreferences = mSvProvider.get(SettingsSharedPreferences.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mItemChangeNotifier = mSvProvider.get(ItemChangeNotifier.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mDeleteItemsCmd = mSvProvider.get(DeleteItemsCmd.class);
        mArchiveItemsCmd = mSvProvider.get(ArchiveItemsCmd.class);
        mSetItemsLocationCmd = mSvProvider.get(SetItemsLocationCmd.class);
        mAddItemsTagsCmd = mSvProvider.get(AddItemsTagsCmd.class);
        mRemoveItemsTagsCmd = mSvProvider.get(RemoveItemsTagsCmd.class);
        mActionModeCallback = new ItemsActionModeCallback();
        mRxDisposer.add("provideComponent_onSelectedSortChanged",
                mSelectedSort.getSubject()
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .subscribe(integer -> {
                            switch (integer) {
                                case 1:
                                    mItemListSV.orderItemByExpiredTimeDate();
                                    break;
                                case 2:
                                    mItemListSV.orderItemByExpiredDateTimeDesc();
                                    break;
                                case 3:
                                    mItemListSV.orderItemByUpdatedDateTime();
                                    break;
                                case 4:
                                    mItemListSV.orderItemByUpdatedDateTimeDesc();
                                    break;
                                case 5:
                                    mItemListSV.orderItemByCreatedDateTime();
                                    break;
                                case 6:
                                    mItemListSV.orderItemByCreatedDateTimeDesc();
                                    break;
                                case 7:
                                    mItemListSV.orderItemByTag();
                                    break;
                                case 8:
                                    mItemListSV.orderItemByTagDesc();
                                    break;
                                default:
                                    mItemListSV.resetOrderItem();
                            }
                        })
        );
    }

    @Override
    protected void initState(Activity activity) {
        super.initState(activity);
        Args args = Args.of(mNavRoute);
        if (args == null) {
            return;
        }
        if (args.itemId != null) {
            if (args.itemName != null) {
                // filtered mode: the list shows only this item; the filter chip
                // (created in createView) offers the way back to the full list
                mItemListSV.setItemFilter(Collections.singletonList(args.itemId));
                mItemListSV.refresh();
            } else {
                mItemListSV.showItemId(args.itemId);
            }
        } else if (args.itemIds != null) {
            // filtered mode: the list shows only these items; the filter chip
            // (created in createView) offers the way back to the full list
            mItemListSV.setItemFilter(args.itemIds);
            mItemListSV.refresh();
        }
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_items, container, false);
        mAppBarSV.setTitle(activity.getString(R.string.title_items));
        mAppBarSV.setMenuItemClick(this);
        ViewGroup containerAppBar = rootLayout.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, containerAppBar));
        mContainerAppBar = containerAppBar;
        // route-change hook: re-opens the selection bar when this page
        // becomes the top route with a surviving selection (pop-from-picker
        // or process-death restore that left us buried). Registered after
        // mContainerAppBar so an early delivery still has the views it
        // touches; removed in dispose.
        mRouteChangedListener = (previousRoute, newRoute) -> reopenActionModeWhenTop();
        mNavigator.addOnRouteChangedListener(mRouteChangedListener);
        // the selection contextual action bar follows the list's selection
        // count: the first count>0 opens it, every update refreshes the
        // title, zero closes it (an external batch event emptied the
        // selection). Wired before the list's subscriptions so a restored
        // selection that prunes mid-build still reaches the page.
        mItemListSV.setOnSelectionChanged(count ->
                onSelectionChanged(activity, count));
        mFilterChipsScrollView = rootLayout.findViewById(R.id.scroll_filter_chips);
        mFilterChipGroup = rootLayout.findViewById(R.id.chip_group_filter);
        mFilterItemChip = rootLayout.findViewById(R.id.chip_filter_item);
        Args args = Args.of(mNavRoute);
        // deep-link filtered modes hide the Filter menu entry while the
        // pin is live (the onMenuItemClick guard below stays as defense,
        // e.g. against a stale menu after a mode swap)
        updateFilterMenuVisibility();
        if (args != null && args.itemId != null && args.itemName != null) {
            mFilterItemChip.setText(args.itemName);
            mFilterItemChip.setVisibility(View.VISIBLE);
        } else if (args != null && args.itemIds != null && args.filterLabel != null) {
            mFilterItemChip.setText(args.filterLabel);
            mFilterItemChip.setVisibility(View.VISIBLE);
        }
        mFilterItemChip.setOnCloseIconClickListener(v -> {
            mItemListSV.setItemFilter(null);
            mItemListSV.refresh();
            mFilterItemChip.setVisibility(View.GONE);
            refreshFilterChipRow();
            // dismissing the chip returns the page to normal-mode behavior
            // IN PLACE (no recreation), so the hidden Filter entry must come
            // back with it
            updateFilterMenuVisibility();
        });
        // tag/location chips are rebuilt from the list's state so they stay
        // a view over the cmd's filter (an empty state collapses the whole
        // row); the paths map fetch below re-renders them once landed
        refreshLocationPathsAndChips();
        refreshFilterChips();
        // An import emits itemAdded per row (carrying the restored
        // ItemLocation) but NO location events by design, so a location
        // restored by an import would stay missing from the paths map behind
        // the chips until the next location mutation; refetch on located
        // item additions - the keyed RxDisposer pipeline is latest-wins, so
        // an import burst refetches once instead of stacking N fetches.
        mRxDisposer.add("createView_onItemAdded",
                mItemChangeNotifier.getAddedItemFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            if (itemState.getItemLocation() != null) {
                                refreshLocationPathsAndChips();
                            }
                        }));
        mRxDisposer.add("createView_onItemLocationUpdated",
                mItemChangeNotifier.getUpdatedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation -> refreshLocationPathsAndChips()));
        mRxDisposer.add("createView_onItemLocationAdded",
                mItemChangeNotifier.getAddedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation -> refreshLocationPathsAndChips()));
        mRxDisposer.add("createView_onItemLocationDeleted",
                mItemChangeNotifier.getDeletedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(deletedLocation -> {
                            // a deleted location can no longer match anything,
                            // so drop it from the active filter instead of
                            // leaving a zombie chip behind
                            LinkedHashSet<Long> remaining =
                                    mItemListSV.getFilterLocationIds();
                            if (remaining != null
                                    && remaining.remove(deletedLocation.id)) {
                                applyLocationFilter(remaining.isEmpty()
                                        ? null : remaining);
                            }
                            refreshLocationPathsAndChips();
                        }));
        mRxDisposer.add("createView_itemViewModeChanged",
                mSettingsSharedPreferences.getItemViewModeFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(mode -> mAppBarSV.setMenuItemTitle(R.id.menu_view_mode,
                                mode == SettingsSharedPreferences.ITEM_VIEW_MODE_COMPACT
                                        ? R.string.title_view_mode_detailed
                                        : R.string.title_view_mode_compact)));
        ViewGroup containerContent = rootLayout.findViewById(R.id.container_content);
        containerContent.addView(mItemListSV.buildView(activity, containerAppBar));
        mRxDisposer.add("createView_onNotificationEvent",
                mAppNotificationHandler.getItemReminderFlow().observeOn(Schedulers.from(mExecutorService))
                        .subscribe(itemReminder -> mItemListSV.showItemId(itemReminder.itemId)));
        // process-death restore: the ItemListSV serializes the selection
        // flag + checked ids; the action bar itself is view-layer and is
        // re-opened here - at the END of createView, because
        // startSupportActionMode before content attach can return null.
        // ONLY when this page is the current top route: the navigator
        // rebuilds ALL stack pages bottom-to-top after a restore, so a page
        // buried under a picker/dialog must NOT open its bar here — the
        // route-changed listener opens it when the page becomes top.
        if (mItemListSV.isSelectionModeActive() && mActionMode == null
                && isCurrentTopRoute()) {
            mActionMode = startSelectionActionMode(activity);
        }
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        if (mNavigator != null && mRouteChangedListener != null) {
            mNavigator.removeOnRouteChangedListener(mRouteChangedListener);
            mRouteChangedListener = null;
        }
        if (mActionMode != null) {
            // the page is popping / the activity theme is rebuilding: close
            // the bar BEFORE the dispose logic so the list never wedges
            // behind a detached action mode (finish() routes through
            // onDestroyActionMode → exitSelectionMode → row cleanup)
            mActionMode.finish();
            mActionMode = null;
        }
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mAppBarSV.dispose(activity);
        mAppBarSV = null;
        mActionModeCallback = null;
        mContainerAppBar = null;
        mFilterChipsScrollView = null;
        mFilterChipGroup = null;
        mFilterItemChip = null;
        mLocationPaths = null;
        mItemListSV.dispose(activity);
        mItemListSV = null;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (mActionMode != null) {
            // the app bar is hidden while the action bar is up; swallow any
            // stale toolbar menu event so it can never fire underneath
            return true;
        }
        int id = item.getItemId();
        if (id == R.id.menu_add) {
            mNavigator.push(Routes.ITEM_DETAIL_PAGE);
        } else if (id == R.id.menu_archived) {
            mNavigator.push(Routes.ARCHIVED_ITEMS_PAGE);
        } else if (id == R.id.menu_sort) {
            ArrayList<Integer> integers = new ArrayList<>();
            integers.add(R.string.sort_by_default);
            integers.add(R.string.sort_by_expired_date_time_asc);
            integers.add(R.string.sort_by_expired_date_time_desc);
            integers.add(R.string.sort_by_updated_date_time_asc);
            integers.add(R.string.sort_by_updated_date_time_desc);
            integers.add(R.string.sort_by_created_date_time_asc);
            integers.add(R.string.sort_by_created_date_time_desc);
            integers.add(R.string.sort_by_tag_asc);
            integers.add(R.string.sort_by_tag_desc);
            mNavigator.push(Routes.COMMON_SELECTION, SelectionPage.Args.with(mSelectedSort.getValue(), integers),
                    this);
        } else if (id == R.id.menu_filter) {
            // the same live-mode predicate the menu's visibility uses (see
            // isDeepLinkFilteredMode()): while the deep-link pin is live
            // the chip already pins the shown item set, so a tag/location
            // filter on top could only intersect it away - keep the entry
            // a no-op there; once the chip is dismissed (pin cleared in
            // place) the push below opens the filter page over the
            // normal-mode list with the live filter state
            if (isDeepLinkFilteredMode()) {
                return false;
            }
            mNavigator.push(Routes.ITEM_FILTER_PAGE,
                    ItemFilterPage.Args.with(mItemListSV.getFilterTags(),
                            mItemListSV.getFilterLocationIds(),
                            mItemListSV.isFilterTagsMatchAll()), this);
        } else if (id == R.id.menu_view_mode) {
            toggleViewMode();
        }
        return false;
    }

    /**
     * Flip between detailed and compact item cards. The selected mode is
     * persisted and pushed to {@link ItemListSV} via the settings flow; the menu
     * label is kept in sync by the flow subscription in createView.
     */
    private void toggleViewMode() {
        boolean nowCompact = mSettingsSharedPreferences.getItemViewMode()
                != SettingsSharedPreferences.ITEM_VIEW_MODE_COMPACT;
        mSettingsSharedPreferences.setItemViewMode(
                nowCompact ? SettingsSharedPreferences.ITEM_VIEW_MODE_COMPACT
                        : SettingsSharedPreferences.ITEM_VIEW_MODE_DETAILED);
    }

    /**
     * Syncs the Filter menu entry with the page's CURRENT filter mode
     * ({@link #isDeepLinkFilteredMode()}): hidden while the deep-link pin
     * is live (a tag/location filter on top could only intersect it away),
     * shown in normal mode - including after a chip dismissal, which is
     * why the live cmd state decides instead of the frozen route args.
     * createView runs this once; the deep-link chip's close listener runs
     * it again because dismissing the chip clears the item filter IN PLACE
     * - the page becomes normal-mode behavior without being recreated, so
     * the hidden entry must come back with it.
     */
    private void updateFilterMenuVisibility() {
        mAppBarSV.setMenuItemVisible(R.id.menu_filter, !isDeepLinkFilteredMode());
    }

    /**
     * Whether the page is CURRENTLY in a deep-link filtered mode: the
     * frozen route args carry a deep-link pin AND the live cmd still holds
     * it. The live cmd state is the source of truth because the chip-close
     * listener clears the pin IN PLACE (setItemFilter(null) without page
     * recreation, while the route args keep naming the deep-link), so this
     * stays false after a chip dismissal. Shared by the Filter menu's
     * VISIBILITY and its CLICK GUARD so the two can never disagree about
     * the mode.
     */
    private boolean isDeepLinkFilteredMode() {
        Args args = Args.of(mNavRoute);
        return args != null
                && ((args.itemId != null && args.itemName != null) || args.itemIds != null)
                && mItemListSV.getItemFilter() != null;
    }

    /**
     * Applies the filter picker's tag result (null/empty = clear the tag
     * filter) and refreshes the list; the chips re-derive from the
     * ItemListSV's state so they stay a view over the cmd's filter.
     */
    private void applyTagFilter(Collection<String> tags) {
        if (tags == null || tags.isEmpty()) {
            mItemListSV.clearFilterTags();
        } else {
            mItemListSV.setFilterTags(tags);
        }
        mItemListSV.refresh();
        refreshFilterChips();
    }

    /**
     * Applies the filter picker's location result (null/empty = clear the
     * location filter) and refreshes the list; the chips re-derive from the
     * ItemListSV's state like the tag chips. PagedItemCmd expands the ids
     * to their descendants at query time, so picking a parent covers its
     * whole subtree.
     */
    private void applyLocationFilter(Collection<Long> locationIds) {
        if (locationIds == null || locationIds.isEmpty()) {
            mItemListSV.clearFilterLocationIds();
        } else {
            mItemListSV.setFilterLocationIds(locationIds);
        }
        mItemListSV.refresh();
        refreshFilterChips();
    }

    /**
     * Refetches the id→path map behind the location chips' labels, then
     * re-renders the chips (a rename or re-parent changes labels without
     * touching the filter itself).
     */
    private void refreshLocationPathsAndChips() {
        mRxDisposer.add("createView_refetchLocationPaths",
                mQueryItemCmd.findLocationPaths()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(locationPaths -> {
                            mLocationPaths = locationPaths;
                            refreshFilterChips();
                        }));
    }

    /**
     * Rebuilds the dynamic tag + location chips around the fixed
     * single-item chip, then re-evaluates the row's visibility (collapses
     * when neither filter is present - see the layout comment).
     */
    private void refreshFilterChips() {
        LinkedHashSet<String> filterTags = mItemListSV.getFilterTags();
        LinkedHashSet<Long> filterLocationIds = mItemListSV.getFilterLocationIds();
        for (int i = mFilterChipGroup.getChildCount() - 1; i >= 0; i--) {
            View child = mFilterChipGroup.getChildAt(i);
            if (child.getId() != R.id.chip_filter_item) {
                mFilterChipGroup.removeView(child);
            }
        }
        if (filterTags != null) {
            for (String tag : filterTags) {
                mFilterChipGroup.addView(createTagChip(tag));
            }
        }
        if (filterLocationIds != null) {
            for (Long locationId : filterLocationIds) {
                mFilterChipGroup.addView(createLocationChip(locationId));
            }
        }
        refreshFilterChipRow();
    }

    /**
     * One dismissible entry chip per selected tag; closing it removes
     * exactly that tag and refreshes the list through the ItemListSV
     * passthrough (closing the last tag chip collapses back to the
     * unfiltered list).
     */
    private Chip createTagChip(String tag) {
        Chip chip = new Chip(mFilterChipGroup.getContext());
        chip.setId(View.generateViewId());
        chip.setText(tag);
        chip.setCheckable(false);
        chip.setCloseIconVisible(true);
        chip.setOnCloseIconClickListener(v -> {
            LinkedHashSet<String> remaining = mItemListSV.getFilterTags();
            if (remaining != null) {
                remaining.remove(tag);
            }
            applyTagFilter(remaining);
        });
        return chip;
    }

    /**
     * One dismissible entry chip per selected location, labeled with the
     * location's breadcrumb PATH (from the refreshed paths map; the raw id
     * is the placeholder while the first fetch is in flight). Closing it
     * removes exactly that id and refreshes the list through the ItemListSV
     * passthrough.
     */
    private Chip createLocationChip(Long locationId) {
        Chip chip = new Chip(mFilterChipGroup.getContext());
        chip.setId(View.generateViewId());
        String path = mLocationPaths == null ? null : mLocationPaths.get(locationId);
        chip.setText(path != null && !path.isEmpty() ? path : String.valueOf(locationId));
        chip.setChipIcon(ContextCompat.getDrawable(
                mFilterChipGroup.getContext(), R.drawable.ic_place_black));
        // day/night-aware icon tint (the drawable itself is untinted)
        chip.setChipIconTint(ContextCompat.getColorStateList(
                mFilterChipGroup.getContext(),
                m.co.rh.id.a_personal_stuff.base.R.color.daynight_black_white));
        chip.setCheckable(false);
        chip.setCloseIconVisible(true);
        chip.setOnCloseIconClickListener(v -> {
            LinkedHashSet<Long> remaining = mItemListSV.getFilterLocationIds();
            if (remaining != null) {
                remaining.remove(locationId);
            }
            applyLocationFilter(remaining);
        });
        return chip;
    }

    private void refreshFilterChipRow() {
        if (mFilterChipsScrollView == null) {
            return;
        }
        boolean anyFilterChip = mFilterItemChip.getVisibility() == View.VISIBLE
                || mItemListSV.getFilterTags() != null
                || mItemListSV.getFilterLocationIds() != null;
        mFilterChipsScrollView.setVisibility(anyFilterChip ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onPop(INavigator navigator, NavRoute navRoute, Activity activity, View currentView) {
        Serializable result = navRoute.getRouteResult();
        if (result instanceof Integer) {
            mSelectedSort.onNext((Integer) result);
        } else if (result instanceof ItemFilterPage.Result) {
            ItemFilterPage.Result filterResult = ItemFilterPage.Result.of(navRoute);
            if (filterResult != null) {
                mItemListSV.setFilterTagsMatchAll(filterResult.isMatchAllTags());
                applyTagFilter(filterResult.getTags());
                applyLocationFilter(filterResult.getLocationIds());
            }
        } else if (result instanceof LocationPickerPage.Result) {
            // bulk set-location pick: the checked ids are re-snapshotted at
            // pop time (the ItemListSV's serialized selection is the source
            // of truth, also across the process death that may have
            // happened while the picker was open)
            LocationPickerPage.Result locationResult = LocationPickerPage.Result.of(navRoute);
            if (locationResult != null && mItemListSV.isSelectionModeActive()) {
                List<Long> itemIds = new ArrayList<>(mItemListSV.getCheckedIdsSnapshot());
                Long locationId = locationResult.isCleared()
                        || locationResult.getPicked() == null
                        ? null : locationResult.getPicked().id;
                moveItems(itemIds, locationId);
            }
        } else if (result instanceof TagsMultiSelectPage.Result) {
            // bulk add/remove tags pick; the mode comes from the route's
            // (serialized) args, not from a page field, so a process death
            // while the picker was open cannot misroute the result
            TagsMultiSelectPage.Result tagsResult = TagsMultiSelectPage.Result.of(navRoute);
            TagsMultiSelectPage.Args tagsArgs = TagsMultiSelectPage.Args.of(navRoute.getRouteArgs());
            if (tagsResult != null && tagsArgs != null && mItemListSV.isSelectionModeActive()
                    && tagsResult.getTags() != null && !tagsResult.getTags().isEmpty()) {
                List<Long> itemIds = new ArrayList<>(mItemListSV.getCheckedIdsSnapshot());
                if (tagsArgs.isAddMode()) {
                    applyTagsToItems(itemIds, tagsResult.getTags(), true);
                } else {
                    applyTagsToItems(itemIds, tagsResult.getTags(), false);
                }
            }
        }
    }

    /**
     * Starts the selection contextual action bar with the current
     * selection count as its title; null when the window cannot host it
     * yet (e.g. startSupportActionMode before content attach) — callers
     * tolerate that and retry later.
     */
    private ActionMode startSelectionActionMode(Activity activity) {
        ActionMode actionMode = ((AppCompatActivity) activity)
                .startSupportActionMode(mActionModeCallback);
        if (actionMode != null) {
            int count = mItemListSV.getCheckedIdsSnapshot().size();
            actionMode.setTitle(activity.getResources()
                    .getQuantityString(R.plurals.plural_selected_count, count, count));
        }
        return actionMode;
    }

    /**
     * The overlay CAB inflates into the appcompat sub-decor as a plain
     * sibling of the content and measures its children with the theme's
     * actionBarSize. MainActivity consumes the window insets at the
     * content root (returning CONSUMED), so the bar never receives the
     * status/navigation insets that used to be padded into it and crush
     * its children to a sliver (the api36 half-cut CAB root cause) — no
     * per-page metric compensation is needed on any API level.
     */

    /**
     * Selection-count updates from {@link ItemListSV}: opens the action
     * bar on the first positive count, refreshes the title on every
     * update, closes it when a batch event emptied the selection. A null
     * start result (window not ready yet, e.g. a prune racing the
     * process-death restore) is tolerated — the restore at the end of
     * createView retries.
     */
    private void onSelectionChanged(Activity activity, int count) {
        if (count > 0) {
            if (mActionMode == null) {
                mActionMode = startSelectionActionMode(activity);
            }
            if (mActionMode != null) {
                mActionMode.setTitle(activity.getResources()
                        .getQuantityString(R.plurals.plural_selected_count, count, count));
            }
        } else if (mActionMode != null) {
            mActionMode.finish();
        }
    }

    /**
     * Whether this page is the navigator's CURRENT top route (StatefulView
     * identity). Guards every bar re-open: a buried page (picker/dialog
     * pushed over it, or the process-death restore that rebuilds all stack
     * pages bottom-to-top) must not raise its CAB over the page above it.
     */
    private boolean isCurrentTopRoute() {
        if (mNavigator == null) {
            return false;
        }
        NavRoute currentRoute = mNavigator.getCurrentRoute();
        return currentRoute != null && currentRoute.getStatefulView() == this;
    }

    /**
     * Route-change callback (fires on every push/pop/replace and once at
     * the END of a process-death restore): re-opens the selection bar when
     * this page is the top route with a surviving selection and no bar.
     * Covers pop-from-picker (result or cancel — AppCompat no longer eats
     * that first BACK, because the bar is finished BEFORE the push) and
     * the buried restore. Selection already exited → no-op.
     */
    private void reopenActionModeWhenTop() {
        if (mNavigator == null || mItemListSV == null || mActionMode != null
                || !mItemListSV.isSelectionModeActive()
                || mItemListSV.getCheckedIdsSnapshot().isEmpty() || !isCurrentTopRoute()) {
            return;
        }
        Activity activity = mNavigator.getActivity();
        if (activity == null) {
            return;
        }
        // DEFER the start: this callback can fire from INSIDE a BACK-press
        // dispatch (the pop re-opens the bar) — on Android 16 the gesture is
        // delivered as a predictive-back callback AND a legacy key event,
        // and appcompat's own key-event path (onBackPressed) would finish
        // the freshly re-opened bar in the same dispatch, closing it
        // instantly. Posting re-checks the guards after the dispatch
        // settles (dispose() may have run in between and nulled the page
        // fields) — the bar then opens and stays.
        activity.getWindow().getDecorView().post(() -> {
            if (mNavigator == null || mItemListSV == null || mActionModeCallback == null
                    || mActionMode != null || !mItemListSV.isSelectionModeActive()
                    || mItemListSV.getCheckedIdsSnapshot().isEmpty()
                    || !isCurrentTopRoute()) {
                return;
            }
            // re-resolve the activity: the captured one may be destroyed by
            // the time this posted runnable runs
            Activity deferredActivity = mNavigator.getActivity();
            if (deferredActivity == null) {
                return;
            }
            mActionMode = startSelectionActionMode(deferredActivity);
        });
    }

    /**
     * Finishes the contextual action bar WITHOUT exiting the selection,
     * before pushing a child page (pickers / the delete confirm dialog):
     * the support CAB is a decor-level view that would otherwise stay
     * visible over EVERY pushed page, and AppCompat consumes the first
     * BACK to finish an active CAB (pre-33 via the window callback, 33+
     * via its priority overlay callback) — so with the bar up the pushed
     * picker needed two BACK presses. ItemListSV keeps the selection
     * (flag + checked ids); the route-changed listener re-opens the bar
     * when this page is back on top.
     */
    private void suppressActionModeForPush() {
        if (mActionMode != null) {
            mSuppressSelectionExit = true;
            mActionMode.finish();
        }
    }

    /**
     * Closes the selection after a successful bulk action: the bar finish
     * routes through onDestroyActionMode → exitSelectionMode; the direct
     * exit is the fallback for a bar that is not (or no longer) showing.
     * Row updates arrive separately via the batch flows.
     */
    private void finishSelection() {
        if (mActionMode != null) {
            mActionMode.finish();
        } else {
            mItemListSV.exitSelectionMode();
        }
    }

    /**
     * Bulk move/clear location for the current selection ({@code locationId}
     * null = clear).
     */
    private void moveItems(List<Long> itemIds, Long locationId) {
        mRxDisposer.add("actionMode_moveItems",
                mSetItemsLocationCmd.move(itemIds, locationId)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((itemStates, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                finishSelection();
                            }
                        }));
    }

    /**
     * Bulk tag add/remove for the current selection.
     */
    private void applyTagsToItems(List<Long> itemIds, List<String> tags, boolean add) {
        Single<List<ItemState>> tagsSingle = add
                ? mAddItemsTagsCmd.add(itemIds, tags)
                : mRemoveItemsTagsCmd.remove(itemIds, tags);
        mRxDisposer.add(add ? "actionMode_addTags" : "actionMode_removeTags",
                tagsSingle.observeOn(AndroidSchedulers.mainThread())
                        .subscribe((itemStates, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                finishSelection();
                            }
                        }));
    }

    /**
     * Bulk archive/unarchive for the current selection (reversible, so
     * unlike delete there is NO confirmation dialog).
     */
    private void archiveItems(List<Long> itemIds, boolean unarchive) {
        Single<List<ItemState>> toggleSingle = unarchive
                ? mArchiveItemsCmd.unarchive(itemIds)
                : mArchiveItemsCmd.archive(itemIds);
        mRxDisposer.add(unarchive ? "actionMode_unarchiveItems" : "actionMode_archiveItems",
                toggleSingle.observeOn(AndroidSchedulers.mainThread())
                        .subscribe((itemStates, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                finishSelection();
                            }
                        }));
    }

    /**
     * Delete entry point: confirms with the COUNT first (the bulk delete
     * wipes every module's child data and is irreversible), same
     * confirm-dialog route as the per-card delete.
     */
    private void confirmDeleteItems(List<Long> itemIds) {
        Context context = mSvProvider.getContext();
        String title = context.getString(R.string.title_confirm_delete);
        String message = context.getResources()
                .getQuantityString(R.plurals.plural_confirm_delete_items,
                        itemIds.size(), itemIds.size());
        mNavigator.push(mNavExtDialogConfig.route_confirmDialog(),
                mNavExtDialogConfig.args_confirmDialog(title, message),
                (navigator, navRoute, activity, currentView) -> {
                    Boolean isDelete = mNavExtDialogConfig.result_confirmDialog(navRoute);
                    if (isDelete != null && isDelete) {
                        deleteItems(itemIds);
                    }
                });
    }

    private void deleteItems(List<Long> itemIds) {
        mRxDisposer.add("actionMode_deleteItems",
                mDeleteItemsCmd.delete(itemIds)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((itemStates, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                finishSelection();
                            }
                        }));
    }

    /**
     * The selection contextual action bar's callback (inner class of the
     * page: it dispatches against the page's commands and pushes with the
     * page as the restorable NavPopCallback). One menu file serves both
     * items pages - this one hides the archived-only unarchive action.
     */
    private class ItemsActionModeCallback implements ActionMode.Callback {

        @Override
        public boolean onCreateActionMode(ActionMode mode, Menu menu) {
            mode.getMenuInflater().inflate(R.menu.menu_action_mode_items, menu);
            menu.findItem(R.id.menu_action_unarchive).setVisible(false);
            // hide the app bar container for the duration: the theme's
            // overlay CAB floats over the content, so hiding the toolbar
            // lets the CAB occupy the toolbar's exact spot instead of
            // floating over the list (no inset shift either way)
            mContainerAppBar.setVisibility(View.GONE);
            return true;
        }

        @Override
        public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
            return false;
        }

        @Override
        public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
            int id = item.getItemId();
            Set<Long> checkedIds = mItemListSV.getCheckedIdsSnapshot();
            if (checkedIds.isEmpty()) {
                return true;
            }
            if (id == R.id.menu_action_select_all) {
                // the FULL matching id set for the current query state (no
                // page limit). It ERRORS on a DAO failure instead of
                // emitting an empty list - handled by keeping the current
                // selection
                mRxDisposer.add("actionMode_selectAll",
                        mItemListSV.getAllMatchingItemIds()
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe((itemIds, throwable) -> {
                                    if (throwable != null) {
                                        Throwable cause = throwable.getCause();
                                        if (cause == null) cause = throwable;
                                        mLogger.e(TAG, cause.getMessage(), cause);
                                    } else {
                                        mItemListSV.selectAll(itemIds);
                                    }
                                }));
            } else if (id == R.id.menu_action_set_location) {
                suppressActionModeForPush();
                mNavigator.push(Routes.ITEM_LOCATION_PICKER_PAGE,
                        LocationPickerPage.Args.pick(null), ItemsPage.this);
            } else if (id == R.id.menu_action_add_tags) {
                suppressActionModeForPush();
                mNavigator.push(Routes.ITEM_TAGS_MULTI_SELECT_PAGE,
                        TagsMultiSelectPage.Args.addTags(new ArrayList<>(checkedIds)),
                        ItemsPage.this);
            } else if (id == R.id.menu_action_remove_tags) {
                suppressActionModeForPush();
                mNavigator.push(Routes.ITEM_TAGS_MULTI_SELECT_PAGE,
                        TagsMultiSelectPage.Args.removeTags(new ArrayList<>(checkedIds)),
                        ItemsPage.this);
            } else if (id == R.id.menu_action_archive) {
                archiveItems(new ArrayList<>(checkedIds), false);
            } else if (id == R.id.menu_action_delete) {
                suppressActionModeForPush();
                confirmDeleteItems(new ArrayList<>(checkedIds));
            }
            return true;
        }

        @Override
        public void onDestroyActionMode(ActionMode mode) {
            mActionMode = null;
            if (mSuppressSelectionExit) {
                // the pre-push suppression finish: the selection SURVIVES
                // (flag + checked ids stay in ItemListSV) and the app-bar
                // container stays hidden — the route-changed listener
                // re-opens the bar when this page is back on top
                mSuppressSelectionExit = false;
                return;
            }
            mContainerAppBar.setVisibility(View.VISIBLE);
            mItemListSV.exitSelectionMode();
        }
    }

    public static class Args implements Serializable {
        public static Args showItem(long itemId) {
            Args args = new Args();
            args.itemId = itemId;
            return args;
        }

        /**
         * Filtered mode: the list shows only this item, with a clearable chip
         * displaying its name.
         */
        public static Args filtered(long itemId, String itemName) {
            Args args = new Args();
            args.itemId = itemId;
            args.itemName = itemName;
            return args;
        }

        /**
         * Filtered mode for an alert-driven selection: the list shows only
         * these items, with a clearable chip displaying the filter label.
         * A defensive copy is kept so a later caller-side mutation cannot
         * change what the page shows.
         */
        public static Args filtered(List<Long> itemIds, String label) {
            Args args = new Args();
            args.itemIds = new ArrayList<>(itemIds);
            args.filterLabel = label;
            return args;
        }

        static Args of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable arg = navRoute.getRouteArgs();
                if (arg instanceof Args) {
                    return (Args) arg;
                }
            }
            return null;
        }

        private Long itemId;
        private String itemName;
        /** Nullable — alert-filtered mode: the only items the list shows. */
        private List<Long> itemIds;
        /** Nullable — chip text for the alert-filtered mode. */
        private String filterLabel;
    }
}
