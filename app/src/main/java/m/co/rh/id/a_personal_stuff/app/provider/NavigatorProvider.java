package m.co.rh.id.a_personal_stuff.app.provider;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.view.LayoutInflater;

import androidx.collection.ArrayMap;

import java.util.LinkedHashMap;
import java.util.Map;

import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.MainActivity;
import m.co.rh.id.a_personal_stuff.app.ui.page.ArchivedItemsPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.DonationsPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ExportOptionsSVDialog;
import m.co.rh.id.a_personal_stuff.app.ui.page.HomePage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemDetailPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.LockPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemFilterPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemMultiSelectPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemSelectPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemsPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemStockMovementsPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.LocationPickerPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.SplashPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.TagsMultiSelectPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.StatisticsPage;
import m.co.rh.id.a_personal_stuff.barcode.ui.NavBarcodeConfig;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.ImageViewPage;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.InputSVDialog;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.SelectionPage;
import m.co.rh.id.a_personal_stuff.item_maintenance.ui.page.ItemMaintenanceDetailPage;
import m.co.rh.id.a_personal_stuff.item_maintenance.ui.page.ItemMaintenancesPage;
import m.co.rh.id.a_personal_stuff.item_purchase.ui.page.ItemPurchaseDetailPage;
import m.co.rh.id.a_personal_stuff.item_purchase.ui.page.ItemPurchasesPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.AppItemChecklistDetailPage;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemChecklistAddPage;
import m.co.rh.id.a_personal_stuff.item_checklist.ui.page.ItemChecklistSelectPage;
import m.co.rh.id.a_personal_stuff.item_checklist.ui.page.ItemChecklistsPage;
import m.co.rh.id.a_personal_stuff.item_lending.ui.page.ItemLendingDetailPage;
import m.co.rh.id.a_personal_stuff.item_lending.ui.page.ItemLendingsPage;
import m.co.rh.id.a_personal_stuff.item_reminder.ui.page.ItemReminderDetailPage;
import m.co.rh.id.a_personal_stuff.item_reminder.ui.page.ItemRemindersPage;
import m.co.rh.id.a_personal_stuff.item_usage.ui.page.ItemUsageDetailPage;
import m.co.rh.id.a_personal_stuff.item_usage.ui.page.ItemUsagesPage;
import m.co.rh.id.a_personal_stuff.settings.ui.page.SettingsPage;
import m.co.rh.id.anavigator.NavConfiguration;
import m.co.rh.id.anavigator.Navigator;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.StatefulViewFactory;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderDisposable;

@SuppressWarnings("rawtypes")
public class NavigatorProvider implements ProviderDisposable {
    private Application mApplication;
    private Provider mProvider;
    private NavExtDialogConfig mNavExtDialogConfig;
    private NavBarcodeConfig mNavBarcodeConfig;
    private Map<Class<? extends Activity>, Navigator> mActivityNavigatorMap;

    public NavigatorProvider(Application application, Provider provider) {
        mApplication = application;
        mProvider = provider;
        mActivityNavigatorMap = new LinkedHashMap<>();
        mNavExtDialogConfig = mProvider.get(NavExtDialogConfig.class);
        mNavBarcodeConfig = mProvider.get(NavBarcodeConfig.class);
        setupMainActivityNavigator();
    }

    public INavigator getNavigator(Activity activity) {
        return mActivityNavigatorMap.get(activity.getClass());
    }

    @SuppressLint("InflateParams")
    @SuppressWarnings("unchecked")
    private Navigator setupMainActivityNavigator() {
        Map<String, StatefulViewFactory> navMap = new ArrayMap<>();
        navMap.put(Routes.SPLASH_PAGE, (args, activity) -> new SplashPage(Routes.HOME_PAGE));
        navMap.put(Routes.HOME_PAGE, (args, activity) -> new HomePage());
        // always registered (not only as initial route): the lock page is
        // also pushed over restored stacks by MainActivity's lock-gate
        // listener and can be deserialized from a snapshot where it was top
        navMap.put(Routes.APP_LOCK_PAGE, (args, activity) -> new LockPage());
        navMap.put(Routes.SETTINGS_PAGE, (args, activity) -> new SettingsPage());
        navMap.put(Routes.DONATIONS_PAGE, (args, activity) -> new DonationsPage());
        navMap.put(Routes.ITEMS_PAGE, (args, activity) -> new ItemsPage());
        navMap.put(Routes.ARCHIVED_ITEMS_PAGE, (args, activity) -> new ArchivedItemsPage());
        navMap.put(Routes.STATISTICS_PAGE, (args, activity) -> new StatisticsPage());
        navMap.put(Routes.ITEM_DETAIL_PAGE, (args, activity) -> new ItemDetailPage());
        navMap.put(Routes.ITEM_SELECT_PAGE, (args, activity) -> new ItemSelectPage());
        navMap.put(Routes.ITEM_MULTI_SELECT_PAGE, (args, activity) -> new ItemMultiSelectPage());
        navMap.put(Routes.ITEM_TAGS_MULTI_SELECT_PAGE, (args, activity) -> new TagsMultiSelectPage(TagsMultiSelectPage.Args.of(args)));
        navMap.put(Routes.ITEM_FILTER_PAGE, (args, activity) -> new ItemFilterPage(ItemFilterPage.Args.of(args)));
        navMap.put(Routes.ITEM_LOCATION_PICKER_PAGE, (args, activity) -> new LocationPickerPage(LocationPickerPage.Args.of(args)));
        navMap.put(Routes.ITEM_USAGES_PAGE, (args, activity) -> new ItemUsagesPage());
        navMap.put(Routes.ITEM_USAGE_DETAIL_PAGE, (args, activity) -> new ItemUsageDetailPage());
        navMap.put(Routes.ITEM_PURCHASES_PAGE, (args, activity) -> new ItemPurchasesPage());
        navMap.put(Routes.ITEM_PURCHASE_DETAIL_PAGE, (args, activity) -> new ItemPurchaseDetailPage());
        navMap.put(Routes.ITEM_STOCK_MOVEMENTS_PAGE, (args, activity) -> new ItemStockMovementsPage());
        navMap.put(Routes.ITEM_MAINTENANCES_PAGE, (args, activity) -> new ItemMaintenancesPage());
        navMap.put(Routes.ITEM_MAINTENANCE_DETAIL_PAGE, (args, activity) -> new ItemMaintenanceDetailPage());
        navMap.put(Routes.ITEM_REMINDERS_PAGE, (args, activity) -> new ItemRemindersPage());
        navMap.put(Routes.ITEM_REMINDER_DETAIL_PAGE, (args, activity) -> new ItemReminderDetailPage());
        navMap.put(Routes.ITEM_CHECKLISTS_PAGE, (args, activity) -> new ItemChecklistsPage(ItemChecklistsPage.Args.of(args)));
        navMap.put(Routes.ITEM_CHECKLIST_ADD_PAGE, (args, activity) -> new ItemChecklistAddPage());
        navMap.put(Routes.ITEM_CHECKLIST_DETAIL_PAGE, (args, activity) -> new AppItemChecklistDetailPage());
        navMap.put(Routes.ITEM_CHECKLIST_SELECT_PAGE, (args, activity) -> new ItemChecklistSelectPage(ItemChecklistSelectPage.Args.of(args)));
        navMap.put(Routes.ITEM_LENDINGS_PAGE, (args, activity) -> new ItemLendingsPage());
        navMap.put(Routes.ITEM_LENDING_DETAIL_PAGE, (args, activity) -> new ItemLendingDetailPage());
        navMap.put(Routes.COMMON_IMAGEVIEW, (args, activity) -> new ImageViewPage());
        navMap.put(Routes.COMMON_SELECTION, (args, activity) -> new SelectionPage());
        navMap.put(Routes.COMMON_INPUT_DIALOG, (args, activity) -> new InputSVDialog());
        navMap.put(Routes.COMMON_EXPORT_OPTIONS_DIALOG, (args, activity) -> new ExportOptionsSVDialog());
        navMap.putAll(mNavExtDialogConfig.getNavMap());
        navMap.putAll(mNavBarcodeConfig.getNavMap());
        NavConfiguration.Builder<Activity, StatefulView> navBuilder =
                new NavConfiguration.Builder(Routes.SPLASH_PAGE, navMap);
        navBuilder.setRequiredComponent(mProvider);
        navBuilder.setMainHandler(mProvider.get(Handler.class));
        navBuilder.setLoadingView(LayoutInflater.from(mProvider.getContext())
                .inflate(R.layout.page_splash, null));
        NavConfiguration<Activity, StatefulView> navConfiguration = navBuilder.build();
        Navigator navigator = new Navigator(MainActivity.class, navConfiguration);
        mActivityNavigatorMap.put(MainActivity.class, navigator);
        mApplication.registerActivityLifecycleCallbacks(navigator);
        mApplication.registerComponentCallbacks(navigator);
        return navigator;
    }

    @Override
    public void dispose(Context context) {
        if (mActivityNavigatorMap != null && !mActivityNavigatorMap.isEmpty()) {
            for (Map.Entry<Class<? extends Activity>, Navigator> navEntry : mActivityNavigatorMap.entrySet()) {
                Navigator navigator = navEntry.getValue();
                mApplication.unregisterActivityLifecycleCallbacks(navigator);
                mApplication.unregisterComponentCallbacks(navigator);
            }
            mActivityNavigatorMap.clear();
        }
        mActivityNavigatorMap = null;
        mProvider = null;
        mApplication = null;
    }
}
