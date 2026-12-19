package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.os.ConfigurationCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import java.io.Serializable;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.DashboardCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.GenerateShoppingListCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.base.BaseApplication;
import m.co.rh.id.a_personal_stuff.app.ui.model.DashboardData;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.FileHelper;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.app.provider.command.ExportCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.ExportPdfReportCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.ExportSpreadsheetCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.ImportCmd;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.component.AppBarSV;
import m.co.rh.id.a_personal_stuff.base.util.UiUtils;
import m.co.rh.id.a_personal_stuff.barcode.ui.NavBarcodeConfig;
import m.co.rh.id.a_personal_stuff.item_checklist.ui.page.ItemChecklistDetailPage;
import m.co.rh.id.a_personal_stuff.item_lending.ui.page.ItemLendingsPage;
import m.co.rh.id.a_personal_stuff.item_maintenance.ui.page.ItemMaintenanceDetailPage;
import m.co.rh.id.a_personal_stuff.item_purchase.ui.page.ItemPurchaseDetailPage;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.ui.page.ItemReminderDetailPage;
import m.co.rh.id.a_personal_stuff.item_usage.ui.page.ItemUsageDetailPage;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavBackPressResult;
import m.co.rh.id.anavigator.component.NavOnActivityResult;
import m.co.rh.id.anavigator.component.NavOnBackPressed;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.anavigator.extension.dialog.ui.ProgressSVDialog;
import m.co.rh.id.aprovider.Provider;

public class HomePage extends StatefulView<Activity> implements RequireComponent<Provider>, NavOnBackPressed<Activity>, NavOnActivityResult<Activity>, DrawerLayout.DrawerListener, View.OnClickListener {
    private static final String TAG = HomePage.class.getName();
    private static final int REQUEST_CODE_IMPORT = 1001;

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private AppBarSV mAppBarSV;
    private boolean mIsDrawerOpen;
    private transient long mLastBackPressMilis;

    private transient Provider mSvProvider;
    private transient ExecutorService mExecutorService;
    private transient AppNotificationHandler mAppNotificationHandler;
    private transient NavBarcodeConfig mNavBarcodeConfig;
    private transient RxDisposer mRxDisposer;
    private transient QueryItemCmd mQueryItemCmd;
    private transient DashboardCmd mDashboardCmd;
    private transient GenerateShoppingListCmd mGenerateShoppingListCmd;
    private transient ExportCmd mExportCmd;
    private transient ExportSpreadsheetCmd mExportSpreadsheetCmd;
    private transient ExportPdfReportCmd mExportPdfReportCmd;
    private transient ImportCmd mImportCmd;
    private transient FileHelper mFileHelper;
    private transient ILogger mLogger;
    private transient InventoryStatsCalculator mInventoryStatsCalculator;
    private transient SettingsSharedPreferences mSettingsSharedPreferences;
    private transient NavExtDialogConfig mNavExtDialogConfig;

    private transient DrawerLayout mDrawerLayout;
    private transient View.OnClickListener mOnNavigationClicked;
    private transient Button mButtonExport;
    private transient Button mButtonImport;
    private transient Button mButtonExportSpreadsheet;
    private transient Button mButtonExportPdfReport;
    private transient View mCardDashboardInventory;
    private transient View mCardDashboardReminders;
    private transient TextView mTextDashboardInventoryCount;
    private transient TextView mTextDashboardInventoryValue;
    private transient View mContainerDashboardLowStock;
    private transient View mButtonDashboardShoppingList;
    private transient View mContainerDashboardExpiring;
    private transient View mContainerDashboardExpiredGroup;
    private transient View mContainerDashboardExpiringGroup;
    private transient View mContainerDashboardLocations;
    private transient View mDividerDashboardLowStock;
    private transient View mDividerDashboardExpiring;
    private transient View mDividerDashboardLocations;
    private transient TextView mTextDashboardExpiringSummary;
    private transient TextView mTextDashboardExpiredSamples;
    private transient TextView mTextDashboardExpiringSoonSummary;
    private transient TextView mTextDashboardExpiringSamples;
    private transient TextView mTextDashboardLowStockSummary;
    private transient TextView mTextDashboardLowStockSamples;
    private transient TextView mTextDashboardLocationsSummary;
    private transient TextView mTextDashboardLocationsSamples;
    private transient TextView mTextDashboardRemindersSummary;
    private transient TextView mTextDashboardRemindersSamples;
    private transient Locale mLocale;
    /**
     * The last rendered dashboard payload, kept so the locations row's click
     * handler can use the PRECOMPUTED deep-link id set (DashboardCmd computes
     * it at refresh time on the executor thread) instead of touching a DAO
     * on the main thread.
     */
    private transient DashboardData mDashboardData;

    public HomePage() {
        mAppBarSV = new AppBarSV();
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mAppNotificationHandler = mSvProvider.get(AppNotificationHandler.class);
        // launcher-shortcut "scan barcode" destination (same page the item
        // list's scan button pushes)
        mNavBarcodeConfig = mSvProvider.get(NavBarcodeConfig.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mDashboardCmd = mSvProvider.get(DashboardCmd.class);
        mGenerateShoppingListCmd = mSvProvider.get(GenerateShoppingListCmd.class);
        mExportCmd = mSvProvider.get(ExportCmd.class);
        mExportSpreadsheetCmd = mSvProvider.get(ExportSpreadsheetCmd.class);
        mExportPdfReportCmd = mSvProvider.get(ExportPdfReportCmd.class);
        mImportCmd = mSvProvider.get(ImportCmd.class);
        mFileHelper = mSvProvider.get(FileHelper.class);
        mLogger = mSvProvider.get(ILogger.class);
        mInventoryStatsCalculator = mSvProvider.get(InventoryStatsCalculator.class);
        mSettingsSharedPreferences = mSvProvider.get(SettingsSharedPreferences.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mOnNavigationClicked = view -> {
            if (!mDrawerLayout.isOpen()) {
                mDrawerLayout.open();
            }
        };
    }

    @Override
    protected void initState(Activity activity) {
        super.initState(activity);
        // Lock gate, entry point 1 of 3 — the APP-OPEN engagement. The
        // initial route is ALWAYS the splash page (NavigatorProvider), so the
        // app keeps its normal splash flow; by the time this home page lands
        // (splash has popped itself via replace), the lock is engaged ON TOP
        // of this page. Pushing here — and NOT over the splash — is load
        // bearing: SplashPage's delayed replace() swaps the TOP route, which
        // would discard a lock pushed over the splash. initState (runs once
        // per instance) is the hook instead of createView, so a
        // reBuildAllRoute (theme/config change) never re-engages; the
        // deserialized-restore case never reaches here either (initState is
        // skipped for restored instances) because MainActivity's gate
        // listener owns that path. shouldEngageLock() consults the
        // device-unlock grace: opening the app right after unlocking the
        // phone skips the prompt. The push self-queues through the
        // navigator's pending-route mechanism (this runs inside HOME's
        // buildView, while the navigator is mid-navigation).
        AppLockManager appLockManager = BaseApplication.of(activity).getProvider()
                .get(AppLockManager.class);
        if (!appLockManager.shouldEngageLock()) {
            // trust-veto (device-unlock grace) or feature-disabled: the
            // session is trusted — mark it unlocked, and flush the
            // notification intents MainActivity.onCreate may have stashed
            // while isLocked() was still true (no LockPage will exist to
            // drain them on this path; a no-op when nothing was stashed)
            appLockManager.markUnlocked();
            appLockManager.flushPendingIntents(mAppNotificationHandler);
            // initState runs during the async splash→home replace, which
            // lands AFTER MainActivity.onResume — onResume already held
            // FLAG_SECURE against the fresh (still-locked) manager, so
            // clear it here or screencaps stay black until the next
            // pause/resume cycle
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            return;
        }
        NavRoute currentRoute = mNavigator == null ? null : mNavigator.getCurrentRoute();
        String currentRouteName = currentRoute == null ? null : currentRoute.getRouteName();
        if (Routes.APP_LOCK_PAGE.equals(currentRouteName)) {
            return;
        }
        appLockManager.noteLockEngaged(AppLockManager.MODE_OVERLAY);
        mNavigator.push(Routes.APP_LOCK_PAGE);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_home, container, false);
        View menuItems = rootLayout.findViewById(R.id.menu_items);
        menuItems.setOnClickListener(this);
        View menuItemChecklists = rootLayout.findViewById(R.id.menu_item_checklists);
        menuItemChecklists.setOnClickListener(this);
        View menuStatistics = rootLayout.findViewById(R.id.menu_statistics);
        menuStatistics.setOnClickListener(this);
        View menuSettings = rootLayout.findViewById(R.id.menu_settings);
        menuSettings.setOnClickListener(this);
        View menuDonation = rootLayout.findViewById(R.id.menu_donation);
        menuDonation.setOnClickListener(this);
        mDrawerLayout = rootLayout.findViewById(R.id.drawer);
        mDrawerLayout.addDrawerListener(this);
        mAppBarSV.setTitle(activity.getString(R.string.home));
        mAppBarSV.setNavigationOnClick(mOnNavigationClicked);
        if (mIsDrawerOpen) {
            mDrawerLayout.open();
        }
        Button addItemButton = rootLayout.findViewById(R.id.button_add_item);
        addItemButton.setOnClickListener(this);
        Button addItemUsageButton = rootLayout.findViewById(R.id.button_add_item_usage);
        addItemUsageButton.setOnClickListener(this);
        Button addItemPurchaseButton = rootLayout.findViewById(R.id.button_add_item_purchase);
        addItemPurchaseButton.setOnClickListener(this);
        Button addItemMaintenanceButton = rootLayout.findViewById(R.id.button_add_item_maintenance);
        addItemMaintenanceButton.setOnClickListener(this);
        Button addItemReminderButton = rootLayout.findViewById(R.id.button_add_item_reminder);
        addItemReminderButton.setOnClickListener(this);
        Button addItemLendingButton = rootLayout.findViewById(R.id.button_add_item_lending);
        addItemLendingButton.setOnClickListener(this);
        Button addItemChecklistButton = rootLayout.findViewById(R.id.button_add_item_checklist);
        addItemChecklistButton.setOnClickListener(this);
        mButtonExport = rootLayout.findViewById(R.id.button_export);
        mButtonImport = rootLayout.findViewById(R.id.button_import);
        if (mButtonExport != null) {
            mButtonExport.setOnClickListener(this);
        }
        if (mButtonImport != null) {
            mButtonImport.setOnClickListener(this);
        }
        mButtonExportSpreadsheet = rootLayout.findViewById(R.id.button_export_spreadsheet);
        if (mButtonExportSpreadsheet != null) {
            mButtonExportSpreadsheet.setOnClickListener(this);
            if (!ExportSpreadsheetCmd.isSupported()) {
                mButtonExportSpreadsheet.setVisibility(View.GONE);
            }
        }
        // No API gate for the PDF button: PdfDocument is API 19+ and minSdk is
        // 21, so the XLSX button's isSupported() hiding does not apply here.
        mButtonExportPdfReport = rootLayout.findViewById(R.id.button_export_pdf_report);
        if (mButtonExportPdfReport != null) {
            mButtonExportPdfReport.setOnClickListener(this);
        }
        // No in-flight restore on rebuild: a mid-export rebuild keeps the
        // export flowing via the surviving disposers/dialog, and a re-tap
        // queues a second export — same exposure as the PDF/ZIP exports.
        mLocale = ConfigurationCompat.getLocales(activity.getResources().getConfiguration()).get(0);
        mCardDashboardInventory = rootLayout.findViewById(R.id.card_dashboard_inventory);
        mCardDashboardInventory.setOnClickListener(this);
        mCardDashboardReminders = rootLayout.findViewById(R.id.card_dashboard_reminders);
        mCardDashboardReminders.setOnClickListener(this);
        mTextDashboardInventoryCount = rootLayout.findViewById(R.id.text_dashboard_inventory_count);
        mTextDashboardInventoryValue = rootLayout.findViewById(R.id.text_dashboard_inventory_value);
        mContainerDashboardLowStock = rootLayout.findViewById(R.id.container_dashboard_low_stock);
        mContainerDashboardLowStock.setOnClickListener(this);
        mButtonDashboardShoppingList = rootLayout.findViewById(R.id.button_dashboard_shopping_list);
        mButtonDashboardShoppingList.setOnClickListener(this);
        mContainerDashboardExpiring = rootLayout.findViewById(R.id.container_dashboard_expiring);
        mContainerDashboardExpiring.setOnClickListener(this);
        mContainerDashboardExpiredGroup = rootLayout.findViewById(R.id.container_dashboard_expired_group);
        mContainerDashboardExpiredGroup.setOnClickListener(this);
        mContainerDashboardExpiringGroup = rootLayout.findViewById(R.id.container_dashboard_expiring_group);
        mContainerDashboardExpiringGroup.setOnClickListener(this);
        mContainerDashboardLocations = rootLayout.findViewById(R.id.container_dashboard_locations);
        mContainerDashboardLocations.setOnClickListener(this);
        mDividerDashboardLowStock = rootLayout.findViewById(R.id.divider_dashboard_low_stock);
        mDividerDashboardExpiring = rootLayout.findViewById(R.id.divider_dashboard_expiring);
        mDividerDashboardLocations = rootLayout.findViewById(R.id.divider_dashboard_locations);
        mTextDashboardExpiringSummary = rootLayout.findViewById(R.id.text_dashboard_expiring_summary);
        mTextDashboardExpiredSamples = rootLayout.findViewById(R.id.text_dashboard_expired_samples);
        mTextDashboardExpiringSoonSummary = rootLayout.findViewById(R.id.text_dashboard_expiring_soon_summary);
        mTextDashboardExpiringSamples = rootLayout.findViewById(R.id.text_dashboard_expiring_samples);
        mTextDashboardLowStockSummary = rootLayout.findViewById(R.id.text_dashboard_low_stock_summary);
        mTextDashboardLowStockSamples = rootLayout.findViewById(R.id.text_dashboard_low_stock_samples);
        mTextDashboardLocationsSummary = rootLayout.findViewById(R.id.text_dashboard_locations_summary);
        mTextDashboardLocationsSamples = rootLayout.findViewById(R.id.text_dashboard_locations_samples);
        mTextDashboardRemindersSummary = rootLayout.findViewById(R.id.text_dashboard_reminders_summary);
        mTextDashboardRemindersSamples = rootLayout.findViewById(R.id.text_dashboard_reminders_samples);
        ViewGroup containerAppBar = rootLayout.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, container));
        // An item can cross its expiry boundary (or a reminder pass) while the
        // process is alive without a notifier event, so recompute on each attach
        mDashboardCmd.refresh();
        mRxDisposer.add("createView_onNotificationEvent",
                mAppNotificationHandler.getItemReminderFlow()
                        .map(itemReminder -> mQueryItemCmd
                                .findItemStateByItemId(itemReminder.itemId)
                                .blockingGet())
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            NavRoute currentRoute = mNavigator.getCurrentRoute();
                            if (Routes.ITEMS_PAGE.equals(currentRoute.getRouteName())) {
                                mNavigator.push(Routes.ITEM_DETAIL_PAGE,
                                        ItemDetailPage.Args.forUpdate(itemState));
                            } else {
                                mNavigator.push(Routes.ITEMS_PAGE,
                                        ItemsPage.Args.showItem(itemState.getItemId()));
                            }
                        }));
        mRxDisposer.add("createView_onItemLendingNotificationEvent",
                mAppNotificationHandler.getItemLendingFlow()
                        .map(itemLending -> itemLending.itemId)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemId -> mNavigator.push(Routes.ITEM_LENDINGS_PAGE,
                                ItemLendingsPage.Args.with(itemId))));
        mRxDisposer.add("createView_onInventoryAlert",
                mAppNotificationHandler.getInventoryAlertFlow()
                        // recompute on a worker thread: the calculator issues
                        // blocking Room queries; honors the CURRENT alert
                        // settings, consistent with AlertDigestWorker's
                        // post-time gating
                        .observeOn(Schedulers.from(mExecutorService))
                        .map(requestId -> {
                            boolean expiryEnabled = mSettingsSharedPreferences.isExpiryAlertEnabled();
                            boolean lowStockEnabled = mSettingsSharedPreferences.isLowStockAlertEnabled();
                            Set<InventoryStatsCalculator.AlertType> types =
                                    EnumSet.noneOf(InventoryStatsCalculator.AlertType.class);
                            if (expiryEnabled) {
                                types.add(InventoryStatsCalculator.AlertType.EXPIRED);
                                types.add(InventoryStatsCalculator.AlertType.EXPIRING_SOON);
                            }
                            if (lowStockEnabled) {
                                types.add(InventoryStatsCalculator.AlertType.LOW_STOCK);
                            }
                            if (types.isEmpty()) {
                                return new ArrayList<Long>();
                            }
                            return mInventoryStatsCalculator.findAlertItemIds(types,
                                    new Date(), mSettingsSharedPreferences.getExpiryAlertLeadDays());
                        })
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemIds -> {
                            // a notification tap is an explicit user action, so
                            // always push regardless of the current page
                            if (itemIds.isEmpty()) {
                                mNavigator.push(Routes.ITEMS_PAGE);
                            } else {
                                Context context = mSvProvider.getContext();
                                String label = context.getString(
                                        R.string.filter_label_inventory_alerts, itemIds.size());
                                mNavigator.push(Routes.ITEMS_PAGE,
                                        ItemsPage.Args.filtered(itemIds, label));
                            }
                        }, throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
        // widget tap-through / launcher shortcut (issue #27): ids recomputed
        // at delivery time on the executor (see the helpers below)
        mRxDisposer.add("createView_onWidgetNav",
                mAppNotificationHandler.getWidgetNavFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .map(this::resolveWidgetNavTarget)
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::navigateFromWidget,
                                throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
        mRxDisposer.add("createView_onDashboardData",
                mDashboardCmd.getDashboardFlow()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::renderDashboard));
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mAppBarSV.dispose(activity);
        mAppBarSV = null;
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mDrawerLayout = null;
        mOnNavigationClicked = null;
        mButtonExport = null;
        mButtonImport = null;
        mButtonExportSpreadsheet = null;
        mButtonExportPdfReport = null;
        mCardDashboardInventory = null;
        mCardDashboardReminders = null;
        mTextDashboardInventoryCount = null;
        mTextDashboardInventoryValue = null;
        mContainerDashboardLowStock = null;
        mButtonDashboardShoppingList = null;
        mContainerDashboardExpiring = null;
        mContainerDashboardExpiredGroup = null;
        mContainerDashboardExpiringGroup = null;
        mContainerDashboardLocations = null;
        mDividerDashboardLowStock = null;
        mDividerDashboardExpiring = null;
        mDividerDashboardLocations = null;
        mTextDashboardExpiringSummary = null;
        mTextDashboardExpiredSamples = null;
        mTextDashboardExpiringSoonSummary = null;
        mTextDashboardExpiringSamples = null;
        mTextDashboardLowStockSummary = null;
        mTextDashboardLowStockSamples = null;
        mTextDashboardLocationsSummary = null;
        mTextDashboardLocationsSamples = null;
        mTextDashboardRemindersSummary = null;
        mTextDashboardRemindersSamples = null;
        mDashboardData = null;
        mInventoryStatsCalculator = null;
        mSettingsSharedPreferences = null;
        mLocale = null;
    }

    /**
     * Home handles every back scenario itself and always returns
     * {@link NavBackPressResult#noPop()}: under the v0.0.75 contract the
     * navigator owns the pops, so each branch declares "keep the stack" and
     * performs its own outcome. Returning null instead would hand the
     * decision back to the navigator, whose default is a pop — and on the
     * empty home stack that degenerates into popInitialRoute →
     * exitWhenStackEmpty → a second finishActivity (double-finish), so noPop()
     * is load-bearing in every branch below.
     */
    @Override
    public NavBackPressResult onBackPressed(View currentView, Activity activity, INavigator navigator) {
        if (mDrawerLayout.isOpen()) {
            // back with the drawer open closes the drawer, nothing else
            mDrawerLayout.close();
            return NavBackPressResult.noPop();
        }
        long currentMilis = System.currentTimeMillis();
        if ((currentMilis - mLastBackPressMilis) < 1000) {
            // double-back within the window exits: this activity is the last
            // route, so noPop() (NOT null) is required here — null would let
            // the navigator pop the empty stack and trigger its
            // popInitialRoute/exitWhenStackEmpty path on top of the finish
            navigator.finishActivity(null);
            return NavBackPressResult.noPop();
        }
        // single back: hint the user that another back within 1s exits
        mLastBackPressMilis = currentMilis;
        mSvProvider.get(ILogger.class).i(TAG,
                activity.getString(R.string.toast_back_press_exit));
        return NavBackPressResult.noPop();
    }

    @Override
    public void onActivityResult(View currentView, Activity activity, INavigator navigator, int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_CODE_IMPORT && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                performImport(activity, uri);
            }
        }
    }

    @Override
    public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
    }

    @Override
    public void onDrawerOpened(@NonNull View drawerView) {
        mIsDrawerOpen = true;
    }

    @Override
    public void onDrawerClosed(@NonNull View drawerView) {
        mIsDrawerOpen = false;
    }

    @Override
    public void onDrawerStateChanged(int newState) {
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.menu_items) {
            mNavigator.push(Routes.ITEMS_PAGE);
        } else if (id == R.id.menu_item_checklists) {
            mNavigator.push(Routes.ITEM_CHECKLISTS_PAGE);
        } else if (id == R.id.menu_statistics) {
            mNavigator.push(Routes.STATISTICS_PAGE);
        } else if (id == R.id.menu_settings) {
            mNavigator.push(Routes.SETTINGS_PAGE);
        } else if (id == R.id.menu_donation) {
            mNavigator.push(Routes.DONATIONS_PAGE);
        } else if (id == R.id.button_add_item) {
            mNavigator.push(Routes.ITEM_DETAIL_PAGE);
        } else if (id == R.id.button_add_item_usage) {
            mNavigator.push(Routes.ITEM_SELECT_PAGE,
                    (navigator, navRoute, activity, currentView) -> itemSelectedForUsage(navRoute));
        } else if (id == R.id.button_add_item_purchase) {
            mNavigator.push(Routes.ITEM_SELECT_PAGE,
                    (navigator, navRoute, activity, currentView) -> itemSelectedForPurchase(navRoute));
        } else if (id == R.id.button_add_item_maintenance) {
            mNavigator.push(Routes.ITEM_SELECT_PAGE,
                    (navigator, navRoute, activity, currentView) -> itemSelectedForMaintenance(navRoute));
        } else if (id == R.id.button_add_item_reminder) {
            mNavigator.push(Routes.ITEM_SELECT_PAGE,
                    (navigator, navRoute, activity, currentView) -> itemSelectedForReminder(navRoute));
        } else if (id == R.id.button_add_item_lending) {
            mNavigator.push(Routes.ITEM_SELECT_PAGE,
                    (navigator, navRoute, activity, currentView) -> itemSelectedForLending(navRoute));
        } else if (id == R.id.button_add_item_checklist) {
            mNavigator.push(Routes.ITEM_CHECKLIST_ADD_PAGE);
        } else if (id == R.id.button_export) {
            doExport((Activity) view.getContext());
        } else if (id == R.id.button_export_spreadsheet) {
            Activity activity = (Activity) view.getContext();
            // options first, then the export: the dialog pops with a Boolean
            // (null = canceled) and only a confirmed result starts the flow
            mNavigator.push(Routes.COMMON_EXPORT_OPTIONS_DIALOG,
                    ExportOptionsSVDialog.Args.newArgs(activity.getString(R.string.export_spreadsheet)),
                    (navigator, navRoute, activity2, currentView) -> {
                        Serializable result = navRoute.getRouteResult();
                        if (result instanceof Boolean) {
                            doExportSpreadsheet(activity2, (Boolean) result);
                        }
                    });
        } else if (id == R.id.button_export_pdf_report) {
            Activity activity = (Activity) view.getContext();
            mNavigator.push(Routes.COMMON_EXPORT_OPTIONS_DIALOG,
                    ExportOptionsSVDialog.Args.newArgs(activity.getString(R.string.export_pdf_report)),
                    (navigator, navRoute, activity2, currentView) -> {
                        Serializable result = navRoute.getRouteResult();
                        if (result instanceof Boolean) {
                            doExportPdfReport(activity2, (Boolean) result);
                        }
                    });
        } else if (id == R.id.button_import) {
            doImport((Activity) view.getContext());
        } else if (id == R.id.card_dashboard_inventory) {
            mNavigator.push(Routes.ITEMS_PAGE);
        } else if (id == R.id.container_dashboard_low_stock) {
            navigateToAlertItems("home_alert_items_low_stock",
                    EnumSet.of(InventoryStatsCalculator.AlertType.LOW_STOCK),
                    R.string.filter_label_low_stock);
        } else if (id == R.id.button_dashboard_shopping_list) {
            generateShoppingList();
        } else if (id == R.id.container_dashboard_expired_group) {
            navigateToAlertItems("home_alert_items_expired",
                    EnumSet.of(InventoryStatsCalculator.AlertType.EXPIRED),
                    R.string.filter_label_expired);
        } else if (id == R.id.container_dashboard_expiring_group) {
            navigateToAlertItems("home_alert_items_expiring_soon",
                    EnumSet.of(InventoryStatsCalculator.AlertType.EXPIRING_SOON),
                    R.string.filter_label_expiring_soon);
        } else if (id == R.id.container_dashboard_expiring) {
            // the combined parent row is the fallback tap target when the
            // group sub-rows are hidden (expired XOR expiring-soon only)
            navigateToAlertItems("home_alert_items_expiring",
                    EnumSet.of(InventoryStatsCalculator.AlertType.EXPIRED,
                            InventoryStatsCalculator.AlertType.EXPIRING_SOON),
                    R.string.filter_label_expiring);
        } else if (id == R.id.container_dashboard_locations) {
            navigateToLocatedItems();
        } else if (id == R.id.card_dashboard_reminders) {
            mNavigator.push(Routes.ITEM_REMINDERS_PAGE);
        }
    }

    /**
     * Deep-links into the items list filtered to the located items. The id
     * set is PRECOMPUTED by DashboardCmd at refresh time (see
     * {@link DashboardData#locationItemIds}), so this handler never touches
     * a DAO on the main thread. If the set resolved empty (the located
     * items are gone since the last refresh), the unfiltered list opens
     * instead — the same fallback the alert rows use.
     */
    private void navigateToLocatedItems() {
        DashboardData dashboardData = mDashboardData;
        List<Long> locationItemIds = dashboardData == null
                ? new ArrayList<>() : dashboardData.locationItemIds;
        if (locationItemIds.isEmpty()) {
            mNavigator.push(Routes.ITEMS_PAGE);
            return;
        }
        Context context = mSvProvider.getContext();
        // the chip label counts LOCATIONS to match the tapped dashboard row
        // (which shows locationCount, "N locations") - not the deep-link's
        // item-id count, which is a different number the user never saw
        // (dashboardData is non-null here: a non-empty id set implies it)
        String label = context.getString(
                R.string.filter_label_locations, dashboardData.locationCount);
        mNavigator.push(Routes.ITEMS_PAGE,
                ItemsPage.Args.filtered(locationItemIds, label));
    }

    /**
     * Resolves a widget tap-through / launcher-shortcut navigation request on
     * the executor thread: for an alert row, the currently affected item ids
     * are recomputed (blocking Room queries must not run on the main thread).
     * Shortcut requests pass through untouched.
     */
    private WidgetNavTarget resolveWidgetNavTarget(AppNotificationHandler.WidgetNav widgetNav) {
        if (widgetNav.alertType == null) {
            return new WidgetNavTarget(widgetNav, null);
        }
        Date now = new Date();
        int leadDays = mSettingsSharedPreferences.getExpiryAlertLeadDays();
        List<Long> itemIds = mInventoryStatsCalculator.findAlertItemIds(
                EnumSet.of(widgetNav.alertType), now, leadDays);
        return new WidgetNavTarget(widgetNav, itemIds);
    }

    /**
     * Performs the widget tap-through / launcher-shortcut navigation on the
     * main thread: the add-item shortcut routes to the same destination the
     * home page's own add-item button uses, the scan-barcode shortcut pushes
     * the scanner WITH a route-result listener (see
     * {@link #handleScanShortcutResult(NavRoute)}), an alert row pushes the
     * pre-filtered items list with the localized filter chip label, and an
     * alert that resolved empty since the widget rendered falls back to the
     * unfiltered list — mirroring the dashboard rows. The widget header is
     * decorative (no PendingIntent), so the three alert rows are the only
     * widget tap-throughs. A widget tap is an explicit user action, so the
     * push happens regardless of the current page.
     */
    private void navigateFromWidget(WidgetNavTarget target) {
        AppNotificationHandler.WidgetNav widgetNav = target.widgetNav;
        if (widgetNav.shortcut != null) {
            if (AppNotificationHandler.WIDGET_SHORTCUT_NEW_ITEM.equals(widgetNav.shortcut)) {
                mNavigator.push(Routes.ITEM_DETAIL_PAGE);
            } else if (AppNotificationHandler.WIDGET_SHORTCUT_SCAN_BARCODE
                    .equals(widgetNav.shortcut)) {
                mNavigator.push(mNavBarcodeConfig.route_scanBarcodePage(),
                        (navigator, navRoute, activity, currentView) ->
                                handleScanShortcutResult(navRoute));
            }
            return;
        }
        List<Long> itemIds = target.itemIds;
        if (itemIds == null || itemIds.isEmpty()) {
            // the alerts resolved since the widget rendered; fall back to the
            // full list
            mNavigator.push(Routes.ITEMS_PAGE);
            return;
        }
        int labelRes;
        switch (widgetNav.alertType) {
            case EXPIRED:
                labelRes = R.string.filter_label_expired;
                break;
            case EXPIRING_SOON:
                labelRes = R.string.filter_label_expiring_soon;
                break;
            default:
                labelRes = R.string.filter_label_low_stock;
                break;
        }
        Context context = mSvProvider.getContext();
        String label = context.getString(labelRes, itemIds.size());
        mNavigator.push(Routes.ITEMS_PAGE, ItemsPage.Args.filtered(itemIds, label));
    }

    /**
     * Consumes the scan-barcode shortcut's scanner result. ScanBarcodePage
     * ALWAYS finishes with {@code pop(Result.with(...))} (a null barcode on
     * cancel), so the result listener is load-bearing: pushing without one
     * would silently discard the scan. Mirrors ItemListSV's scan-to-recall
     * behavior: a UNIQUE barcode match opens that item's detail page,
     * anything else (no match, several matches, or a canceled/empty scan)
     * falls back to the full items list — unlike the item list, HomePage has
     * no search box to feed the barcode into.
     */
    private void handleScanShortcutResult(NavRoute navRoute) {
        String barcode = mNavBarcodeConfig.result_scanBarcodePage_barcode(navRoute);
        if (barcode == null) {
            return;
        }
        // keyed RxDisposer subscription: a re-scan replaces the previous
        // lookup instead of stacking duplicates (the cmd runs its DAO call
        // on the executor internally)
        mRxDisposer.add("home_scan_shortcut_result",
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
                                        ItemDetailPage.Args.forUpdate(itemStates.get(0)));
                            } else {
                                mNavigator.push(Routes.ITEMS_PAGE);
                            }
                        }));
    }

    /**
     * Navigates to the items list filtered down to the items currently
     * affected by the requested alert types. The computation runs on a worker
     * thread: the calculator issues blocking Room queries, which the main
     * thread must never touch. If every alert resolved in the meantime, the
     * unfiltered list opens instead.
     */
    private void navigateToAlertItems(String disposerKey,
                                      Set<InventoryStatsCalculator.AlertType> types,
                                      int labelRes) {
        Context context = mSvProvider.getContext();
        // keyed RxDisposer subscription: a re-tap replaces the previous
        // computation instead of stacking duplicates
        mRxDisposer.add(disposerKey,
                Single.fromCallable(() -> {
                    Date now = new Date();
                    int leadDays = mSettingsSharedPreferences.getExpiryAlertLeadDays();
                    return mInventoryStatsCalculator.findAlertItemIds(types, now, leadDays);
                })
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemIds -> {
                            if (itemIds.isEmpty()) {
                                // alerts resolved since the row appeared;
                                // fall back to the full list
                                mNavigator.push(Routes.ITEMS_PAGE);
                            } else {
                                String label = context.getString(labelRes, itemIds.size());
                                mNavigator.push(Routes.ITEMS_PAGE,
                                        ItemsPage.Args.filtered(itemIds, label));
                            }
                        }, throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
    }

    /**
     * Generates the designated shopping list from the current low-stock items
     * and opens it (check-off is manual — the stock update is a follow-up
     * issue). The button is disabled for the in-flight run: the command
     * serializes its find-or-create, but a second tap would still queue a
     * duplicate run and double-navigate. Toasts go through the logger so they
     * surface like the import/export result messages.
     */
    private void generateShoppingList() {
        Context context = mSvProvider.getContext();
        mButtonDashboardShoppingList.setEnabled(false);
        // keyed RxDisposer subscription: a re-tap replaces the previous
        // computation instead of stacking duplicates
        mRxDisposer.add("home_generate_shopping_list",
                mGenerateShoppingListCmd.execute()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(shoppingListResult -> {
                            mButtonDashboardShoppingList.setEnabled(true);
                            if (shoppingListResult.lowStockCount == 0) {
                                // the dashboard row was stale: nothing to shop for
                                mLogger.i(TAG, context.getString(R.string.no_low_stock_items));
                                return;
                            }
                            if (shoppingListResult.addedCount > 0) {
                                mLogger.i(TAG, context.getString(
                                        R.string.shopping_list_added_,
                                        shoppingListResult.addedCount));
                            } else {
                                mLogger.i(TAG, context.getString(R.string.shopping_list_up_to_date_));
                            }
                            // Repeated runs must not stack duplicate detail
                            // pages of the same list: skip the push when the
                            // top route is already this checklist's detail
                            // page (a-navigator exposes the pushed args via
                            // NavRoute.getRouteArgs). The first push from the
                            // dashboard always happens — the top route is
                            // HomePage then, and after a back it is again.
                            NavRoute currentRoute = mNavigator.getCurrentRoute();
                            if (Routes.ITEM_CHECKLIST_DETAIL_PAGE.equals(currentRoute.getRouteName())
                                    && currentRoute.getRouteArgs()
                                    instanceof ItemChecklistDetailPage.Args) {
                                Long topChecklistId =
                                        ((ItemChecklistDetailPage.Args) currentRoute.getRouteArgs())
                                                .getChecklistId();
                                if (topChecklistId != null
                                        && topChecklistId == shoppingListResult.checklistId) {
                                    return;
                                }
                            }
                            mNavigator.push(Routes.ITEM_CHECKLIST_DETAIL_PAGE,
                                    ItemChecklistDetailPage.Args.with(shoppingListResult.checklistId));
                        }, throwable -> {
                            mButtonDashboardShoppingList.setEnabled(true);
                            mLogger.e(TAG, throwable.getMessage(), throwable);
                        }));
    }

    private void renderDashboard(DashboardData dashboardData) {
        // the flow may still deliver after this view is disposed (the
        // subscription is only replaced on the next createView)
        if (mCardDashboardInventory == null) {
            return;
        }
        Context context = mCardDashboardInventory.getContext();
        // kept for the locations row's click handler (its deep-link id set
        // is precomputed by DashboardCmd)
        mDashboardData = dashboardData;
        mTextDashboardInventoryCount.setText(String.valueOf(dashboardData.totalItems));
        if (dashboardData.inventoryValue != null) {
            NumberFormat numberFormat = NumberFormat.getNumberInstance(mLocale);
            numberFormat.setMaximumFractionDigits(2);
            mTextDashboardInventoryValue.setText(
                    numberFormat.format(dashboardData.inventoryValue));
        } else {
            mTextDashboardInventoryValue.setText("-");
        }
        int expiringTotal = dashboardData.expiredCount + dashboardData.expiringCount;
        if (expiringTotal > 0) {
            mTextDashboardExpiringSummary.setText(
                    String.valueOf(dashboardData.expiredCount));
            mTextDashboardExpiredSamples.setText(
                    joinExpiringSamples(dashboardData.expiredSamples));
            mTextDashboardExpiringSoonSummary.setText(
                    String.valueOf(dashboardData.expiringCount));
            mTextDashboardExpiringSamples.setText(
                    joinExpiringSamples(dashboardData.expiringSamples));
            mContainerDashboardExpiring.setVisibility(View.VISIBLE);
        } else {
            mContainerDashboardExpiring.setVisibility(View.GONE);
        }
        if (dashboardData.expiredCount > 0) {
            mContainerDashboardExpiredGroup.setVisibility(View.VISIBLE);
        } else {
            mContainerDashboardExpiredGroup.setVisibility(View.GONE);
        }
        if (dashboardData.expiringCount > 0) {
            mContainerDashboardExpiringGroup.setVisibility(View.VISIBLE);
        } else {
            mContainerDashboardExpiringGroup.setVisibility(View.GONE);
        }
        if (dashboardData.lowStockCount > 0) {
            mTextDashboardLowStockSummary.setText(
                    String.valueOf(dashboardData.lowStockCount));
            mTextDashboardLowStockSamples.setText(
                    joinLowStockSamples(context, dashboardData.lowStockSamples));
            mContainerDashboardLowStock.setVisibility(View.VISIBLE);
            mDividerDashboardLowStock.setVisibility(View.VISIBLE);
        } else {
            mContainerDashboardLowStock.setVisibility(View.GONE);
            mDividerDashboardLowStock.setVisibility(View.GONE);
        }
        if (dashboardData.lowStockCount > 0 && expiringTotal > 0) {
            mDividerDashboardExpiring.setVisibility(View.VISIBLE);
        } else {
            mDividerDashboardExpiring.setVisibility(View.GONE);
        }
        if (dashboardData.locationCount > 0
                && !dashboardData.locationItemIds.isEmpty()) {
            mTextDashboardLocationsSummary.setText(
                    String.valueOf(dashboardData.locationCount));
            mTextDashboardLocationsSamples.setText(
                    TextUtils.join("\n", dashboardData.locationSamples));
            mContainerDashboardLocations.setVisibility(View.VISIBLE);
            // the divider only matters when a row actually sits above this
            // one (same pairwise rule as the expiring divider)
            boolean anyRowAbove = dashboardData.lowStockCount > 0 || expiringTotal > 0;
            mDividerDashboardLocations.setVisibility(
                    anyRowAbove ? View.VISIBLE : View.GONE);
        } else {
            mContainerDashboardLocations.setVisibility(View.GONE);
            mDividerDashboardLocations.setVisibility(View.GONE);
        }
        if (dashboardData.upcomingReminders.isEmpty()) {
            mTextDashboardRemindersSummary.setText(
                    context.getString(R.string.dashboard_no_upcoming_reminders));
            mTextDashboardRemindersSamples.setText("");
            mCardDashboardReminders.setVisibility(View.GONE);
        } else {
            mTextDashboardRemindersSummary.setText(context.getString(
                    R.string.dashboard_upcoming_reminders_,
                    dashboardData.upcomingReminderCount));
            mTextDashboardRemindersSamples.setText(
                    joinReminderSamples(dashboardData.upcomingReminders));
            mCardDashboardReminders.setVisibility(View.VISIBLE);
        }
    }

    private String joinExpiringSamples(List<Item> items) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM", mLocale);
        List<String> samples = new ArrayList<>();
        if (items != null) {
            for (Item item : items) {
                if (item.expiredDateTime != null) {
                    samples.add(item.name + " — " + dateFormat.format(item.expiredDateTime));
                } else {
                    samples.add(item.name);
                }
            }
        }
        return TextUtils.join("\n", samples);
    }

    private String joinLowStockSamples(Context context, List<Item> items) {
        List<String> samples = new ArrayList<>();
        if (items != null) {
            for (Item item : items) {
                if (item.minAmount != null) {
                    samples.add(context.getString(R.string.dashboard_low_stock_item_,
                            item.name, item.minAmount));
                } else {
                    samples.add(item.name);
                }
            }
        }
        return TextUtils.join("\n", samples);
    }

    private String joinReminderSamples(List<ItemReminder> itemReminders) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM", mLocale);
        List<String> samples = new ArrayList<>();
        if (itemReminders != null) {
            for (ItemReminder itemReminder : itemReminders) {
                if (itemReminder.reminderDateTime != null) {
                    samples.add(itemReminder.message + " — "
                            + dateFormat.format(itemReminder.reminderDateTime));
                } else {
                    samples.add(itemReminder.message);
                }
            }
        }
        return TextUtils.join("\n", samples);
    }

    private void doExport(Activity activity) {
        setLoading(true);
        // library progress dialog (a-navigator v0.0.75): the typed Args
        // streams live message updates via updateMessage
        ProgressSVDialog.Args args = mNavExtDialogConfig.args_progressDialog(
                activity.getString(R.string.export_data),
                activity.getString(R.string.export_progress_gathering));
        mNavigator.push(mNavExtDialogConfig.route_progressDialog(), args);
        // updateMessage is synchronized and internally posts to the main
        // thread (latest-wins), so no observeOn is needed here
        mRxDisposer.add("home_export_progress",
                mExportCmd.getProgressFlow()
                        .subscribe(args::updateMessage, throwable -> {
                        })
        );
        mRxDisposer.add("home_export_execute",
                mExportCmd.execute()
                        .observeOn(AndroidSchedulers.mainThread())
                        .doFinally(() -> mNavigator.pop())
                        .subscribe(
                                zipFile -> {
                                    setLoading(false);
                                    UiUtils.shareFile(activity, zipFile,
                                            activity.getString(R.string.share_backup_file));
                                },
                                throwable -> {
                                    setLoading(false);
                                    mLogger.e(TAG, activity.getString(R.string.export_failed), throwable);
                                }
                        )
        );
    }

    private void showExportingState() {
        setLoading(true);
    }

    /**
     * Runs the XLSX spreadsheet export with the user's archived-items choice
     * (from {@link ExportOptionsSVDialog}); the actual flow is identical to the
     * pre-archive-dialog version.
     */
    private void doExportSpreadsheet(Activity activity, boolean includeArchived) {
        showExportingState();
        // library progress dialog (a-navigator v0.0.75): the typed Args
        // streams live message updates via updateMessage
        ProgressSVDialog.Args args = mNavExtDialogConfig.args_progressDialog(
                activity.getString(R.string.export_spreadsheet),
                activity.getString(R.string.export_spreadsheet_progress_writing));
        mNavigator.push(mNavExtDialogConfig.route_progressDialog(), args);
        // keyed RxDisposer subscriptions: a re-attach replaces the previous
        // subscription per key instead of stacking duplicates.
        // updateMessage is thread-safe (posts to the main thread itself), so
        // the progress subscription needs no observeOn
        mRxDisposer.add("home_export_spreadsheet_progress",
                mExportSpreadsheetCmd.getProgressFlow()
                        .subscribe(args::updateMessage, throwable -> {
                        })
        );
        mRxDisposer.add("home_export_spreadsheet_execute",
                mExportSpreadsheetCmd.execute(includeArchived)
                        .observeOn(AndroidSchedulers.mainThread())
                        .doFinally(() -> mNavigator.pop())
                        .subscribe(
                                file -> {
                                    setLoading(false);
                                    UiUtils.shareFile(activity, file,
                                            activity.getString(R.string.share_spreadsheet_file),
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                                },
                                throwable -> {
                                    setLoading(false);
                                    mLogger.e(TAG, activity.getString(R.string.export_spreadsheet_failed), throwable);
                                }
                        )
        );
    }

    /**
     * Runs the PDF inventory report export with the user's archived-items
     * choice (from {@link ExportOptionsSVDialog}); the actual flow is identical
     * to the pre-archive-dialog version.
     */
    private void doExportPdfReport(Activity activity, boolean includeArchived) {
        showExportingState();
        // library progress dialog (a-navigator v0.0.75): the typed Args
        // streams live message updates via updateMessage
        ProgressSVDialog.Args args = mNavExtDialogConfig.args_progressDialog(
                activity.getString(R.string.export_pdf_report),
                activity.getString(R.string.export_pdf_report_progress_writing));
        mNavigator.push(mNavExtDialogConfig.route_progressDialog(), args);
        // keyed RxDisposer subscriptions: a re-attach replaces the previous
        // subscription per key instead of stacking duplicates.
        // updateMessage is thread-safe (posts to the main thread itself), so
        // the progress subscription needs no observeOn
        mRxDisposer.add("home_export_pdf_report_progress",
                mExportPdfReportCmd.getProgressFlow()
                        .subscribe(args::updateMessage, throwable -> {
                        })
        );
        mRxDisposer.add("home_export_pdf_report_execute",
                mExportPdfReportCmd.execute(includeArchived)
                        .observeOn(AndroidSchedulers.mainThread())
                        .doFinally(() -> mNavigator.pop())
                        .subscribe(
                                file -> {
                                    setLoading(false);
                                    UiUtils.shareFile(activity, file,
                                            activity.getString(R.string.share_pdf_report_file),
                                            "application/pdf");
                                },
                                throwable -> {
                                    setLoading(false);
                                    mLogger.e(TAG, activity.getString(R.string.export_pdf_report_failed), throwable);
                                }
                        )
        );
    }

    private void doImport(Activity activity) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        activity.startActivityForResult(intent, REQUEST_CODE_IMPORT);
    }

    private void performImport(Activity activity, Uri uri) {
        setLoading(true);
        // library progress dialog (a-navigator v0.0.75): the typed Args
        // streams live message updates via updateMessage
        ProgressSVDialog.Args args = mNavExtDialogConfig.args_progressDialog(
                activity.getString(R.string.import_data),
                activity.getString(R.string.import_progress_extracting));
        mNavigator.push(mNavExtDialogConfig.route_progressDialog(), args);
        // updateMessage is synchronized and internally posts to the main
        // thread (latest-wins), so no observeOn is needed here
        mRxDisposer.add("home_import_progress",
                mImportCmd.getProgressFlow()
                        .subscribe(args::updateMessage, throwable -> {
                        })
        );
        mRxDisposer.add("home_import_execute",
                Single.fromCallable(() -> mFileHelper.createTempFile("backup_import.zip", uri))
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .flatMap(tempFile -> mImportCmd.execute(tempFile))
                        .observeOn(AndroidSchedulers.mainThread())
                        .doFinally(() -> mNavigator.pop())
                        .subscribe(
                                count -> {
                                    setLoading(false);
                                    mLogger.i(TAG, activity.getString(R.string.import_success, count));
                                },
                                throwable -> {
                                    setLoading(false);
                                    mLogger.e(TAG, activity.getString(R.string.import_failed), throwable);
                                }
                        )
        );
    }

    private void setLoading(boolean loading) {
        if (mButtonExport != null) {
            mButtonExport.setEnabled(!loading);
        }
        if (mButtonImport != null) {
            mButtonImport.setEnabled(!loading);
        }
        if (mButtonExportSpreadsheet != null) {
            mButtonExportSpreadsheet.setEnabled(!loading);
        }
        if (mButtonExportPdfReport != null) {
            mButtonExportPdfReport.setEnabled(!loading);
        }
    }

    private void itemSelectedForReminder(NavRoute navRoute) {
        ItemSelectPage.Result result = ItemSelectPage.Result.of(navRoute);
        if (result != null) {
            ItemState itemState = result.getItemState();
            mNavigator.push(Routes.ITEM_REMINDER_DETAIL_PAGE,
                    ItemReminderDetailPage.Args.with(itemState.getItemId()));
        }
    }

    private void itemSelectedForLending(NavRoute navRoute) {
        ItemSelectPage.Result result = ItemSelectPage.Result.of(navRoute);
        if (result != null) {
            ItemState itemState = result.getItemState();
            mNavigator.push(Routes.ITEM_LENDINGS_PAGE,
                    ItemLendingsPage.Args.with(itemState.getItemId()));
        }
    }

    private void itemSelectedForUsage(NavRoute navRoute) {
        ItemSelectPage.Result result = ItemSelectPage.Result.of(navRoute);
        if (result != null) {
            ItemState itemState = result.getItemState();
            mNavigator.push(Routes.ITEM_USAGE_DETAIL_PAGE,
                    ItemUsageDetailPage.Args.with(itemState.getItemId()));
        }
    }

    private void itemSelectedForPurchase(NavRoute navRoute) {
        ItemSelectPage.Result result = ItemSelectPage.Result.of(navRoute);
        if (result != null) {
            ItemState itemState = result.getItemState();
            mNavigator.push(Routes.ITEM_PURCHASE_DETAIL_PAGE,
                    ItemPurchaseDetailPage.Args.with(itemState.getItemId()));
        }
    }

    private void itemSelectedForMaintenance(NavRoute navRoute) {
        ItemSelectPage.Result result = ItemSelectPage.Result.of(navRoute);
        if (result != null) {
            ItemState itemState = result.getItemState();
            mNavigator.push(Routes.ITEM_MAINTENANCE_DETAIL_PAGE,
                    ItemMaintenanceDetailPage.Args.with(itemState.getItemId()));
        }
    }

    /**
     * Widget tap-through navigation request paired with its executor-time
     * resolution: {@code itemIds} is null for shortcut requests and for
     * alert rows whose id set could not be computed (the shortcut branch
     * never needs it).
     */
    private static final class WidgetNavTarget {
        private final AppNotificationHandler.WidgetNav widgetNav;
        private final List<Long> itemIds;

        private WidgetNavTarget(AppNotificationHandler.WidgetNav widgetNav,
                                List<Long> itemIds) {
            this.widgetNav = widgetNav;
            this.itemIds = itemIds;
        }
    }
}
