package m.co.rh.id.a_personal_stuff.app.provider.command;

import m.co.rh.id.a_personal_stuff.item_checklist.provider.ItemChecklistCmdProviderModule;
import m.co.rh.id.a_personal_stuff.item_lending.provider.ItemLendingCmdProviderModule;
import m.co.rh.id.a_personal_stuff.item_maintenance.provider.ItemMaintenanceCmdProviderModule;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.ItemPurchaseCmdProviderModule;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.ItemReminderCmdProviderModule;
import m.co.rh.id.a_personal_stuff.item_usage.provider.ItemUsageCmdProviderModule;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

public class CommandProviderModule implements ProviderModule {
    @Override
    public void provides(ProviderRegistry providerRegistry, Provider provider) {
        // Page-scoped lazy creation (the PagedItemCmd pattern): this shared module is
        // registered into every nested provider (including every item card's), so
        // registerAsync here would eagerly instantiate a full-stats DashboardCmd — with its
        // DB reads and notifier subscriptions — once per provider. Lazy defers creation
        // until a page actually requests it (currently only HomePage).
        providerRegistry.registerLazy(DashboardCmd.class, () -> new DashboardCmd(provider));
        providerRegistry.registerLazy(GenerateShoppingListCmd.class, () -> new GenerateShoppingListCmd(provider));
        providerRegistry.registerLazy(NewItemCmd.class, () -> new NewItemCmd(provider));
        providerRegistry.registerLazy(UpdateItemCmd.class, () -> new UpdateItemCmd(provider));
        providerRegistry.registerLazy(DeleteItemCmd.class, () -> new DeleteItemCmd(provider));
        providerRegistry.registerLazy(ArchiveItemCmd.class, () -> new ArchiveItemCmd(provider));
        providerRegistry.registerLazy(ArchiveItemsCmd.class, () -> new ArchiveItemsCmd(provider));
        providerRegistry.registerLazy(DeleteItemsCmd.class, () -> new DeleteItemsCmd(provider));
        providerRegistry.registerLazy(SetItemsLocationCmd.class, () -> new SetItemsLocationCmd(provider));
        providerRegistry.registerLazy(AddItemsTagsCmd.class, () -> new AddItemsTagsCmd(provider));
        providerRegistry.registerLazy(RemoveItemsTagsCmd.class, () -> new RemoveItemsTagsCmd(provider));
        providerRegistry.registerLazy(DuplicateItemCmd.class, () -> new DuplicateItemCmd(provider));
        providerRegistry.registerLazy(PagedItemCmd.class, () -> new PagedItemCmd(provider));
        providerRegistry.registerLazy(QueryItemCmd.class, () -> new QueryItemCmd(provider));
        providerRegistry.registerLazy(DeleteItemImageCmd.class, () -> new DeleteItemImageCmd(provider));
        providerRegistry.registerLazy(NewItemImageCmd.class, () -> new NewItemImageCmd(provider));
        providerRegistry.registerLazy(DeleteItemTagCmd.class, () -> new DeleteItemTagCmd(provider));
        providerRegistry.registerLazy(NewItemTagCmd.class, () -> new NewItemTagCmd(provider));
        providerRegistry.registerLazy(NewItemLocationCmd.class, () -> new NewItemLocationCmd(provider));
        providerRegistry.registerLazy(UpdateItemLocationCmd.class, () -> new UpdateItemLocationCmd(provider));
        providerRegistry.registerLazy(DeleteItemLocationCmd.class, () -> new DeleteItemLocationCmd(provider));
        providerRegistry.registerLazy(ExportCmd.class, () -> new ExportCmd(provider));
        providerRegistry.registerLazy(ExportSpreadsheetCmd.class, () -> new ExportSpreadsheetCmd(provider));
        providerRegistry.registerLazy(ExportPdfReportCmd.class, () -> new ExportPdfReportCmd(provider));
        providerRegistry.registerLazy(ImportCmd.class, () -> new ImportCmd(provider));
        providerRegistry.registerLazy(StatisticsCmd.class, () -> new StatisticsCmd(provider));
        providerRegistry.registerModule(new ItemUsageCmdProviderModule());
        providerRegistry.registerModule(new ItemPurchaseCmdProviderModule());
        providerRegistry.registerModule(new ItemMaintenanceCmdProviderModule());
        providerRegistry.registerModule(new ItemReminderCmdProviderModule());
        providerRegistry.registerModule(new ItemChecklistCmdProviderModule());
        providerRegistry.registerModule(new ItemLendingCmdProviderModule());
    }
}
