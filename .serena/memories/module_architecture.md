# Module Architecture

Modular Single-Activity Architecture. 9 Gradle modules (see `settings.gradle`):

| Module | Purpose |
|--------|---------|
| `:app` | `MainActivity`, `MainApplication`, DI setup, `NavigatorProvider` (route → StatefulViewFactory), dashboard overview card (`DashboardCmd`, `InventoryStatsCalculator`), daily alert digest (`InventoryAlertScheduler`, `AlertDigestWorker`) with alert-aware deep links (`PagedItemCmd` id-set filter, `InventoryStatsCalculator.findAlertItemIds()`), manual + scheduled backup (`AutoBackupScheduler`/`AutoBackupWorker`); all data exports live in the stateless `ExportService` (ZIP backup, PDF report, XLSX spreadsheet API 26+) behind thin Rx commands (`ExportCmd`, `ExportPdfReportCmd`, `ExportSpreadsheetCmd`) |
| `:base` | Shared entities (`Item`, `ItemImage`, `ItemTag`), DAOs, Rx utilities, `DbMigration`, Room migrations, shared UI (`AppBar`, `ImageSV`, `SelectionPage`) |
| `:barcode` | Camera1 + ZXing scanning (`ScanBarcodePage`, `ScanBarcodePreview`) |
| `:item-usage` | `ItemUsage` entity/DAO/commands/pages |
| `:item-purchase` | `ItemPurchase` entity/DAO/commands/pages + cascade-delete event handler |
| `:item-maintenance` | `ItemMaintenance` entity/DAO/commands/pages |
| `:item-reminder` | `ItemReminder`, WorkManager alarm scheduling |
| `:item-checklist` | `ItemChecklist`, `ItemChecklistItem` |
| `:settings` | `SettingsPage`, theme + Material You dynamic colors toggle, alert settings (expiry/low-stock toggles, lead time, digest name cap), item view mode (detailed/compact), auto-backup settings (`AutoBackupMenuSV`), licenses page (licenses.html generated at build time) |

## Database strategy
Multiple Room databases, one per feature module (decoupled, independently extractable):
- `AppDatabase` (base): AndroidNotification, Item, ItemImage, ItemTag, ItemLocation — **version 5** (MIGRATION_1_2 min_amount, 2_3 archived, 3_4 barcode index, 4_5 item_location table + item.location_id; locations/rooms data layer, issue #19)
- `ItemUsageDatabase` — **version 2** (adds `usage_date_time`)
- `ItemMaintenanceDatabase`, `ItemChecklistDatabase`, `ItemPurchaseDatabase`, `ItemReminderDatabase` — one DB each
- Schemas exported per module (`schemas/` dirs); explicit migrations registered in each DB's provider module

## Core patterns (all modules follow these)
1. **StatefulView navigation**: single `MainActivity` hosts all screens; pages implement `StatefulView<Activity>` (lifecycle: `createView()` → `dispose()`), NO Fragments/Activities per screen. Route strings in `Routes`; mapped in `NavigatorProvider`.
2. **a-provider DI**: scopes = Application (`MainApplication`) → Activity (`MainActivity`) → per-StatefulView. Registration via `ProviderModule` implementations: `register()`, `registerLazy()`, `registerAsync()`, `registerPool()`.
3. **Command pattern**: stateless `*Cmd` classes (e.g. `NewItemCmd`, `QueryItemCmd`, `PagedItemMaintenanceCmd`); run on `ExecutorService`; return RxJava `Single<T>`/`Observable<T>`. Heavy/blocking work belongs in a stateless `*Service` and the command stays a thin Rx adapter over it — precedent: `ExportCmd`/`ExportPdfReportCmd`/`ExportSpreadsheetCmd` all adapt `ExportService` methods, each exposing `execute()` + `getProgressFlow()` (`PublishSubject<String>` adapted via `ProgressListener`); `ExportService` keeps per-run mutable state in per-run inner writer classes (`ReportWriter`, `SpreadsheetWriter`).
4. **ChangeNotifier event bus**: per module, RxJava `PublishSubject` → `Flowable` streams (`itemAdded()` → `getAddedItemFlow()` etc.). `*EventHandler` classes subscribe cross-module: 5 handlers listen to base `ItemChangeNotifier` for cascade deletes on item deletion (usage, purchase, maintenance, checklist items, reminders + WorkManager work cancel).
5. **Repository pattern**: `*Repo` wraps DAOs (e.g. `AndroidNotificationRepo` → `AndroidNotificationDao`).
6. **Module contributor contract**: data-bearing feature modules register contributors into base's `ModuleContributorRegistry` synchronously inside their `ProviderModule.provides()` — 4 kinds: `ModuleBackupContributor` (backup/export/import), `ModuleSpreadsheetContributor` (XLSX sheets), `ModuleDashboardContributor` (dashboard inputs), `ModulePdfContributor` (3-method PDF-report contract: `getSummaryColumnKey`/`getSummaryDates`/`getRecords` — :app `ExportService` merges STRUCTURALLY, appending each contributor's date column at the summary table's date-column anchor and concatenating per-item `ItemPdfRecord` lists, both in contributor registration order, so two modules serving the same item is the expected case with no collision policy; all PDF layout/pagination/drawing stays in :app `ExportService$ReportWriter`, and column-header/record-label string keys resolve via the shared `resolveContributorString` `Resources.getIdentifier` mechanism).

When adding a feature: entity → DAO → database/provider module → commands → change notifier (+ event handler if cross-module) → StatefulView page(s) → route registration in `:app`; data-bearing modules additionally register their contributors (backup/spreadsheet/dashboard/pdf kinds) in the module's ProviderModule and add an OrphanSweep branch (see `ModuleBackupContributor` javadoc).