package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.Toolbar;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import co.rh.id.lib.rx3_utils.subject.SerialBehaviorSubject;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.ArchiveItemsCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemsCmd;
import m.co.rh.id.a_personal_stuff.app.ui.component.item.ItemListSV;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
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

/**
 * The archived-items list: a read/manage view over the ARCHIVED side of the
 * item table (unarchive from the card's archive button; the overflow popup is
 * hidden on archived cards, matching the card's archived state rules).
 * Modeled on {@link ItemsPage} minus everything only the active list needs
 * (no add menu, no filter chip, no scan button, and its selection action
 * bar hides the active-only actions — set location / tags / archive).
 */
public class ArchivedItemsPage extends StatefulView<Activity> implements RequireComponent<Provider>, NavPopCallback<Activity>, Toolbar.OnMenuItemClickListener {

    private static final String TAG = ArchivedItemsPage.class.getName();

    @NavInject
    private transient INavigator mNavigator;

    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient ILogger mLogger;
    private transient RxDisposer mRxDisposer;
    private transient SettingsSharedPreferences mSettingsSharedPreferences;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient DeleteItemsCmd mDeleteItemsCmd;
    private transient ArchiveItemsCmd mArchiveItemsCmd;

    @NavInject
    private AppBarSV mAppBarSV;
    @NavInject
    private ItemListSV mItemListSV;
    private SerialBehaviorSubject<Integer> mSelectedSort;
    /**
     * The active selection contextual action bar, null when selection is
     * off. View-layer state: after process death the selection itself
     * (flag + checked ids) is restored from the serialized ItemListSV and
     * createView re-opens the bar from it (see {@link ItemsPage} for the
     * full lifecycle contract).
     */
    private transient ActionMode mActionMode;
    private transient ActionMode.Callback mActionModeCallback;
    private transient ViewGroup mContainerAppBar;
    /**
     * Whether the current ActionMode.finish() is the pre-push suppression
     * (see {@link #suppressActionModeForPush()}): the bar closes but the
     * selection SURVIVES (flag + checked ids stay in ItemListSV) until the
     * pushed page pops and the route-changed listener re-opens the bar.
     * A user dismissal finishes with the flag unset and exits the
     * selection normally.
     */
    private transient boolean mSuppressSelectionExit;
    /**
     * Route-change listener that re-opens the selection bar whenever this
     * page is the CURRENT top route with a surviving selection and no bar
     * (pop-from-dialog, buried process-death restore). Transient like
     * every view callback; re-registered in createView, removed in
     * dispose.
     */
    private transient NavOnRouteChangedListener mRouteChangedListener;

    public ArchivedItemsPage() {
        mAppBarSV = new AppBarSV(R.menu.page_archived_items);
        mItemListSV = new ItemListSV(false, false, true);
        mSelectedSort = new SerialBehaviorSubject<>(0);
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mLogger = mSvProvider.get(ILogger.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mSettingsSharedPreferences = mSvProvider.get(SettingsSharedPreferences.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mDeleteItemsCmd = mSvProvider.get(DeleteItemsCmd.class);
        mArchiveItemsCmd = mSvProvider.get(ArchiveItemsCmd.class);
        mActionModeCallback = new ArchivedItemsActionModeCallback();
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
                                default:
                                    mItemListSV.resetOrderItem();
                            }
                        })
        );
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_archived_items, container, false);
        mAppBarSV.setTitle(activity.getString(R.string.title_archived_items));
        mAppBarSV.setMenuItemClick(this);
        ViewGroup containerAppBar = rootLayout.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, containerAppBar));
        mContainerAppBar = containerAppBar;
        // route-change hook: re-opens the selection bar when this page
        // becomes the top route with a surviving selection (pop-from-dialog
        // or buried process-death restore); removed in dispose.
        mRouteChangedListener = (previousRoute, newRoute) -> reopenActionModeWhenTop();
        mNavigator.addOnRouteChangedListener(mRouteChangedListener);
        // the selection contextual action bar follows the list's selection
        // count (same wiring as ItemsPage)
        mItemListSV.setOnSelectionChanged(count ->
                onSelectionChanged(activity, count));
        mRxDisposer.add("createView_itemViewModeChanged",
                mSettingsSharedPreferences.getItemViewModeFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(mode -> mAppBarSV.setMenuItemTitle(R.id.menu_view_mode,
                                mode == SettingsSharedPreferences.ITEM_VIEW_MODE_COMPACT
                                        ? R.string.title_view_mode_detailed
                                        : R.string.title_view_mode_compact)));
        ViewGroup containerContent = rootLayout.findViewById(R.id.container_content);
        containerContent.addView(mItemListSV.buildView(activity, containerAppBar));
        // process-death restore: the selection flag + checked ids survive in
        // the serialized ItemListSV; the bar is re-opened at the END of
        // createView (startSupportActionMode before content attach can
        // return null). ONLY when this page is the current top route — the
        // navigator rebuilds all stack pages after a restore, so a buried
        // page must not raise its bar here; the route-changed listener
        // opens it when the page becomes top.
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
            // the bar BEFORE the dispose logic (see ItemsPage.dispose)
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
        if (id == R.id.menu_sort) {
            ArrayList<Integer> integers = new ArrayList<>();
            integers.add(R.string.sort_by_default);
            integers.add(R.string.sort_by_expired_date_time_asc);
            integers.add(R.string.sort_by_expired_date_time_desc);
            integers.add(R.string.sort_by_updated_date_time_asc);
            integers.add(R.string.sort_by_updated_date_time_desc);
            integers.add(R.string.sort_by_created_date_time_asc);
            integers.add(R.string.sort_by_created_date_time_desc);
            mNavigator.push(Routes.COMMON_SELECTION, SelectionPage.Args.with(mSelectedSort.getValue(), integers),
                    this);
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
     * Starts the selection contextual action bar with the current
     * selection count as its title; null when the window cannot host it
     * yet (callers tolerate that and retry later).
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
     * Selection-count updates from {@link ItemListSV} (same lifecycle as
     * ItemsPage's handler).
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
     * identity). Guards every bar re-open: a buried page (dialog pushed
     * over it, or the process-death restore that rebuilds all stack pages
     * bottom-to-top) must not raise its CAB over the page above it.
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
     * Covers pop-from-confirm-dialog and the buried restore. Selection
     * already exited or emptied → no-op.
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
     * before pushing the delete confirm dialog: the support CAB is a
     * decor-level view that would otherwise stay visible over the dialog,
     * and AppCompat would consume the first BACK to finish it instead of
     * cancelling the dialog. ItemListSV keeps the selection (flag + checked
     * ids); the route-changed listener re-opens the bar when this page is
     * back on top.
     */
    private void suppressActionModeForPush() {
        if (mActionMode != null) {
            mSuppressSelectionExit = true;
            mActionMode.finish();
        }
    }

    /**
     * Closes the selection after a successful bulk action (see
     * ItemsPage.finishSelection).
     */
    private void finishSelection() {
        if (mActionMode != null) {
            mActionMode.finish();
        } else {
            mItemListSV.exitSelectionMode();
        }
    }

    /**
     * Bulk unarchive for the current selection (the archived page has no
     * archive direction: its rows are archived already).
     */
    private void unarchiveItems(List<Long> itemIds) {
        mRxDisposer.add("actionMode_unarchiveItems",
                mArchiveItemsCmd.unarchive(itemIds)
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
     * Delete entry point: confirms with the COUNT first, same
     * confirm-dialog route as the per-card delete. The action bar is
     * suppressed for the push (see {@link #suppressActionModeForPush()}).
     */
    private void confirmDeleteItems(List<Long> itemIds) {
        suppressActionModeForPush();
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
     * The selection contextual action bar's callback for the ARCHIVED
     * list: one menu file with the active-only actions (set location /
     * tags / archive) hidden at inflation time.
     */
    private class ArchivedItemsActionModeCallback implements ActionMode.Callback {

        @Override
        public boolean onCreateActionMode(ActionMode mode, Menu menu) {
            mode.getMenuInflater().inflate(R.menu.menu_action_mode_items, menu);
            // the archived page can only select-all / unarchive / delete
            menu.findItem(R.id.menu_action_set_location).setVisible(false);
            menu.findItem(R.id.menu_action_add_tags).setVisible(false);
            menu.findItem(R.id.menu_action_remove_tags).setVisible(false);
            menu.findItem(R.id.menu_action_archive).setVisible(false);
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
                // page limit); ERRORS on a DAO failure - handled by keeping
                // the current selection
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
            } else if (id == R.id.menu_action_unarchive) {
                unarchiveItems(new ArrayList<>(checkedIds));
            } else if (id == R.id.menu_action_delete) {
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

    @Override
    public void onPop(INavigator navigator, NavRoute navRoute, Activity activity, View currentView) {
        Serializable result = navRoute.getRouteResult();
        if (result instanceof Integer) {
            mSelectedSort.onNext((Integer) result);
        }
    }
}
