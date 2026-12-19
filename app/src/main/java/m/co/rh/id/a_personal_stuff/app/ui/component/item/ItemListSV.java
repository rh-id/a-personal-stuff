package m.co.rh.id.a_personal_stuff.app.ui.component.item;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import co.rh.id.lib.rx3_utils.subject.SerialBehaviorSubject;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.ArchiveItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.DuplicateItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.PagedItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemDetailPage;
import m.co.rh.id.a_personal_stuff.barcode.ui.NavBarcodeConfig;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.item_usage.provider.notifier.ItemUsageChangeNotifier;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;

public class ItemListSV extends StatefulView<Activity> implements RequireComponent<Provider>, ItemItemSV.OnItemEditClicked, ItemItemSV.OnItemDeleteClicked, ItemItemSV.OnItemDuplicateClicked, ItemItemSV.OnItemArchiveClicked, ItemItemSV.OnItemLongClicked, SwipeRefreshLayout.OnRefreshListener, View.OnClickListener {

    private static final String TAG = ItemListSV.class.getName();
    private static final int ORDER_BY_EXPIRED_DATE_TIME = 1;
    private static final int ORDER_BY_EXPIRED_DATE_TIME_DESC = 2;
    private static final int ORDER_BY_UPDATED_DATE_TIME = 3;
    private static final int ORDER_BY_UPDATED_DATE_TIME_DESC = 4;
    private static final int ORDER_BY_CREATED_DATE_TIME = 5;
    private static final int ORDER_BY_CREATED_DATE_TIME_DESC = 6;
    private static final int ORDER_BY_TAG = 7;
    private static final int ORDER_BY_TAG_DESC = 8;

    @NavInject
    private transient INavigator mNavigator;

    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient ILogger mLogger;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient NavBarcodeConfig mNavBarcodeConfig;
    private transient RxDisposer mRxDisposer;
    private transient ItemChangeNotifier mItemChangeNotifier;
    private transient ItemUsageChangeNotifier mItemUsageChangeNotifier;
    private transient PagedItemCmd mPagedItemCmd;
    private transient DeleteItemCmd mDeleteItemCmd;
    private transient ArchiveItemCmd mArchiveItemCmd;
    private transient DuplicateItemCmd mDuplicateItemCmd;
    private transient QueryItemCmd mQueryItemCmd;

    private transient ItemAdapter mItemRecyclerViewAdapter;
    private transient TextWatcher mSearchTextWatcher;
    private transient RecyclerView.OnScrollListener mItemsOnScrollListener;
    /**
     * The page-side selection counter (the contextual action bar's live
     * count). Transient like every view callback — the page re-attaches it
     * in createView and re-opens the bar from the restored mode flag.
     */
    private transient OnSelectionChanged mOnSelectionChanged;

    private boolean mSelectMode;
    private boolean mCheckMode;
    /**
     * Archived-lists mode: this list serves the ARCHIVED items (and its
     * archive button unarchives). False serves the active list.
     */
    private final boolean mArchivedMode;
    private Set<Long> mCheckedItemIds;
    /**
     * Whether bulk-selection mode is ACTIVE on this list (the plain
     * adapter's rows render a selection checkbox and card taps toggle
     * instead of pushing the detail page). Non-transient like
     * {@link #mCheckedItemIds}: the pair is the process-death restore
     * contract — the hosting page re-opens its action bar from the flag
     * and the restored checked ids.
     */
    private boolean mSelectionModeActive;
    private SerialBehaviorSubject<String> mSearchEditText;
    private SerialBehaviorSubject<String> mSearchString;
    private SerialBehaviorSubject<Long> mShowItemId;
    private SerialBehaviorSubject<Integer> mOrderByOption;

    public ItemListSV() {
        this(false, false);
    }

    public ItemListSV(boolean selectMode) {
        this(selectMode, false);
    }

    public ItemListSV(boolean selectMode, boolean checkMode) {
        this(selectMode, checkMode, false);
    }

    public ItemListSV(boolean selectMode, boolean checkMode, boolean archivedMode) {
        mSelectMode = selectMode;
        mCheckMode = checkMode;
        mArchivedMode = archivedMode;
        mCheckedItemIds = new LinkedHashSet<>();
        mSearchEditText = new SerialBehaviorSubject<>();
        mSearchString = new SerialBehaviorSubject<>();
        mShowItemId = new SerialBehaviorSubject<>();
        mOrderByOption = new SerialBehaviorSubject<>();
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mLogger = mSvProvider.get(ILogger.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mNavBarcodeConfig = mSvProvider.get(NavBarcodeConfig.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mItemChangeNotifier = mSvProvider.get(ItemChangeNotifier.class);
        mItemUsageChangeNotifier = mSvProvider.get(ItemUsageChangeNotifier.class);
        mPagedItemCmd = mSvProvider.get(PagedItemCmd.class);
        // must be set BEFORE the first refresh below: it decides which side
        // of the archive boundary this cmd's list serves
        mPagedItemCmd.setArchivedOnly(mArchivedMode);
        mPagedItemCmd.refresh();
        mDeleteItemCmd = mSvProvider.get(DeleteItemCmd.class);
        mArchiveItemCmd = mSvProvider.get(ArchiveItemCmd.class);
        mDuplicateItemCmd = mSvProvider.get(DuplicateItemCmd.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        // one initial fetch of the id→breadcrumb map behind the item cards'
        // location badges (kept fresh by the location-flow subscriptions in
        // createView); it rides on the main thread so the adapter sees it
        // before the first row bind
        mRxDisposer.add("provideComponent_findLocationPaths",
                mQueryItemCmd.findLocationPaths()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::applyLocationPaths));
        if (mCheckMode) {
            mItemRecyclerViewAdapter = new CheckableItemRecyclerViewAdapter(mPagedItemCmd, mNavigator, this, mCheckedItemIds);
        } else if (mSelectMode) {
            mItemRecyclerViewAdapter = new SelectableItemRecyclerViewAdapter(mPagedItemCmd, mNavigator, this);
        } else {
            // the LIVE checked-id set is handed to the adapter (same identity
            // contract as the check-mode adapter's mSelectedIds) so rows
            // created mid-selection bind the right checkmark
            ItemRecyclerViewAdapter adapter = new ItemRecyclerViewAdapter(mPagedItemCmd, this, this, this, this,
                    mCheckedItemIds, mNavigator, this);
            adapter.setOnItemLongClicked(this);
            if (mSelectionModeActive) {
                // process-death restore mid-selection: the flag serialized
                // with this SV, the (fresh) adapter's mRowSelectionMode did
                // not - and enterSelectionMode cannot re-push it (guarded by
                // the already-true flag), so re-assert here or the rows
                // never render selection chrome again
                adapter.setRowSelectionMode(true);
            }
            mItemRecyclerViewAdapter = adapter;
            SettingsSharedPreferences settings = mSvProvider.get(SettingsSharedPreferences.class);
            mRxDisposer.add("provideComponent_itemViewModeChanged",
                    settings.getItemViewModeFlow()
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe(mode ->
                                    adapter.setCompact(
                                            mode == SettingsSharedPreferences.ITEM_VIEW_MODE_COMPACT)));
        }
        mSearchTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                mSearchString.onNext(editable.toString());
            }
        };
        mItemsOnScrollListener = new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (!recyclerView.canScrollVertically(1) && newState == RecyclerView.SCROLL_STATE_IDLE) {
                    mPagedItemCmd.loadNextPage();
                }
            }
        };
        mRxDisposer.add("provideComponent_orderByChanged", mOrderByOption.getSubject()
                .subscribeOn(Schedulers.from(mExecutorService))
                .subscribe(integer -> {
                    switch (integer) {
                        case ORDER_BY_EXPIRED_DATE_TIME:
                            mPagedItemCmd.orderItemByExpiredTimeDate();
                            break;
                        case ORDER_BY_EXPIRED_DATE_TIME_DESC:
                            mPagedItemCmd.orderItemByExpiredDateTimeDesc();
                            break;
                        case ORDER_BY_UPDATED_DATE_TIME:
                            mPagedItemCmd.orderItemByUpdatedDateTime();
                            break;
                        case ORDER_BY_UPDATED_DATE_TIME_DESC:
                            mPagedItemCmd.orderItemByUpdatedDateTimeDesc();
                            break;
                        case ORDER_BY_CREATED_DATE_TIME:
                            mPagedItemCmd.orderItemByCreatedDateTime();
                            break;
                        case ORDER_BY_CREATED_DATE_TIME_DESC:
                            mPagedItemCmd.orderItemByCreatedDateTimeDesc();
                            break;
                        case ORDER_BY_TAG:
                            mPagedItemCmd.orderItemByTag();
                            break;
                        case ORDER_BY_TAG_DESC:
                            mPagedItemCmd.orderItemByTagDesc();
                            break;
                        default:
                            mPagedItemCmd.resetOrder();
                    }
                }));
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.list_item, container, false);
        EditText searchEditText = rootLayout.findViewById(R.id.edit_text_search);
        searchEditText.addTextChangedListener(mSearchTextWatcher);
        Button scanButton = rootLayout.findViewById(R.id.button_scan_barcode);
        if (mArchivedMode) {
            // the archived list is not a scanning target: scanning exists to
            // look up / add active stock, so hide the entry point entirely
            scanButton.setVisibility(View.GONE);
        }
        scanButton.setOnClickListener(this);
        SwipeRefreshLayout swipeRefreshLayout = rootLayout.findViewById(R.id.container_swipe_refresh_list);
        swipeRefreshLayout.setOnRefreshListener(this);
        RecyclerView recyclerView = rootLayout.findViewById(R.id.recyclerView);
        recyclerView.setAdapter(mItemRecyclerViewAdapter);
        recyclerView.addOnScrollListener(mItemsOnScrollListener);
        mRxDisposer.add("createView_onShowItemId",
                mShowItemId.getSubject()
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(itemId -> mPagedItemCmd.refreshWithItemId(itemId))
        );
        mRxDisposer.add("createView_onSearchEditTextChanged",
                mSearchEditText.getSubject()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(searchEditText::setText));
        mRxDisposer.add("createView_onSearch",
                mSearchString.getSubject().debounce(700, TimeUnit.MILLISECONDS)
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(search -> mPagedItemCmd.search(search)));
        mRxDisposer
                .add("createView_onItemRefreshed",
                        mPagedItemCmd.getItemsFlow()
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe(itemStates ->
                                        mItemRecyclerViewAdapter.notifyItemRefreshed())
                );
        mRxDisposer.add("createView_onItemLoading",
                mPagedItemCmd.getLoadingFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(swipeRefreshLayout::setRefreshing));
        mRxDisposer.add("createView_onItemAdded",
                mItemChangeNotifier.getAddedItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            // An import emits itemAdded per row regardless of its
                            // archived flag; only let rows matching THIS list's
                            // archive side into the adapter (main mode skips
                            // archived import rows, archived mode admits archived
                            // rows only). Mismatching rows arrive via refresh.
                            // The live-append additionally requires NO active
                            // narrowing filter — see shouldLiveAppend's javadoc
                            // for the widget tap-through repro it fixes; the
                            // location refetch below still runs for EVERY added
                            // row (the paths map needs it even when the row is
                            // not appended).
                            if (shouldLiveAppend(getItemFilter(), getFilterTags(),
                                    getFilterLocationIds(), mSearchString.getValue(),
                                    itemState.isArchived() == mArchivedMode)) {
                                mItemRecyclerViewAdapter.notifyItemAdded(itemState);
                                recyclerView.scrollToPosition(0);
                            }
                            // An import emits NO location events by design (see
                            // ImportCmd), so a location restored by an import
                            // would stay missing from the paths map behind the
                            // item cards' location badges until the next
                            // location mutation; refetch when the added row
                            // carries one. The keyed onLocationChanged pipeline
                            // is latest-wins, so an import burst refetches once
                            // (and refreshes the list once) instead of stacking
                            // N fetches.
                            if (itemState.getItemLocation() != null) {
                                onLocationChanged();
                            }
                        }));
        mRxDisposer.add("createView_onItemUpdated",
                mItemChangeNotifier.getUpdatedItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(mItemRecyclerViewAdapter::notifyItemUpdated));
        mRxDisposer.add("createView_onItemDeleted",
                mItemChangeNotifier.getDeletedItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            mItemRecyclerViewAdapter.notifyItemDeleted(itemState);
                            // same selection prune as the batch path: a
                            // single delete during an active selection must
                            // drop the id from the checked set too
                            pruneSelection(Collections.singletonList(itemState));
                        }));
        // Archive flips move a row ACROSS the archive boundary: the side the
        // row LEFT drops it in place (notifyItemDeleted), the side it entered
        // refreshes (so order/paging stay query-derived). NEVER routed through
        // getDeletedItemFlow - that flow wipes module child data.
        mRxDisposer.add("createView_onItemArchived",
                mItemChangeNotifier.getArchivedItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            if (mArchivedMode) {
                                mPagedItemCmd.refresh();
                            } else {
                                mItemRecyclerViewAdapter.notifyItemDeleted(itemState);
                            }
                        }));
        mRxDisposer.add("createView_onItemUnarchived",
                mItemChangeNotifier.getUnarchivedItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            if (mArchivedMode) {
                                mItemRecyclerViewAdapter.notifyItemDeleted(itemState);
                            } else {
                                mPagedItemCmd.refresh();
                            }
                        }));
        // BATCH mirrors of the singular flows above: a bulk operation emits
        // ONE payload carrying every affected state (rows not loaded are
        // ignored naturally by the find-based adapters). The archive pair
        // mirrors the singular boundary asymmetry: the side the rows LEFT
        // drops them in place, the side they ENTERED refreshes (so
        // order/paging stay query-derived). NEVER routed through the batch
        // deleted flow - that flow wipes module child data.
        mRxDisposer.add("createView_onItemsUpdated",
                mItemChangeNotifier.getUpdatedItemsFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(mItemRecyclerViewAdapter::notifyItemsUpdated));
        mRxDisposer.add("createView_onItemsDeleted",
                mItemChangeNotifier.getDeletedItemsFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemStates -> {
                            mItemRecyclerViewAdapter.notifyItemsDeleted(itemStates);
                            pruneSelection(itemStates);
                        }));
        mRxDisposer.add("createView_onItemsArchived",
                mItemChangeNotifier.getArchivedItemsFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemStates -> {
                            if (mArchivedMode) {
                                mPagedItemCmd.refresh();
                            } else {
                                mItemRecyclerViewAdapter.notifyItemsDeleted(itemStates);
                                pruneSelection(itemStates);
                            }
                        }));
        mRxDisposer.add("createView_onItemsUnarchived",
                mItemChangeNotifier.getUnarchivedItemsFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemStates -> {
                            if (mArchivedMode) {
                                mItemRecyclerViewAdapter.notifyItemsDeleted(itemStates);
                                pruneSelection(itemStates);
                            } else {
                                mPagedItemCmd.refresh();
                            }
                        }));
        mRxDisposer.add("createView_onItemTagDeleted",
                mItemChangeNotifier.getDeletedItemTagFlow()
                        .map(itemTag -> mQueryItemCmd.findItemStateByItemId(itemTag.itemId)
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState ->
                                mItemRecyclerViewAdapter.notifyItemUpdated(itemState)));
        mRxDisposer.add("createView_onItemTagAdded",
                mItemChangeNotifier.getAddedItemTagFlow()
                        .map(itemTag -> mQueryItemCmd.findItemStateByItemId(itemTag.itemId)
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState ->
                                mItemRecyclerViewAdapter.notifyItemUpdated(itemState)));
        // Location changes (rename/re-parent, delete, add) invalidate two
        // cached views over the data at once: the id→path map behind the
        // item cards' location badges (a rename would keep rendering the
        // old breadcrumb), and - when a location filter is active - the
        // list membership itself (a delete must un-match its former
        // members). A FULL cmd refresh instead of patching individual rows
        // keeps every derived view (badges, paths, the hosting page's
        // filter chips) consistent in one shot; location edits are rare,
        // hand-made actions, so the refetch cost is fine.
        mRxDisposer.add("createView_onItemLocationUpdated",
                mItemChangeNotifier.getUpdatedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation -> onLocationChanged()));
        mRxDisposer.add("createView_onItemLocationDeleted",
                mItemChangeNotifier.getDeletedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation -> onLocationChanged()));
        // added as well: cheap and rare, and it keeps the paths map (and so
        // the badges) ready for a location that just became reachable
        mRxDisposer.add("createView_onItemLocationAdded",
                mItemChangeNotifier.getAddedItemLocationFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation -> onLocationChanged()));
        mRxDisposer.add("createView_onItemImagesDeleted",
                mItemChangeNotifier.getDeletedItemImagesFlow()
                        .map(itemImages -> {
                            List<ItemState> updatedItemState = new ArrayList<>();
                            if (!itemImages.isEmpty()) {
                                Set<Long> itemIds = new LinkedHashSet<>();
                                for (ItemImage itemImage : itemImages) {
                                    itemIds.add(itemImage.itemId);
                                }
                                ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
                                List<Long> updatedItemIds = new ArrayList<>();
                                for (ItemState itemState : itemStates) {
                                    Long itemId = itemState.getItemId();
                                    if (itemIds.contains(itemId)) {
                                        updatedItemIds.add(itemId);
                                    }
                                }
                                updatedItemState = mQueryItemCmd.findItemStateByItemIds(updatedItemIds)
                                        .blockingGet();
                            }
                            return updatedItemState;
                        })
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemStates -> {
                            if (!itemStates.isEmpty()) {
                                for (ItemState itemState : itemStates) {
                                    mItemRecyclerViewAdapter.notifyItemUpdated(itemState);
                                }
                            }
                        }));
        mRxDisposer.add("createView_onItemImagesAdded",
                mItemChangeNotifier.getAddedItemImageFlow()
                        .map(itemImage -> mQueryItemCmd.findItemStateByItemIds(
                                        Collections.singletonList(itemImage.itemId))
                                .blockingGet().get(0))
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(mItemRecyclerViewAdapter::notifyItemUpdated));
        mRxDisposer.add("createView_onItemUsageAdded",
                mItemUsageChangeNotifier.getAddedItemUsageFlow()
                        .map(itemUsageState -> mQueryItemCmd
                                .findItemStateByItemId(itemUsageState.getItemId())
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> mItemRecyclerViewAdapter.notifyItemUpdated(itemState)));
        mRxDisposer.add("createView_onItemUsageUpdated",
                mItemUsageChangeNotifier.getUpdatedItemUsageFlow()
                        .map(itemUsageState -> mQueryItemCmd
                                .findItemStateByItemId(itemUsageState.getItemId())
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> mItemRecyclerViewAdapter.notifyItemUpdated(itemState)));
        mRxDisposer.add("createView_onItemUsageDeleted",
                mItemUsageChangeNotifier.getDeletedItemUsageFlow()
                        .map(itemUsageState -> mQueryItemCmd
                                .findItemStateByItemId(itemUsageState.getItemId())
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> mItemRecyclerViewAdapter.notifyItemUpdated(itemState)));
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        if (mItemRecyclerViewAdapter != null) {
            mItemRecyclerViewAdapter.dispose(activity);
            mItemRecyclerViewAdapter = null;
        }
    }

    @Override
    public void itemItemSv_onItemEditClicked(ItemState itemState) {
        if (mSelectionModeActive) {
            // bulk selection: the card tap is the selection toggle, not a
            // detail-page push
            toggleChecked(itemState.getItemId());
            return;
        }
        mNavigator.push(Routes.ITEM_DETAIL_PAGE, ItemDetailPage.Args.forUpdate(itemState.clone()));
    }

    /**
     * Long-press on a card — the ENTRY POINT into bulk selection: the
     * first long-press enters selection mode with that row pre-checked
     * (the page's count callback then opens the action bar); while
     * selection is already active it toggles the row like a tap.
     */
    @Override
    public void itemItemSv_onItemLongClicked(ItemState itemState) {
        if (!mSelectionModeActive) {
            enterSelectionMode(itemState.getItemId());
            return;
        }
        toggleChecked(itemState.getItemId());
    }

    /**
     * Toggles one id in the checked set, updates that row's checkmark and
     * notifies the page (the action bar's count).
     */
    private void toggleChecked(long itemId) {
        boolean checked = mCheckedItemIds.contains(itemId);
        if (checked) {
            mCheckedItemIds.remove(itemId);
        } else {
            mCheckedItemIds.add(itemId);
        }
        if (mItemRecyclerViewAdapter instanceof ItemRecyclerViewAdapter) {
            ((ItemRecyclerViewAdapter) mItemRecyclerViewAdapter)
                    .setRowsSelected(mCheckedItemIds);
        }
        notifySelectionChanged();
    }

    /**
     * Drops selection ids that a batch event invalidated (rows deleted or
     * archived/unarchived OUT of this side) and notifies the page — the
     * payloads carry the complete affected states, so the intersection
     * check needs no re-query. The page owns the action-bar exit: the
     * count callback dropping to zero is the only bridge it needs.
     */
    private void pruneSelection(List<ItemState> removedStates) {
        if (!mSelectionModeActive || removedStates == null || removedStates.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (ItemState itemState : removedStates) {
            if (mCheckedItemIds.remove(itemState.getItemId())) {
                changed = true;
            }
        }
        if (changed) {
            notifySelectionChanged();
        }
    }

    private void notifySelectionChanged() {
        if (mOnSelectionChanged != null) {
            mOnSelectionChanged.onSelectionChanged(mCheckedItemIds.size());
        }
    }

    @Override
    public void itemItemSv_onItemDeleteClicked(ItemState itemState) {
        Context context = mSvProvider.getContext();
        String title = context.getString(R.string.title_confirm_delete);
        String message = context.getString(R.string.confirm_delete_, itemState.getItemName());
        mNavigator.push(mNavExtDialogConfig.route_confirmDialog(),
                mNavExtDialogConfig.args_confirmDialog(title, message),
                (navigator, navRoute, activity, currentView) -> confirmDeleteItem(navRoute, itemState));
    }

    @Override
    public void itemItemSv_onItemDuplicateClicked(ItemState itemState) {
        Context context = mSvProvider.getContext();
        String title = context.getString(R.string.title_duplicate);
        String message = context.getString(R.string.progress_duplicate);
        // library progress dialog (a-navigator v0.0.75), same named-route
        // pattern as the confirm dialog above
        mNavigator.push(mNavExtDialogConfig.route_progressDialog(),
                mNavExtDialogConfig.args_progressDialog(title, message));
        mRxDisposer.add("duplicateItem",
                mDuplicateItemCmd.execute(itemState)
                        .observeOn(AndroidSchedulers.mainThread())
                        .doFinally(() -> mNavigator.pop())
                        .subscribe((duplicatedItemState, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, context.getString(R.string.success_duplicate_,
                                        duplicatedItemState.getItemName()));
                            }
                        }));
    }

    public void showItemId(long itemId) {
        mShowItemId.onNext(itemId);
    }

    /**
     * Optional item-ID-set filter for filtered items-list mode; null clears
     * (an EMPTY list filters everything out). Callers refresh after changing
     * it. UI stays in the hosting page.
     */
    public void setItemFilter(List<Long> filterItemIds) {
        mPagedItemCmd.setItemFilter(filterItemIds);
    }

    /**
     * Current item-ID-set filter (null when no filtered mode is active);
     * the hosting page reads it to detect an in-place transition out of
     * deep-link filtered mode.
     */
    public List<Long> getItemFilter() {
        return mPagedItemCmd.getItemFilter();
    }

    /**
     * Optional tag filter for the items list (OR semantics by default, see
     * {@link #setFilterTagsMatchAll(boolean)}); null or an EMPTY collection
     * clears it. Callers refresh after changing it. UI (the dismissible
     * chips) stays in the hosting page.
     */
    public void setFilterTags(Collection<String> filterTags) {
        mPagedItemCmd.setFilterTags(filterTags);
    }

    public void clearFilterTags() {
        mPagedItemCmd.setFilterTags(null);
    }

    /**
     * Switches how the tag filter combines (OR-union by default; true =
     * AND-intersection "match all tags"). Tags-only by design: locations
     * keep their OR semantics in both modes. Callers refresh after
     * changing it.
     */
    public void setFilterTagsMatchAll(boolean filterTagsMatchAll) {
        mPagedItemCmd.setFilterTagsMatchAll(filterTagsMatchAll);
    }

    /**
     * Current tag-combination mode; the hosting page re-shows it as the
     * filter picker's initial toggle state.
     */
    public boolean isFilterTagsMatchAll() {
        return mPagedItemCmd.isFilterTagsMatchAll();
    }

    /**
     * Current tag filter selection (null when no tag filter is active); the
     * hosting page re-shows it as the filter picker's initial selection.
     */
    public LinkedHashSet<String> getFilterTags() {
        return mPagedItemCmd.getFilterTags();
    }

    /**
     * Optional location filter for the items list (OR semantics, expanded
     * to descendants at query time); null or an EMPTY collection clears it.
     * Callers refresh after changing it. UI (the dismissible chips) stays
     * in the hosting page.
     */
    public void setFilterLocationIds(Collection<Long> filterLocationIds) {
        mPagedItemCmd.setFilterLocationIds(filterLocationIds);
    }

    public void clearFilterLocationIds() {
        mPagedItemCmd.setFilterLocationIds(null);
    }

    /**
     * Current location filter selection (null when no location filter is
     * active); the hosting page re-shows it as the filter picker's initial
     * selection.
     */
    public LinkedHashSet<Long> getFilterLocationIds() {
        return mPagedItemCmd.getFilterLocationIds();
    }

    /**
     * Whether the search box currently holds a non-empty string — the LIVE
     * text state (the debounced PagedItemCmd query follows within 700ms),
     * which is the signal the user reads as "I am searching".
     */
    private boolean isSearchActive() {
        String search = mSearchString.getValue();
        return search != null && !search.isEmpty();
    }

    /**
     * The live-append guard for the {@code createView_onItemAdded} handler:
     * appending the added row straight into the adapter bypasses
     * PagedItemCmd's query, so it is safe ONLY when nothing narrows the list
     * — no item-id-set filter (non-null, an EMPTY set filters everything
     * out), no tag/location filter (null or EMPTY = inactive per the setter
     * contracts), no live search text — AND the row sits on this list's side
     * of the archive boundary. Under any narrowing filter the row is skipped
     * and arrives via the next refresh (SwipeRefreshLayout / cmd refresh):
     * widget tap-through repro — adding an item while the "Expired (N)"
     * id-set filter was on appended a non-matching row into the filtered
     * list. Membership is deliberately NOT checked: a matching row under an
     * active filter is skipped too (conservative; refresh reconciles order
     * and paging as well). Pure + package-private so the androidTest suite
     * can drive the decision matrix without inflating the SV's view tree.
     */
    static boolean shouldLiveAppend(List<Long> itemFilter,
                                    Collection<String> filterTags,
                                    Collection<Long> filterLocationIds,
                                    String search,
                                    boolean archivedModeMatches) {
        boolean hasNarrowingFilter = itemFilter != null
                || (filterTags != null && !filterTags.isEmpty())
                || (filterLocationIds != null && !filterLocationIds.isEmpty())
                || (search != null && !search.isEmpty());
        return !hasNarrowingFilter && archivedModeMatches;
    }

    public void refresh() {
        mPagedItemCmd.refresh();
    }

    /**
     * Pushes a freshly fetched id→breadcrumb map into the item adapter (its
     * rows read it at bind time), then refreshes the list so the re-binds
     * pick the map up together with any membership change - see the
     * location-flow subscriptions in createView for why this is a full
     * refresh.
     */
    private void onLocationChanged() {
        mRxDisposer.add("onLocationChanged_findLocationPaths",
                mQueryItemCmd.findLocationPaths()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(locationPaths -> {
                            applyLocationPaths(locationPaths);
                            mPagedItemCmd.refresh();
                        }));
    }

    private void applyLocationPaths(Map<Long, String> locationPaths) {
        if (mItemRecyclerViewAdapter instanceof ItemRecyclerViewAdapter) {
            ((ItemRecyclerViewAdapter) mItemRecyclerViewAdapter).setLocationPaths(locationPaths);
        }
    }

    private void confirmDeleteItem(NavRoute navRoute, ItemState itemState) {
        Boolean isDelete = mNavExtDialogConfig.result_confirmDialog(navRoute);
        if (isDelete != null && isDelete) {
            Context context = mSvProvider.getContext();
            mRxDisposer.add("confirmDeleteItem",
                    mDeleteItemCmd.execute(itemState).observeOn(AndroidSchedulers.mainThread())
                            .subscribe((deletedItemState, throwable) -> {
                                if (throwable != null) {
                                    Throwable cause = throwable.getCause();
                                    if (cause == null) cause = throwable;
                                    mLogger.e(TAG, cause.getMessage(), cause);
                                } else {
                                    mLogger.i(TAG, context.getString(R.string.success_delete_item_, deletedItemState.getItemName()));
                                    mItemRecyclerViewAdapter.notifyItemDeleted(deletedItemState);
                                }
                            }));
        }
    }

    /**
     * Archive/unarchive toggle from the item card (either mode). Reversible,
     * so unlike delete there is NO confirmation dialog. The list itself
     * updates via the archived/unarchived flow subscriptions in createView.
     */
    @Override
    public void itemItemSv_onItemArchiveClicked(ItemState itemState) {
        boolean unarchive = itemState.isArchived();
        Single<ItemState> toggleSingle = unarchive
                ? mArchiveItemCmd.unarchive(itemState)
                : mArchiveItemCmd.archive(itemState);
        Context context = mSvProvider.getContext();
        mRxDisposer.add(unarchive ? "unarchiveItem" : "archiveItem",
                toggleSingle.observeOn(AndroidSchedulers.mainThread())
                        .subscribe((toggledItemState, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, context.getString(unarchive
                                                ? R.string.success_unarchive_item_
                                                : R.string.success_archive_item_,
                                        toggledItemState.getItemName()));
                            }
                        }));
    }

    @Override
    public void onRefresh() {
        mPagedItemCmd.refresh();
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_scan_barcode) {
            mNavigator.push(mNavBarcodeConfig.route_scanBarcodePage(),
                    (navigator, navRoute, activity, currentView) -> updateScanResult(navRoute, currentView));
        }
    }

    public ItemState getSelectedItem() {
        if (mSelectMode) {
            if (mItemRecyclerViewAdapter instanceof SelectableItemRecyclerViewAdapter) {
                return ((SelectableItemRecyclerViewAdapter) mItemRecyclerViewAdapter)
                        .getSelectedItem();
            }
        }
        return null;
    }

    public List<ItemState> getSelectedItems() {
        if (mCheckMode) {
            if (mItemRecyclerViewAdapter instanceof CheckableItemRecyclerViewAdapter) {
                return ((CheckableItemRecyclerViewAdapter) mItemRecyclerViewAdapter)
                        .getSelectedItems();
            }
        }
        return null;
    }

    public Set<Long> getSelectedIds() {
        if (mCheckMode) {
            if (mItemRecyclerViewAdapter instanceof CheckableItemRecyclerViewAdapter) {
                return ((CheckableItemRecyclerViewAdapter) mItemRecyclerViewAdapter)
                        .getSelectedIds();
            }
        }
        return Collections.emptySet();
    }

    /**
     * Whether bulk-selection mode is active (the hosting page re-opens its
     * contextual action bar from this flag after process death).
     */
    public boolean isSelectionModeActive() {
        return mSelectionModeActive;
    }

    /**
     * Copy of the currently checked id set (the page snapshots it for its
     * bulk actions; mutations stay inside this list).
     */
    public Set<Long> getCheckedIdsSnapshot() {
        return new LinkedHashSet<>(mCheckedItemIds);
    }

    /**
     * Enters bulk-selection mode with one pre-checked row. Ignored on the
     * select/check-mode lists (they have their own selection models) and
     * while selection is already active.
     */
    public void enterSelectionMode(long firstItemId) {
        if (mSelectMode || mCheckMode || mSelectionModeActive) {
            return;
        }
        mSelectionModeActive = true;
        mCheckedItemIds.add(firstItemId);
        if (mItemRecyclerViewAdapter instanceof ItemRecyclerViewAdapter) {
            ItemRecyclerViewAdapter adapter =
                    (ItemRecyclerViewAdapter) mItemRecyclerViewAdapter;
            adapter.setRowSelectionMode(true);
            // the pre-checked row's checkbox must render checked right away
            adapter.setRowsSelected(mCheckedItemIds);
        }
        notifySelectionChanged();
    }

    /**
     * Leaves bulk-selection mode: the checked set is cleared and every row
     * is restored to normal mode. No-op when selection is not active (the
     * action-bar teardown path may call this twice: once via
     * onSelectionChanged(0) → finish, once directly).
     */
    public void exitSelectionMode() {
        if (!mSelectionModeActive) {
            return;
        }
        mSelectionModeActive = false;
        mCheckedItemIds.clear();
        if (mItemRecyclerViewAdapter instanceof ItemRecyclerViewAdapter) {
            ((ItemRecyclerViewAdapter) mItemRecyclerViewAdapter).setRowSelectionMode(false);
        }
        notifySelectionChanged();
    }

    /**
     * Replaces the whole checked set (the action bar's select-all: the
     * full matching id set comes from the cmd). Rebinds every created
     * row's checkmark and notifies the page.
     */
    public void selectAll(List<Long> itemIds) {
        if (!mSelectionModeActive || itemIds == null) {
            return;
        }
        mCheckedItemIds.clear();
        mCheckedItemIds.addAll(itemIds);
        if (mItemRecyclerViewAdapter instanceof ItemRecyclerViewAdapter) {
            ((ItemRecyclerViewAdapter) mItemRecyclerViewAdapter)
                    .setRowsSelected(mCheckedItemIds);
        }
        notifySelectionChanged();
    }

    public void setOnSelectionChanged(OnSelectionChanged onSelectionChanged) {
        mOnSelectionChanged = onSelectionChanged;
    }

    /**
     * The FULL id set matching the list's CURRENT query state (search +
     * filters + deep-link pin + archive side), no page limit — the bulk
     * select-all's source of truth. Passthrough to this list's own
     * PagedItemCmd: the page must never query a second, differently-scoped
     * instance. Errors instead of emitting empty on a DAO failure —
     * callers must handle the throwable branch explicitly.
     */
    public Single<List<Long>> getAllMatchingItemIds() {
        return mPagedItemCmd.getAllMatchingItemIds();
    }

    /**
     * Selection-count updates for the hosting page's contextual action
     * bar (live count in the title; zero = an external batch event emptied
     * the selection and the page closes the bar).
     */
    public interface OnSelectionChanged {
        void onSelectionChanged(int count);
    }

    private void updateScanResult(NavRoute navRoute, View currentView) {
        String barcode = mNavBarcodeConfig.result_scanBarcodePage_barcode(navRoute);
        if (barcode != null) {
            if (mSelectMode || mCheckMode || mArchivedMode) {
                // recall only makes sense on the plain list: selection / check
                // / archived lists keep the search-box behavior
                mSearchEditText.onNext(barcode);
                return;
            }
            // scan-to-recall: a unique barcode match opens that item's detail
            // page, anything else falls back to the search box below
            mRxDisposer.add("updateScanResult",
                    mQueryItemCmd.findItemStatesByBarcode(barcode)
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe((itemStates, throwable) -> {
                                if (throwable != null) {
                                    Throwable cause = throwable.getCause();
                                    if (cause == null) cause = throwable;
                                    mLogger.e(TAG, cause.getMessage(), cause);
                                    return;
                                }
                                if (itemStates.size() == 1) {
                                    mNavigator.push(Routes.ITEM_DETAIL_PAGE,
                                            ItemDetailPage.Args.forUpdate(itemStates.get(0).clone()));
                                } else {
                                    mSearchEditText.onNext(barcode);
                                }
                            }));
        }
    }

    public void orderItemByExpiredTimeDate() {
        mOrderByOption.onNext(ORDER_BY_EXPIRED_DATE_TIME);
    }

    public void orderItemByExpiredDateTimeDesc() {
        mOrderByOption.onNext(ORDER_BY_EXPIRED_DATE_TIME_DESC);
    }

    public void orderItemByUpdatedDateTime() {
        mOrderByOption.onNext(ORDER_BY_UPDATED_DATE_TIME);
    }

    public void orderItemByUpdatedDateTimeDesc() {
        mOrderByOption.onNext(ORDER_BY_UPDATED_DATE_TIME_DESC);
    }

    public void orderItemByCreatedDateTime() {
        mOrderByOption.onNext(ORDER_BY_CREATED_DATE_TIME);
    }

    public void orderItemByCreatedDateTimeDesc() {
        mOrderByOption.onNext(ORDER_BY_CREATED_DATE_TIME_DESC);
    }

    public void orderItemByTag() {
        mOrderByOption.onNext(ORDER_BY_TAG);
    }

    public void orderItemByTagDesc() {
        mOrderByOption.onNext(ORDER_BY_TAG_DESC);
    }

    public void resetOrderItem() {
        mOrderByOption.onNext(-1);
    }
}
