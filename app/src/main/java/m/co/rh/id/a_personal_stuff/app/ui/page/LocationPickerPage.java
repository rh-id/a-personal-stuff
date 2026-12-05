package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListPopupWindow;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemLocationCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.NewItemLocationCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.UpdateItemLocationCmd;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.model.ItemLocationItemCount;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.InputSVDialog;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;

/**
 * Location tree picker/manager: shows every location as an expanded,
 * depth-indented tree (siblings keep the DAO's NOCASE order). Two modes:
 * <ul>
 * <li>{@link Args#pick(Long)} - tapping a row (or the "No location" row)
 * pops a {@link Result} immediately, like a single-select page;</li>
 * <li>manage mode - the same page is a plain editor; taps do nothing and
 * leaving happens through Cancel/BACK.</li>
 * </ul>
 * Every row carries an overflow entry point for rename / add-sublocation /
 * delete (delete confirms with the item count first), and "Add root
 * location" creates new roots. Commands run through the location commands
 * so the change broadcasts reach every subscriber (lists, badges, picker).
 */
public class LocationPickerPage extends StatefulView<Activity> implements RequireComponent<Provider>, View.OnClickListener {

    private static final String TAG = LocationPickerPage.class.getName();
    /** Start indent per tree depth level, in dp (see {@link #buildRows}). */
    private static final int DEPTH_INDENT_DP = 16;

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    private transient Provider mSvProvider;
    private transient ILogger mLogger;
    private transient ExecutorService mExecutorService;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient RxDisposer mRxDisposer;
    private transient NewItemLocationCmd mNewItemLocationCmd;
    private transient UpdateItemLocationCmd mUpdateItemLocationCmd;
    private transient DeleteItemLocationCmd mDeleteItemLocationCmd;
    private transient QueryItemCmd mQueryItemCmd;
    private transient ItemDao mItemDao;

    private transient LocationRecyclerViewAdapter mLocationRecyclerViewAdapter;
    private transient MaterialTextView mNoLocationsText;

    private final boolean mPickMode;
    /** Pre-highlighted row (the location the caller currently has set). */
    private final Long mSelectedLocationId;

    public LocationPickerPage(Args args) {
        mPickMode = args != null && args.pickMode;
        mSelectedLocationId = args == null ? null : args.selectedLocationId;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mLogger = provider.get(ILogger.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mNewItemLocationCmd = mSvProvider.get(NewItemLocationCmd.class);
        mUpdateItemLocationCmd = mSvProvider.get(UpdateItemLocationCmd.class);
        mDeleteItemLocationCmd = mSvProvider.get(DeleteItemLocationCmd.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mItemDao = mSvProvider.get(ItemDao.class);
        mLocationRecyclerViewAdapter = new LocationRecyclerViewAdapter();
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_location_picker, container, false);
        Button addRootLocationButton = rootLayout.findViewById(R.id.button_add_root_location);
        addRootLocationButton.setOnClickListener(this);
        Button cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        RecyclerView recyclerView = rootLayout.findViewById(R.id.recyclerView);
        recyclerView.setAdapter(mLocationRecyclerViewAdapter);
        mNoLocationsText = rootLayout.findViewById(R.id.text_no_locations);
        reloadLocations();
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mLocationRecyclerViewAdapter = null;
        mNoLocationsText = null;
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_add_root_location) {
            showLocationNameDialog(mSvProvider.getContext().getString(R.string.add_root_location),
                    null, this::createLocation);
        } else if (id == R.id.button_cancel) {
            mNavigator.pop();
        }
    }

    /**
     * Re-reads the whole tree from the DAO: location data is tiny
     * (user-created rows), so a full reload on every change beats
     * patching the flat row list.
     */
    private void reloadLocations() {
        mRxDisposer.add("reloadLocations",
                mQueryItemCmd.findItemLocations()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::showLocations));
    }

    private void showLocations(List<ItemLocation> itemLocations) {
        if (mLocationRecyclerViewAdapter == null) {
            return;
        }
        mLocationRecyclerViewAdapter.setRows(buildRows(itemLocations), mPickMode);
        if (mNoLocationsText != null) {
            mNoLocationsText.setVisibility(itemLocations.isEmpty()
                    ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Flattens the parent/child tree into a depth-first row list so the
     * adapter can render an expanded tree. Sibling order comes from the
     * DAO's NOCASE {@code findAll} ordering; the visited-set breaks out of
     * a (data-corrupting) cyclic parent chain instead of recursing forever
     * - the commands guard against creating cycles, this is defense in
     * depth.
     */
    private static List<Row> buildRows(List<ItemLocation> itemLocations) {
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
        List<Row> rows = new ArrayList<>();
        appendChildren(rows, childrenByParent, null, 0, new LinkedHashSet<>());
        return rows;
    }

    private static void appendChildren(List<Row> rows,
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
            rows.add(new Row(child, depth));
            appendChildren(rows, childrenByParent, child.id, depth + 1, visited);
        }
    }

    private void showLocationNameDialog(String title, String currentName,
                                        LocationNameCallback callback) {
        mNavigator.push(Routes.COMMON_INPUT_DIALOG,
                InputSVDialog.Args.newArgs(title,
                        mSvProvider.getContext().getString(R.string.form_location),
                        currentName),
                (navigator, navRoute, activity, currentView) -> {
                    InputSVDialog.Result result = InputSVDialog.Result.of(navRoute);
                    if (result != null) {
                        String name = result.getText();
                        if (name != null && !name.trim().isEmpty()) {
                            callback.onNameEntered(name.trim());
                        }
                    }
                });
    }

    private interface LocationNameCallback {
        void onNameEntered(String name);
    }

    private void createLocation(String name) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        mRxDisposer.add("createLocation",
                mNewItemLocationCmd.execute(itemLocation)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((createdItemLocation, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, mSvProvider.getContext()
                                        .getString(R.string.success_adding_location));
                                reloadLocations();
                            }
                        }));
    }

    private void renameLocation(ItemLocation itemLocation, String name) {
        itemLocation.name = name;
        mRxDisposer.add("renameLocation",
                mUpdateItemLocationCmd.execute(itemLocation)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((updatedItemLocation, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, mSvProvider.getContext()
                                        .getString(R.string.success_updating_location));
                                reloadLocations();
                            }
                        }));
    }

    private void createSublocation(ItemLocation parentItemLocation, String name) {
        ItemLocation itemLocation = new ItemLocation();
        itemLocation.name = name;
        itemLocation.parentLocationId = parentItemLocation.id;
        mRxDisposer.add("createSublocation",
                mNewItemLocationCmd.execute(itemLocation)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((createdItemLocation, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, mSvProvider.getContext()
                                        .getString(R.string.success_adding_location));
                                reloadLocations();
                            }
                        }));
    }

    /**
     * Delete entry point: fetches the location's ACTIVE item count first
     * (off the main thread) so the confirm dialog can state exactly what
     * happens - the delete itself promotes the sublocations and unlocates
     * the items inside {@code ItemLocationDao#deleteLocation}.
     */
    private void confirmDeleteLocation(ItemLocation itemLocation) {
        mRxDisposer.add("confirmDeleteLocation_count",
                Single.fromCallable(() -> {
                            List<ItemLocationItemCount> counts = mItemDao.countItemsByLocationIds(
                                    Collections.singletonList(itemLocation.id));
                            return counts.isEmpty() ? 0 : counts.get(0).itemCount;
                        }).subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemCount -> {
                            Context context = mSvProvider.getContext();
                            String title = context.getString(R.string.title_confirm_delete);
                            String message = context.getString(
                                    R.string.confirm_delete_location_,
                                    itemLocation.name, itemCount);
                            mNavigator.push(mNavExtDialogConfig.route_confirmDialog(),
                                    mNavExtDialogConfig.args_confirmDialog(title, message),
                                    (navigator, navRoute, activity, currentView) -> {
                                        Boolean isDelete =
                                                mNavExtDialogConfig.result_confirmDialog(navRoute);
                                        if (isDelete != null && isDelete) {
                                            deleteLocation(itemLocation);
                                        }
                                    });
                        }));
    }

    private void deleteLocation(ItemLocation itemLocation) {
        mRxDisposer.add("deleteLocation",
                mDeleteItemLocationCmd.execute(itemLocation)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe((deletedItemLocation, throwable) -> {
                            if (throwable != null) {
                                Throwable cause = throwable.getCause();
                                if (cause == null) cause = throwable;
                                mLogger.e(TAG, cause.getMessage(), cause);
                            } else {
                                mLogger.i(TAG, mSvProvider.getContext()
                                        .getString(R.string.success_deleting_location));
                                reloadLocations();
                            }
                        }));
    }

    /**
     * The row actions popup (rename / add sublocation / delete), same
     * ListPopupWindow pattern as the item card's more-actions menu.
     */
    private void showRowActionPopup(View anchor, ItemLocation itemLocation) {
        Context context = anchor.getContext();
        List<String> actions = new ArrayList<>();
        actions.add(context.getString(R.string.rename));
        actions.add(context.getString(R.string.add_sublocation));
        actions.add(context.getString(R.string.title_delete));
        ListPopupWindow popup = new ListPopupWindow(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_list_item_1, actions);
        popup.setAdapter(adapter);
        popup.setAnchorView(anchor);
        popup.setDropDownGravity(android.view.Gravity.END | android.view.Gravity.TOP);
        popup.setHeight(ListPopupWindow.WRAP_CONTENT);
        // simple_list_item_1 is match_parent-width, which ListPopupWindow's
        // internal measure collapses to ~0; force a width that fits the
        // longest label (same workaround as ItemItemSV's popup)
        popup.setContentWidth(measureMaxContentWidth(context, adapter));
        popup.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                showLocationNameDialog(context.getString(R.string.rename),
                        itemLocation.name, name -> renameLocation(itemLocation, name));
            } else if (position == 1) {
                showLocationNameDialog(context.getString(R.string.add_sublocation),
                        null, name -> createSublocation(itemLocation, name));
            } else if (position == 2) {
                confirmDeleteLocation(itemLocation);
            }
            popup.dismiss();
        });
        popup.show();
    }

    /**
     * Measure the widest adapter row so the popup width fits the longest
     * label. Mirrors the same workaround used in ItemItemSV.showMoreActionList.
     */
    private static int measureMaxContentWidth(Context context, ArrayAdapter<String> adapter) {
        int maxWidth = 0;
        View measureView = null;
        for (int i = 0; i < adapter.getCount(); i++) {
            measureView = adapter.getView(i, measureView, null);
            // getView inflates simple_list_item_1 with a null parent, so the view
            // has no LayoutParams — TextView.checkForRelayout() crashes on setText
            // without one. Assign one before measuring.
            if (measureView.getLayoutParams() == null) {
                measureView.setLayoutParams(new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            measureView.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int w = measureView.getMeasuredWidth();
            if (w > maxWidth) {
                maxWidth = w;
            }
        }
        // Add horizontal padding so labels aren't flush against the popup edges.
        float density = context.getResources().getDisplayMetrics().density;
        return maxWidth + (int) (32 * density);
    }

    /**
     * Flat render row: the location plus its tree depth (drives the indent
     * padding at bind time - the layout stays a single reusable row).
     */
    private static class Row {
        final ItemLocation itemLocation;
        final int depth;

        Row(ItemLocation itemLocation, int depth) {
            this.itemLocation = itemLocation;
            this.depth = depth;
        }
    }

    /**
     * Rows bound straight from {@link #buildRows}: the checked/highlight
     * state lives in the page-level {@code mSelectedLocationId} so recycling
     * stays trivial (a much reduced ItemSelectPage list).
     */
    private class LocationRecyclerViewAdapter
            extends RecyclerView.Adapter<LocationRecyclerViewAdapter.LocationViewHolder> {

        private static final int VIEW_TYPE_LOCATION = 0;
        private static final int VIEW_TYPE_NO_LOCATION = 1;

        private final List<Row> mRows;

        LocationRecyclerViewAdapter() {
            mRows = new ArrayList<>();
        }

        void setRows(List<Row> rows, boolean pickMode) {
            mRows.clear();
            if (pickMode) {
                // the explicit "No location" row is how a pick clears the
                // item's location (Result.cleared)
                mRows.add(new Row(null, -1));
            }
            mRows.addAll(rows);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public LocationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Activity activity = mNavigator.getActivity();
            View view = activity.getLayoutInflater().inflate(
                    R.layout.list_item_location_picker, parent, false);
            return new LocationViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull LocationViewHolder holder, int position) {
            Row row = mRows.get(position);
            boolean isSelected = row.itemLocation != null
                    && row.itemLocation.id != null
                    && row.itemLocation.id.equals(mSelectedLocationId);
            // reset both states first: recycling must not carry the previous
            // row's highlight into this one
            holder.mTextLocationName.setTypeface(null,
                    isSelected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            holder.mTextLocationName.setTextColor(ContextCompat.getColor(
                    holder.itemView.getContext(),
                    isSelected
                            ? m.co.rh.id.a_personal_stuff.base.R.color.daynight_light_green_600_green_600
                            : m.co.rh.id.a_personal_stuff.base.R.color.daynight_black_white));
            if (row.itemLocation == null) {
                // the explicit "No location" row (pick mode only): picking it
                // is how the caller clears the item's location
                holder.mTextLocationName.setText(R.string.no_location);
                holder.mTextLocationName.setPadding(0, 0, 0, 0);
                holder.mButtonOverflow.setVisibility(View.GONE);
                holder.itemView.setOnClickListener(view ->
                        mNavigator.pop(Result.cleared()));
                return;
            }
            holder.mTextLocationName.setText(row.itemLocation.name);
            int depthIndent = (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, row.depth * DEPTH_INDENT_DP,
                    holder.itemView.getResources().getDisplayMetrics());
            // the 8dp layout padding stays for text breathing room; only the
            // depth indent is dynamic
            holder.mTextLocationName.setPadding(depthIndent, 0, 0, 0);
            holder.mButtonOverflow.setVisibility(View.VISIBLE);
            holder.itemView.setOnClickListener(view -> {
                if (mPickMode) {
                    mNavigator.pop(Result.with(row.itemLocation));
                }
            });
            holder.itemView.setOnLongClickListener(view -> {
                showRowActionPopup(holder.mButtonOverflow, row.itemLocation);
                return true;
            });
            holder.mButtonOverflow.setOnClickListener(view ->
                    showRowActionPopup(holder.mButtonOverflow, row.itemLocation));
        }

        @Override
        public int getItemCount() {
            return mRows.size();
        }

        protected static class LocationViewHolder extends RecyclerView.ViewHolder {
            final MaterialTextView mTextLocationName;
            final android.widget.ImageView mButtonOverflow;

            LocationViewHolder(@NonNull View itemView) {
                super(itemView);
                mTextLocationName = itemView.findViewById(R.id.text_location_name);
                mButtonOverflow = itemView.findViewById(R.id.button_location_overflow);
            }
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

        static Result with(ItemLocation itemLocation) {
            Result result = new Result();
            result.picked = itemLocation;
            return result;
        }

        static Result cleared() {
            Result result = new Result();
            result.cleared = true;
            return result;
        }

        private ItemLocation picked;
        private boolean cleared;

        /** The picked location; null when the user chose "No location". */
        public ItemLocation getPicked() {
            return picked;
        }

        /** True when the user chose the "No location" row (pick mode only). */
        public boolean isCleared() {
            return cleared;
        }
    }

    public static class Args implements Serializable {
        /**
         * Pick mode: tapping a row pops a {@link Result}; the explicit
         * "No location" row lets the caller clear its current location.
         * Manage mode (the plain editor) needs NO args at all — pushing the
         * route without args lands in the constructor's null-args branch,
         * which is what the Settings page's Locations entry does.
         */
        public static Args pick(Long selectedLocationId) {
            Args args = new Args();
            args.pickMode = true;
            args.selectedLocationId = selectedLocationId;
            return args;
        }

        public static Args of(Serializable args) {
            if (args instanceof Args) {
                return (Args) args;
            }
            return null;
        }

        private boolean pickMode;
        private Long selectedLocationId;
    }
}
