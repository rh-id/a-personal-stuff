package m.co.rh.id.a_personal_stuff.app.ui.component.item;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import m.co.rh.id.a_personal_stuff.app.provider.command.PagedItemCmd;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.component.INavigator;

@SuppressWarnings("rawtypes")
public class ItemRecyclerViewAdapter extends ItemAdapter {
    public static final int VIEW_TYPE_ITEM = 0;
    public static final int VIEW_TYPE_EMPTY_TEXT = 1;

    private PagedItemCmd mPagedItemCmd;
    private ItemItemSV.OnItemEditClicked mOnItemEditClicked;
    private ItemItemSV.OnItemDeleteClicked mOnItemDeleteClicked;
    private ItemItemSV.OnItemDuplicateClicked mOnItemDuplicateClicked;
    private ItemItemSV.OnItemArchiveClicked mOnItemArchiveClicked;
    private ItemItemSV.OnItemLongClicked mOnItemLongClicked;
    private final INavigator mNavigator;
    private final StatefulView mParentStatefulView;
    private final List<StatefulView> mCreatedSvList;
    // Whether newly created rows should start in compact mode.
    private boolean mCompact;
    /**
     * Whether newly created rows should start in bulk-selection mode (the
     * live walk over the created rows is {@link #setRowSelectionMode}).
     */
    private boolean mRowSelectionMode;
    /**
     * The hosting ItemListSV's LIVE checked-id set (same identity contract
     * as CheckableItemRecyclerViewAdapter's mSelectedIds: ItemListSV mutates
     * the set in place, so this reference always reads the current
     * selection). Read at bind time so rows created while a bulk selection
     * is live (paged-in rows) show the right checkmark.
     */
    private final Set<Long> mCheckedItemIds;
    /**
     * The hosting ItemListSV's id→breadcrumb map for the rows' location
     * badges. Rows read it at bind time; a setter keeps the already-created
     * row SVs fresh without waiting for a rebind.
     */
    private Map<Long, String> mLocationPaths;

    public void setLocationPaths(Map<Long, String> locationPaths) {
        mLocationPaths = locationPaths;
        for (StatefulView sv : mCreatedSvList) {
            if (sv instanceof ItemItemSV) {
                ((ItemItemSV) sv).setLocationPaths(locationPaths);
            }
        }
    }

    public ItemRecyclerViewAdapter(PagedItemCmd pagedItemCmd,
                                   ItemItemSV.OnItemEditClicked onItemEditClicked,
                                   ItemItemSV.OnItemDeleteClicked onItemDeleteClicked,
                                   INavigator navigator, StatefulView parentStatefulView
    ) {
        this(pagedItemCmd, onItemEditClicked, onItemDeleteClicked, null, navigator, parentStatefulView);
    }

    public ItemRecyclerViewAdapter(PagedItemCmd pagedItemCmd,
                                   ItemItemSV.OnItemEditClicked onItemEditClicked,
                                   ItemItemSV.OnItemDeleteClicked onItemDeleteClicked,
                                   ItemItemSV.OnItemDuplicateClicked onItemDuplicateClicked,
                                   INavigator navigator, StatefulView parentStatefulView
    ) {
        this(pagedItemCmd, onItemEditClicked, onItemDeleteClicked, onItemDuplicateClicked,
                null, navigator, parentStatefulView);
    }

    public ItemRecyclerViewAdapter(PagedItemCmd pagedItemCmd,
                                   ItemItemSV.OnItemEditClicked onItemEditClicked,
                                   ItemItemSV.OnItemDeleteClicked onItemDeleteClicked,
                                   ItemItemSV.OnItemDuplicateClicked onItemDuplicateClicked,
                                   ItemItemSV.OnItemArchiveClicked onItemArchiveClicked,
                                   INavigator navigator, StatefulView parentStatefulView
    ) {
        this(pagedItemCmd, onItemEditClicked, onItemDeleteClicked, onItemDuplicateClicked,
                onItemArchiveClicked, new LinkedHashSet<>(), navigator, parentStatefulView);
    }

    public ItemRecyclerViewAdapter(PagedItemCmd pagedItemCmd,
                                   ItemItemSV.OnItemEditClicked onItemEditClicked,
                                   ItemItemSV.OnItemDeleteClicked onItemDeleteClicked,
                                   ItemItemSV.OnItemDuplicateClicked onItemDuplicateClicked,
                                   ItemItemSV.OnItemArchiveClicked onItemArchiveClicked,
                                   Set<Long> checkedItemIds,
                                   INavigator navigator, StatefulView parentStatefulView
    ) {
        mPagedItemCmd = pagedItemCmd;
        mOnItemEditClicked = onItemEditClicked;
        mOnItemDeleteClicked = onItemDeleteClicked;
        mOnItemDuplicateClicked = onItemDuplicateClicked;
        mOnItemArchiveClicked = onItemArchiveClicked;
        mCheckedItemIds = checkedItemIds;
        mNavigator = navigator;
        mParentStatefulView = parentStatefulView;
        mCreatedSvList = new ArrayList<>();
    }

    /**
     * Switch every row between detailed and compact. Each row re-applies the
     * matching ConstraintSet to its existing view tree (no re-inflation, no
     * notifyDataSetChanged), which is why this just delegates to the rows.
     */
    public void setCompact(boolean compact) {
        if (mCompact == compact) {
            return;
        }
        mCompact = compact;
        for (StatefulView sv : mCreatedSvList) {
            if (sv instanceof ItemItemSV) {
                ((ItemItemSV) sv).setCompact(compact);
            }
        }
    }

    public boolean isCompact() {
        return mCompact;
    }

    public void setOnItemLongClicked(ItemItemSV.OnItemLongClicked onItemLongClicked) {
        mOnItemLongClicked = onItemLongClicked;
    }

    /**
     * Switches every created row into/out of bulk-selection mode (checkbox
     * shown, action buttons hidden); NEW rows read
     * {@link #mRowSelectionMode} at bind time. The checked-id set stays
     * owned by the hosting ItemListSV - the rows only render it.
     */
    public void setRowSelectionMode(boolean rowSelectionMode) {
        mRowSelectionMode = rowSelectionMode;
        for (StatefulView sv : mCreatedSvList) {
            if (sv instanceof ItemItemSV) {
                ((ItemItemSV) sv).setSelectionMode(rowSelectionMode);
            }
        }
    }

    /**
     * Pushes the current checked-id set into every created row's selected
     * state (the select-all path: the whole set can change without any row
     * mode change).
     */
    public void setRowsSelected(Set<Long> checkedItemIds) {
        for (StatefulView sv : mCreatedSvList) {
            if (sv instanceof ItemItemSV) {
                ItemItemSV itemItemSV = (ItemItemSV) sv;
                ItemState itemState = itemItemSV.getItemState();
                itemItemSV.setSelected(itemState != null
                        && checkedItemIds.contains(itemState.getItemId()));
            }
        }
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Activity activity = mNavigator.getActivity();
        if (VIEW_TYPE_EMPTY_TEXT == viewType) {
            View view = activity.getLayoutInflater().inflate(m.co.rh.id.a_personal_stuff.base.
                    R.layout.no_record, parent, false);
            return new EmptyViewHolder(view);
        } else {
            ItemItemSV itemSV = new ItemItemSV(mCompact);
            // the badge map must be in place before the first bind
            itemSV.setLocationPaths(mLocationPaths);
            itemSV.setOnItemEditClicked(mOnItemEditClicked);
            itemSV.setOnItemDeleteClicked(mOnItemDeleteClicked);
            itemSV.setOnItemDuplicateClicked(mOnItemDuplicateClicked);
            itemSV.setOnItemArchiveClicked(mOnItemArchiveClicked);
            itemSV.setOnItemLongClicked(mOnItemLongClicked);
            // rows created while a bulk selection is live start selected-mode
            itemSV.setSelectionMode(mRowSelectionMode);
            mNavigator.injectRequired(mParentStatefulView, itemSV);
            View view = itemSV.buildView(activity, parent);
            mCreatedSvList.add(itemSV);
            return new ItemViewHolder(view, itemSV);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof ItemViewHolder) {
            ArrayList<ItemState> itemArrayList = mPagedItemCmd.getAllItems();
            ItemState item = itemArrayList.get(position);
            ItemViewHolder itemViewHolder = (ItemViewHolder) holder;
            itemViewHolder.setItem(item);
            // selection chrome for rows created while a bulk selection is
            // live (e.g. rows paged in mid-selection)
            itemViewHolder.setSelectedState(mRowSelectionMode
                    && mCheckedItemIds.contains(item.getItemId()));
        }
    }

    @Override
    public int getItemCount() {
        if (isEmpty()) {
            return 1;
        }
        return mPagedItemCmd.getAllItems().size();
    }

    @Override
    public int getItemViewType(int position) {
        if (isEmpty()) {
            return VIEW_TYPE_EMPTY_TEXT;
        }
        return VIEW_TYPE_ITEM;
    }

    private boolean isEmpty() {
        if (mPagedItemCmd == null) {
            return true;
        }
        ArrayList<ItemState> items = mPagedItemCmd.getAllItems();
        return items == null || items.isEmpty();
    }

    @Override
    public void notifyItemAdded(ItemState item) {
        int existingIdx = findItem(item);
        if (existingIdx == -1) {
            ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
            itemStates.add(0, item);
            if (itemStates.size() == 1) {
                notifyItemChanged(0);
            } else {
                notifyItemInserted(0);
            }
        }
    }

    @Override
    public void notifyItemUpdated(ItemState item) {
        int existingIdx = findItem(item);
        if (existingIdx != -1) {
            ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
            itemStates.remove(existingIdx);
            itemStates.add(existingIdx, item);
            notifyItemChanged(existingIdx);
        }
    }

    @Override
    public void notifyItemDeleted(ItemState item) {
        int removedIdx = findItem(item);
        if (removedIdx != -1) {
            ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
            itemStates.remove(removedIdx);
            notifyItemRemoved(removedIdx);
        }
    }

    @Override
    public void notifyItemsUpdated(List<ItemState> items) {
        // find/replace per state first (missing rows are skipped), then ONE
        // rebind covers them all - see the base method's contract
        for (ItemState item : items) {
            int existingIdx = findItem(item);
            if (existingIdx != -1) {
                ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
                itemStates.remove(existingIdx);
                itemStates.add(existingIdx, item);
            }
        }
        notifyItemRangeChanged(0, getItemCount());
    }

    @Override
    public void notifyItemsDeleted(List<ItemState> items) {
        // positions are collected BEFORE any removal, then removed in
        // DESCENDING order so an earlier removal never shifts an index
        // still to be removed (ascending removals would delete wrong rows)
        ArrayList<Integer> positions = new ArrayList<>();
        for (ItemState item : items) {
            int removedIdx = findItem(item);
            if (removedIdx != -1) {
                positions.add(removedIdx);
            }
        }
        Collections.sort(positions, Collections.reverseOrder());
        ArrayList<ItemState> itemStates = mPagedItemCmd.getAllItems();
        for (Integer position : positions) {
            itemStates.remove(position.intValue());
            notifyItemRemoved(position);
        }
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void dispose(Activity activity) {
        if (!mCreatedSvList.isEmpty()) {
            for (StatefulView sv : mCreatedSvList) {
                sv.dispose(activity);
            }
            mCreatedSvList.clear();
        }
    }

    private int findItem(ItemState item) {
        ArrayList<ItemState> items =
                mPagedItemCmd.getAllItems();
        int size = items.size();
        int removedIdx = -1;
        for (int i = 0; i < size; i++) {
            if (item.getItemId().equals(
                    items.get(i).getItemId())) {
                removedIdx = i;
                break;
            }
        }
        return removedIdx;
    }

    @Override
    public void notifyItemRefreshed() {
        notifyItemRangeChanged(0, getItemCount());
    }

    protected static class ItemViewHolder extends RecyclerView.ViewHolder {
        private ItemItemSV mItemSV;

        public ItemViewHolder(@NonNull View itemView, ItemItemSV itemSV) {
            super(itemView);
            mItemSV = itemSV;
        }

        public void setItem(ItemState itemState) {
            mItemSV.setItemState(itemState);
        }

        public void setSelectedState(boolean selected) {
            mItemSV.setSelected(selected);
        }

        public ItemState getItem() {
            return mItemSV.getItemState();
        }
    }

    protected static class EmptyViewHolder extends RecyclerView.ViewHolder {
        public EmptyViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}
