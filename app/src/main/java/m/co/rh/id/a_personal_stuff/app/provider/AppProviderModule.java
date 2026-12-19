package m.co.rh.id.a_personal_stuff.app.provider;

import android.app.Application;

import m.co.rh.id.a_personal_stuff.app.provider.command.CommandProviderModule;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppItemNavigation;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.app.provider.component.AutoBackupScheduler;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryAlertScheduler;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.app.provider.component.OrphanSweep;
import m.co.rh.id.a_personal_stuff.app.provider.component.WidgetRefreshCoordinator;
import m.co.rh.id.a_personal_stuff.app.provider.component.WidgetUpdateScheduler;
import m.co.rh.id.a_personal_stuff.app.provider.service.ExportService;
import m.co.rh.id.a_personal_stuff.app.provider.service.StatisticsService;
import m.co.rh.id.a_personal_stuff.barcode.provider.BarcodeProviderModule;
import m.co.rh.id.a_personal_stuff.base.provider.BaseProviderModule;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.RxProviderModule;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.ItemMaintenanceProviderModule;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.ItemPurchaseProviderModule;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.ItemChecklistProviderModule;
import m.co.rh.id.a_personal_stuff.item_lending.provider.ItemLendingProviderModule;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.ItemReminderProviderModule;
import m.co.rh.id.a_personal_stuff.item_usage.provider.ItemUsageProviderModule;
import m.co.rh.id.a_personal_stuff.settings.provider.SettingsProviderModule;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

public class AppProviderModule implements ProviderModule {

    private final Application mApplication;

    public AppProviderModule(Application application) {
        mApplication = application;
    }

    @Override
    public void provides(ProviderRegistry providerRegistry, Provider provider) {
        providerRegistry.registerModule(new BaseProviderModule());
        providerRegistry.registerModule(new CommandProviderModule());
        providerRegistry.registerModule(new RxProviderModule());
        providerRegistry.registerModule(new BarcodeProviderModule());
        providerRegistry.registerModule(new ItemUsageProviderModule());
        providerRegistry.registerModule(new ItemPurchaseProviderModule());
        providerRegistry.registerModule(new ItemMaintenanceProviderModule());
        providerRegistry.registerModule(new ItemReminderProviderModule());
        providerRegistry.registerModule(new ItemChecklistProviderModule());
        providerRegistry.registerModule(new ItemLendingProviderModule());
        providerRegistry.registerModule(new SettingsProviderModule());

        providerRegistry.registerLazy(AppNotificationHandler.class, () -> new AppNotificationHandler(provider));
        providerRegistry.registerLazy(AppItemNavigation.class, AppItemNavigation::new);
        providerRegistry.registerLazy(InventoryStatsCalculator.class, () -> new InventoryStatsCalculator(provider));
        providerRegistry.registerLazy(ExportService.class, () -> new ExportService(provider));
        providerRegistry.registerLazy(StatisticsService.class, () -> new StatisticsService(provider));
        providerRegistry.registerAsync(InventoryAlertScheduler.class, () -> new InventoryAlertScheduler(provider));
        providerRegistry.registerAsync(AutoBackupScheduler.class, () -> new AutoBackupScheduler(provider));
        providerRegistry.registerAsync(OrphanSweep.class, () -> new OrphanSweep(provider));
        // widget refresh wiring (issue #27): constructor side effects like the
        // schedulers — the coordinator owns the change/unlock subscriptions
        // (ProviderDisposable, disposed with the provider) and the scheduler
        // enrolls the ~6h periodic render
        providerRegistry.registerAsync(WidgetUpdateScheduler.class, () -> new WidgetUpdateScheduler(provider));
        providerRegistry.registerAsync(WidgetRefreshCoordinator.class, () -> new WidgetRefreshCoordinator(provider));

        providerRegistry.registerPool(IStatefulViewProvider.class, () -> new StatefulViewProvider(provider));
        // it is safer to register navigator last in case it needs dependency from all above, provider can be passed here
        providerRegistry.register(NavigatorProvider.class, () -> new NavigatorProvider(mApplication, provider));
    }
}
