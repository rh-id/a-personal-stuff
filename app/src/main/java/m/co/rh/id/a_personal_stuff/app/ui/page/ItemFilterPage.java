package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

/**
 * Filter picker for the items list with TWO sections: "Tags" (every
 * distinct tag, one checkbox each, plus a "match all tags" toggle that
 * switches the tags from OR to AND combination - the query side
 * (PagedItemCmd#setFilterTagsMatchAll) intersects the per-tag matches) and
 * "Locations" (the location tree, shown as an INDENTED flat list - checking
 * a parent does NOT check its children in the UI, because the query side
 * (PagedItemCmd) expands the selected ids to their descendants anyway, so a
 * parent check already covers the whole subtree and a child check would be
 * redundant state). OK pops BOTH selections (an empty result in both clears
 * the whole filter), Cancel discards the edits. Modeled on
 * ItemMultiSelectPage, but unlike an item selection an EMPTY result is
 * valid, so OK never blocks. The current selection (and the toggle's mode)
 * arrives via {@link Args} so re-opening the page shows it again.
 */
public class ItemFilterPage extends StatefulView<Activity> implements RequireComponent<Provider>, View.OnClickListener {

    /** Start indent per tree depth level, in dp (same as LocationPickerPage). */
    private static final int DEPTH_INDENT_DP = 16;
    /** The checkbox row's base start padding, in dp (the layout's 8dp). */
    private static final int CHECKBOX_BASE_PADDING_DP = 8;

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    private transient Provider mSvProvider;
    private transient RxDisposer mRxDisposer;
    private transient QueryItemCmd mQueryItemCmd;

    private transient FilterRecyclerViewAdapter mFilterRecyclerViewAdapter;
    private transient MaterialTextView mNoTagsText;
    private transient MaterialTextView mNoLocationsText;
    /**
     * The selection as it stands INSIDE this page; only committed to the
     * caller on OK (Cancel discards the edits).
     */
    private final LinkedHashSet<String> mSelectedTags;
    private final LinkedHashSet<Long> mSelectedLocationIds;
    /**
     * The "match all tags" toggle's state INSIDE this page (see
     * {@link #mSelectedTags}); committed to the caller on OK.
     */
    private boolean mSelectedMatchAllTags;

    public ItemFilterPage(Args args) {
        mSelectedTags = new LinkedHashSet<>();
        mSelectedLocationIds = new LinkedHashSet<>();
        if (args != null) {
            if (args.selectedTags != null) {
                mSelectedTags.addAll(args.selectedTags);
            }
            if (args.selectedLocationIds != null) {
                mSelectedLocationIds.addAll(args.selectedLocationIds);
            }
            mSelectedMatchAllTags = args.matchAllTags;
        }
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mFilterRecyclerViewAdapter = new FilterRecyclerViewAdapter();
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_item_filter, container, false);
        RecyclerView recyclerView = rootLayout.findViewById(R.id.recyclerView);
        recyclerView.setAdapter(mFilterRecyclerViewAdapter);
        mNoTagsText = rootLayout.findViewById(R.id.text_no_tags);
        mNoLocationsText = rootLayout.findViewById(R.id.text_no_locations);
        Button selectAllButton = rootLayout.findViewById(R.id.button_select_all);
        selectAllButton.setOnClickListener(this);
        Button clearButton = rootLayout.findViewById(R.id.button_clear);
        clearButton.setOnClickListener(this);
        Button cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        Button okButton = rootLayout.findViewById(R.id.button_ok);
        okButton.setOnClickListener(this);
        mRxDisposer.add("createView_findDistinctTags",
                mQueryItemCmd.findDistinctTags()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::showTags));
        mRxDisposer.add("createView_findItemLocations",
                mQueryItemCmd.findItemLocations()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::showLocations));
        return rootLayout;
    }

    private void showTags(List<String> tags) {
        mFilterRecyclerViewAdapter.setTags(tags);
        mNoTagsText.setVisibility(tags.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showLocations(List<ItemLocation> itemLocations) {
        mFilterRecyclerViewAdapter.setLocations(buildLocationRows(itemLocations));
        mNoLocationsText.setVisibility(itemLocations.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Flattens the parent/child tree into a depth-first row list (same
     * expansion as LocationPickerPage's row builder, including the
     * visited-set cycle guard); sibling order comes from the DAO's NOCASE
     * findAll ordering, and the per-level indent comes from the row's
     * depth.
     */
    private static List<LocationRow> buildLocationRows(List<ItemLocation> itemLocations) {
        Map<Long, List<ItemLocation>> childrenByParent = new HashMap<>();
        for (ItemLocation itemLocation : itemLocations) {
            List<ItemLocation> children =
                    childrenByParent.get(itemLocation.parentLocationId);
            if (children == null) {
                children = new ArrayList<>();
                childrenByParent.put(itemLocation.parentLocationId, children);
            }
            children.add(itemLocation);
        }
        List<LocationRow> rows = new ArrayList<>();
        appendLocationChildren(rows, childrenByParent, null, 0, new LinkedHashSet<>());
        return rows;
    }

    /**
     * The visited-set breaks out of a (data-corrupting) cyclic parent
     * chain instead of recursing forever - the commands guard against
     * creating cycles, this is defense in depth (parity with
     * LocationPickerPage's row builder).
     */
    private static void appendLocationChildren(List<LocationRow> rows,
                                               Map<Long, List<ItemLocation>> childrenByParent,
                                               Long parentLocationId,
                                               int depth,
                                               Set<Long> visited) {
        List<ItemLocation> children = childrenByParent.get(parentLocationId);
        if (children == null) {
            return;
        }
        for (ItemLocation child : children) {
            if (child.id == null || !visited.add(child.id)) {
                continue;
            }
            rows.add(new LocationRow(child, depth));
            appendLocationChildren(rows, childrenByParent, child.id, depth + 1, visited);
        }
    }

    private static int dpToPx(View view, int dp) {
        return (int) (dp * view.getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mFilterRecyclerViewAdapter = null;
        mNoTagsText = null;
        mNoLocationsText = null;
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_select_all) {
            // GLOBAL select-all: both sections at once (per-section buttons
            // would triple the header row; select-all-then-uncheck is the
            // normal flow)
            mFilterRecyclerViewAdapter.selectAll();
        } else if (id == R.id.button_clear) {
            mFilterRecyclerViewAdapter.clearAll();
        } else if (id == R.id.button_cancel) {
            mNavigator.pop();
        } else if (id == R.id.button_ok) {
            mNavigator.pop(Result.with(new ArrayList<>(mSelectedTags),
                    new ArrayList<>(mSelectedLocationIds), mSelectedMatchAllTags));
        }
    }

    /**
     * One flat row list mixing the two sections: a bold header row opens
     * each section, the "match all tags" toggle sits under the Tags header,
     * then the tag checkbox rows, then the location header and the
     * (indented) location checkbox rows - one RecyclerView keeps the whole
     * picker scrolling as a single list.
     */
    private class FilterRecyclerViewAdapter
            extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int VIEW_TYPE_HEADER = 0;
        private static final int VIEW_TYPE_CHECKBOX = 1;
        private static final int VIEW_TYPE_MATCH_ALL = 2;

        private final List<String> mTags;
        private final List<LocationRow> mLocationRows;

        FilterRecyclerViewAdapter() {
            mTags = new ArrayList<>();
            mLocationRows = new ArrayList<>();
        }

        private int tagRowCount() {
            return mTags.size();
        }

        private int locationRowCount() {
            return mLocationRows.size();
        }

        /**
         * Flat row layout: [tags header][match-all toggle][tag rows...]
         * [locations header][location rows...]. The toggle is always present
         * (it is a MODE, not a selection) so the AND option stays reachable
         * even before any tag exists.
         */
        private int headerTagsPosition() {
            return 0;
        }

        private int matchAllPosition() {
            return 1;
        }

        private int headerLocationsPosition() {
            return 2 + tagRowCount();
        }

        void setTags(List<String> tags) {
            mTags.clear();
            mTags.addAll(tags);
            notifyDataSetChanged();
        }

        void setLocations(List<LocationRow> locationRows) {
            mLocationRows.clear();
            mLocationRows.addAll(locationRows);
            notifyDataSetChanged();
        }

        void selectAll() {
            mSelectedTags.addAll(mTags);
            for (LocationRow locationRow : mLocationRows) {
                mSelectedLocationIds.add(locationRow.itemLocation.id);
            }
            notifyDataSetChanged();
        }

        void clearAll() {
            mSelectedTags.clear();
            mSelectedLocationIds.clear();
            // the match-all toggle is deliberately NOT reset: it is a
            // combination mode, not a selection
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Activity activity = mNavigator.getActivity();
            if (viewType == VIEW_TYPE_HEADER) {
                View view = activity.getLayoutInflater().inflate(
                        R.layout.list_item_filter_header, parent, false);
                return new HeaderViewHolder(view);
            }
            // the checkbox row layout is shared by the tag rows, the
            // location rows and the match-all toggle (a MaterialCheckBox row)
            View view = activity.getLayoutInflater().inflate(
                    R.layout.list_item_tag_filter, parent, false);
            return new CheckboxViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (getItemViewType(position) == VIEW_TYPE_HEADER) {
                MaterialTextView headerText = ((HeaderViewHolder) holder).mHeaderText;
                if (position == headerTagsPosition()) {
                    headerText.setText(R.string.header_tags);
                } else {
                    headerText.setText(R.string.header_locations);
                }
                return;
            }
            MaterialCheckBox checkBox = ((CheckboxViewHolder) holder).mCheckBox;
            // clear the listener first: recycling must not deliver the
            // previous row's check state change into this row's selection
            checkBox.setOnCheckedChangeListener(null);
            if (position == matchAllPosition()) {
                checkBox.setText(R.string.filter_match_all_tags);
                checkBox.setChecked(mSelectedMatchAllTags);
                // reset the padding explicitly: a recycled row may carry a
                // location's depth indent (the XML default is 8dp)
                checkBox.setPadding(dpToPx(checkBox, CHECKBOX_BASE_PADDING_DP), 0, 0, 0);
                checkBox.setOnCheckedChangeListener((buttonView, isChecked) ->
                        mSelectedMatchAllTags = isChecked);
            } else if (position < headerLocationsPosition()) {
                String tag = mTags.get(position - 2);
                checkBox.setText(tag);
                checkBox.setChecked(mSelectedTags.contains(tag));
                // reset the padding explicitly: a recycled row may carry a
                // location's depth indent (the XML default is 8dp)
                checkBox.setPadding(dpToPx(checkBox, CHECKBOX_BASE_PADDING_DP), 0, 0, 0);
                checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (isChecked) {
                        mSelectedTags.add(tag);
                    } else {
                        mSelectedTags.remove(tag);
                    }
                });
            } else {
                LocationRow locationRow = mLocationRows.get(
                        position - headerLocationsPosition() - 1);
                checkBox.setText(locationRow.itemLocation.name);
                checkBox.setChecked(mSelectedLocationIds.contains(locationRow.itemLocation.id));
                int indent = dpToPx(checkBox,
                        locationRow.depth * DEPTH_INDENT_DP + CHECKBOX_BASE_PADDING_DP);
                checkBox.setPadding(indent, 0, 0, 0);
                // checking a parent intentionally does NOT check its children:
                // the query side expands descendants (see the class javadoc)
                checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (isChecked) {
                        mSelectedLocationIds.add(locationRow.itemLocation.id);
                    } else {
                        mSelectedLocationIds.remove(locationRow.itemLocation.id);
                    }
                });
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == matchAllPosition()) {
                return VIEW_TYPE_MATCH_ALL;
            }
            return position == headerTagsPosition()
                    || position == headerLocationsPosition()
                    ? VIEW_TYPE_HEADER : VIEW_TYPE_CHECKBOX;
        }

        @Override
        public int getItemCount() {
            // 2 headers + the match-all toggle + tag rows + location rows;
            // an empty section simply contributes no rows (its empty-hint
            // text covers the feedback)
            return 3 + tagRowCount() + locationRowCount();
        }

        protected static class HeaderViewHolder extends RecyclerView.ViewHolder {
            final MaterialTextView mHeaderText;

            HeaderViewHolder(@NonNull View itemView) {
                super(itemView);
                mHeaderText = itemView.findViewById(R.id.text_filter_header);
            }
        }

        protected static class CheckboxViewHolder extends RecyclerView.ViewHolder {
            final MaterialCheckBox mCheckBox;

            CheckboxViewHolder(@NonNull View itemView) {
                super(itemView);
                mCheckBox = itemView.findViewById(R.id.check_box_tag);
            }
        }
    }

    /**
     * Flat render row for the location section: the location plus its tree
     * depth (drives the indent padding at bind time).
     */
    private static class LocationRow {
        final ItemLocation itemLocation;
        final int depth;

        LocationRow(ItemLocation itemLocation, int depth) {
            this.itemLocation = itemLocation;
            this.depth = depth;
        }
    }

    public static class Result implements Serializable {
        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable result = navRoute.getRouteResult();
                if (result instanceof Result) {
                    return (Result) result;
                }
            }
            return null;
        }

        static Result with(List<String> tags, List<Long> locationIds, boolean matchAllTags) {
            Result result = new Result();
            result.tags = new ArrayList<>(tags);
            result.locationIds = new ArrayList<>(locationIds);
            result.matchAllTags = matchAllTags;
            return result;
        }

        private ArrayList<String> tags;
        private ArrayList<Long> locationIds;
        private boolean matchAllTags;

        public ArrayList<String> getTags() {
            return tags;
        }

        public ArrayList<Long> getLocationIds() {
            return locationIds;
        }

        /** The "match all tags" toggle's state at OK time. */
        public boolean isMatchAllTags() {
            return matchAllTags;
        }
    }

    public static class Args implements Serializable {
        public static Args with(Collection<String> selectedTags,
                                Collection<Long> selectedLocationIds,
                                boolean matchAllTags) {
            Args args = new Args();
            args.selectedTags = selectedTags == null
                    ? new ArrayList<>() : new ArrayList<>(selectedTags);
            args.selectedLocationIds = selectedLocationIds == null
                    ? new ArrayList<>() : new ArrayList<>(selectedLocationIds);
            args.matchAllTags = matchAllTags;
            return args;
        }

        public static Args of(Serializable args) {
            if (args instanceof Args) {
                return (Args) args;
            }
            return null;
        }

        private ArrayList<String> selectedTags;
        private ArrayList<Long> selectedLocationIds;
        private boolean matchAllTags;
    }
}
