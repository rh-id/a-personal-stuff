package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.view.MenuItem;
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
import java.util.concurrent.ExecutorService;

import co.rh.id.lib.rx3_utils.subject.SerialBehaviorSubject;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.ui.component.item.ItemListSV;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.component.AppBarSV;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.SelectionPage;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavPopCallback;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

public class ItemsPage extends StatefulView<Activity> implements RequireComponent<Provider>, NavPopCallback<Activity>, Toolbar.OnMenuItemClickListener {

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient AppNotificationHandler mAppNotificationHandler;
    private transient RxDisposer mRxDisposer;
    private transient SettingsSharedPreferences mSettingsSharedPreferences;
    private transient QueryItemCmd mQueryItemCmd;
    private transient ItemChangeNotifier mItemChangeNotifier;


    @NavInject
    private AppBarSV mAppBarSV;
    @NavInject
    private ItemListSV mItemListSV;
    private SerialBehaviorSubject<Integer> mSelectedSort;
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
        mAppNotificationHandler = mSvProvider.get(AppNotificationHandler.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mSettingsSharedPreferences = mSvProvider.get(SettingsSharedPreferences.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mItemChangeNotifier = mSvProvider.get(ItemChangeNotifier.class);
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
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mAppBarSV.dispose(activity);
        mAppBarSV = null;
        mFilterChipsScrollView = null;
        mFilterChipGroup = null;
        mFilterItemChip = null;
        mLocationPaths = null;
        mItemListSV.dispose(activity);
        mItemListSV = null;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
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
