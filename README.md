# a-personal-stuff

![Languages](https://img.shields.io/github/languages/top/rh-id/a-personal-stuff)
![Downloads](https://img.shields.io/github/downloads/rh-id/a-personal-stuff/total)
![GitHub release (by tag)](https://img.shields.io/github/downloads/rh-id/a-personal-stuff/latest/total)
![Release](https://img.shields.io/github/v/release/rh-id/a-personal-stuff)
![Android CI](https://github.com/rh-id/a-personal-stuff/actions/workflows/gradlew-build.yml/badge.svg)
![Release Build](https://github.com/rh-id/a-personal-stuff/actions/workflows/android-release.yml/badge.svg)
![Emulator Test](https://github.com/rh-id/a-personal-stuff/actions/workflows/android-emulator-test.yml/badge.svg)

This is an open-source Native Android rewrite of the "My-Personal-Stuff" app (originally Flutter). It serves as a practical demonstration and production-ready implementation of the [a-navigator](https://github.com/rh-id/a-navigator) and [a-provider](https://github.com/rh-id/a-provider) libraries.

The app is designed to track, manage, and remind you of your personal belongings—whether it's tracking food expiration, organizing warehouse-like logistics at home, or managing maintenance schedules.

## Features
*   **Item Management**: Easily add, edit, and organize items.
*   **Dashboard Overview Card**: The dashboard leads with an inventory overview — total item count, total inventory value (Σ price × amount), expired and expiring-soon counts with sample items, low-stock items, and an upcoming-reminders card; tapping the low-stock / expired / expiring-soon rows jumps to the item list pre-filtered to the affected items behind a clearable chip, other rows jump to their lists, and the card live-refreshes on data changes.
*   **Daily Inventory Alert Digest**: A periodic WorkManager job (24 h cycle) posts a single self-replacing "Inventory needs attention (N)" notification listing up to a configurable cap (3/5/10, default 5) expired, expiring-soon, and low-stock items; expiry alerts use a configurable lead time (3/7/14 days, default 7), and both alert types can be toggled in Settings → Alerts (both default on).
*   **Per-Item Low Stock Threshold**: Optionally set a "low stock alert threshold" on the item form; low stock is computed from derived remaining stock (amount − Σ usage + Σ purchases) compared against the threshold, and it surfaces in the dashboard card, the daily digest, and the spreadsheet export.
*   **Smart Reminders**: Set up notifications for expiration dates or custom events.
*   **Usage Tracking**: Log when and how much of an item is used.
*   **Purchase Tracking**: Track when items are purchased or acquired.
*   **Stock Movements**: Unified view of item usage and purchase history per item.
*   **Statistics**: A dedicated statistics page (main menu → Statistics) with spending per month as a 12-month bar chart (device-local month buckets, missing months gap-filled at zero), the top 5 most-consumed items ranked by total used amount, and inventory summary cards showing the total inventory value (Σ price × amount) and the expired item count; the page live-refreshes on item, usage and purchase changes.
*   **Checklists**: Create checklists over your items (e.g. a packing list when moving home), track progress by checking items off.
*   **Maintenance Logs**: Keep track of repairs or maintenance tasks for specific items.
*   **Barcode Support**: Scan 1D barcodes using the device camera and the ZXing library for quick input, recall and searching — items with a barcode can be opened directly on their Open Food Facts or sibling Open Beauty / Open Products / Open Pet Food Facts product page (via the item card menu and the item form).
*   **Backup & Restore**: Export and import full app data as ZIP files, including images and thumbnails (backup format version 2, which adds the low stock threshold; version 1 backups still import).
*   **Automatic Backup**: Scheduled backup (configurable interval in days, default every 30 days) to a folder you choose via the system folder picker (works with local storage or any SAF provider such as an SD card or cloud drive); keeps the newest 5 backups, runs only when the battery isn't low, and is toggleable in Settings (off by default).
*   **Spreadsheet Export**: Export all data as sheets of a single .xlsx workbook (Items, Usages, Purchases, Maintenances, Reminders, Checklists and Checklist Items) — the Items sheet now includes a low stock alert threshold column; requires Android 8.0 (API 26)+, the export button is hidden on older devices.
*   **PDF Inventory Report**: Export an insurance-ready PDF report (cover page with item/value totals, a summary table with a date column per contributor, and per-item detail blocks with photos and first-purchase date/cost) — driven by each feature module's registered PDF contributor, so the content is identical to what the dashboard reports; totals come from `ItemDao` (`sumInventoryValue`/`countItems`), first-purchase data from the purchase contributor, and photos render within a 500-photo budget past which placeholders are drawn.
*   **Item Duplication**: Duplicate an existing item including its images and tags.
*   **Dynamic Colors (Material You)**: The UI follows your wallpaper's color palette on supported devices (Android 12+), with an on/off toggle in Settings (on by default when supported).
*   **Item View Mode**: Switch item lists between detailed and compact rows (persisted preference, detailed by default).
*   **Multilingual Support**: Available in 11 languages (English, German, Estonian, French, Indonesian, Icelandic, Italian, Norwegian Bokmål, Norwegian Nynorsk, Romansh, Chinese).

## User Workflow

The application is designed around a central Dashboard (`HomePage`) that provides quick access to all major functions.

1.  **Dashboard**: The entry point: presents an inventory overview card (counts, inventory value, expired/expiring, low stock, upcoming reminders) and lets you navigate to different lists or quickly add new entries.
2.  **Adding an Item**:
    *   Click "Add Item" on the dashboard.
    *   Fill in details (Name, Image, Tags).
    *   Save to store it in the local database.
3.  **Tracking Usage/Maintenance/Reminders**:
    *   These are linked to specific items.
    *   From the dashboard, click "Add Usage" or "Add Maintenance".
    *   Select the target item from the list.
    *   Log the details (e.g., amount used, maintenance performed).

## Architecture & Modular Design

This project follows a **Modular Single-Activity Architecture**, emphasizing separation of concerns and scalability.

### Core Libraries
*   **[a-navigator](https://github.com/rh-id/a-navigator)**: Handles navigation. The app uses a single `MainActivity`, and all screens are implemented as `StatefulView`s (View-based architecture) rather than Fragments or Activities.
*   **[a-provider](https://github.com/rh-id/a-provider)**: A lightweight Dependency Injection (DI) framework used to manage services, repositories, and UI components.
*   **RxJava3**: Used heavily for reactive programming, handling asynchronous operations, and event buses.

### Modular Structure
The codebase is split into feature-centric modules to enforce boundaries:

| Module | Purpose |
|--------|---------|
| `:app` | Main entry point containing MainActivity, DI setup, navigation routing, and app-level commands for Item CRUD, duplicate, backup/restore, XLSX, and PDF report export operations, the dashboard overview card (DashboardCmd, InventoryStatsCalculator), and the daily inventory alert digest (InventoryAlertScheduler, AlertDigestWorker), automatic scheduled backup (AutoBackupScheduler, AutoBackupWorker, AutoBackupFileUtil) |
| `:base` | Shared utilities, entities (Item, ItemImage, ItemTag), common DAOs, base provider modules, Rx utilities, logging infrastructure, Room migrations (DbMigration), shared UI components (AppBar, ImageSV, SelectionPage), and the per-module contributor contract (ModuleContributorRegistry in base.contributor) |
| `:barcode` | Barcode scanning functionality using the camera (Camera1 API) with ZXing barcode decoding, with ScanBarcodePage and ScanBarcodePreview components (flash toggle when supported, vibration feedback on successful scan) |
| `:item-usage` | Item usage tracking feature with entities (ItemUsage, ItemUsageImage), commands, DAO, and UI pages (ItemUsagesPage, ItemUsageDetailPage) |
| `:item-purchase` | Item purchase tracking feature with entities (ItemPurchase, ItemPurchaseImage), commands, DAO, event handler for cascade delete, and UI pages (ItemPurchasesPage, ItemPurchaseDetailPage) |
| `:item-maintenance` | Item maintenance tracking with entities (ItemMaintenance, ItemMaintenanceImage), commands, DAO, and UI pages (ItemMaintenancesPage, ItemMaintenanceDetailPage) |
| `:item-checklist` | Checklist feature with entities (ItemChecklist, ItemChecklistItem), commands, DAO, and UI pages (ItemChecklistsPage, ItemChecklistDetailPage) |
| `:item-reminder` | Reminder and alarm scheduling using WorkManager with entities (ItemReminder), commands, DAO, and UI pages (ItemRemindersPage, ItemReminderDetailPage) |
| `:settings` | App configuration and preferences with SettingsPage, theme management (system/light/dark) with a Material You dynamic colors toggle, item view mode (detailed/compact) preference, alert settings (expiry/low-stock toggles, lead time, digest cap), the automatic backup settings menu (AutoBackupMenuSV: enable toggle, interval, folder picker), log viewing, and a licenses page rendered from a licenses.html generated at build time |

### Database Strategy
Instead of a monolithic database, the app uses **Multiple Room Databases**, one for each feature module:

| Database | Module | Entities |
|----------|--------|----------|
| `AppDatabase` | base | AndroidNotification, Item, ItemImage, ItemTag |
| `ItemMaintenanceDatabase` | item-maintenance | ItemMaintenance, ItemMaintenanceImage |
| `ItemUsageDatabase` | item-usage | ItemUsage, ItemUsageImage |
| `ItemChecklistDatabase` | item-checklist | ItemChecklist, ItemChecklistItem |
| `ItemPurchaseDatabase` | item-purchase | ItemPurchase, ItemPurchaseImage |
| `ItemReminderDatabase` | item-reminder | ItemReminder |

This ensures that modules remain decoupled and can be maintained or extracted independently. Each database has its own DAO registered separately to decouple from the database instance. Schemas are exported per module (`schemas/` directories) and versioned with explicit Room migrations registered in each database's provider module: `AppDatabase` is at version 4 (`DbMigration.MIGRATION_1_2` adds the `item.min_amount` low stock threshold column, `MIGRATION_2_3` adds the `item.archived` column, `MIGRATION_3_4` adds an index on `item.barcode`) and `ItemUsageDatabase` is at version 2 (adds `usage_date_time`).

### Architectural Patterns

#### 1. Single-Activity Architecture with StatefulView Pattern
- Single `MainActivity` hosts all screens via `Navigator`
- All pages implement `StatefulView<Activity>` instead of using Fragments
- StatefulView lifecycle: `createView()` → `dispose()`
- Navigation uses route strings defined in `Routes` class
- Route configuration in `NavigatorProvider` maps route names to StatefulViewFactory

#### 2. Dependency Injection (DI) with a-provider
- Global Provider scope (Application-level) initialized in `MainApplication`
- Activity Provider scope (Activity-level) created in `MainActivity`
- StatefulView Provider scope (View-level) created per page
- Modules register dependencies using `ProviderModule` interface
- Registration types:
  - `register()`: Eager instantiation
  - `registerLazy()`: Lazy instantiation (created on first access)
  - `registerAsync()`: Asynchronous instantiation (created in background)
  - `registerPool()`: Pool of instances for StatefulViews

#### 3. Command Pattern
Business logic is encapsulated using the **Command Pattern**:
- Commands are stateless classes (e.g., `NewItemCmd`, `QueryItemCmd`, `PagedItemMaintenanceCmd`)
- Each command performs a specific business operation
- Commands execute on background threads via `ExecutorService`
- Commands return RxJava types (`Single<T>`, `Observable<T>`) to the UI
- Example: `NewItemCmd.execute(ItemState)` returns `Single<ItemState>`

#### 4. Event Bus / Notifier Pattern
- Each module has a `ChangeNotifier` class for event-driven updates
- Notifiers use RxJava `PublishSubject` to emit events
- Notifiers expose `Flowable` streams for subscribers
- Pattern: `itemAdded()`, `itemUpdated()`, `itemDeleted()` → `getAddedItemFlow()`, `getUpdatedItemFlow()`, `getDeletedItemFlow()`
- Notifiers also provide convenience methods like `getAnyItemUsageChangeFlow()`, `getAnyItemUsageImageChangeFlow()`, `getAnyItemPurchaseChangeFlow()`, and `getAnyItemPurchaseImageChangeFlow()` for simplified subscriptions
- Event handlers (`*EventHandler` classes) listen to base module events and trigger feature-specific actions
- Example: five handlers subscribed to `ItemChangeNotifier` perform cascade deletions when an item is deleted: `ItemUsageEventHandler`, `ItemPurchaseEventHandler`, `ItemMaintenanceEventHandler`, `ItemChecklistEventHandler` (deletes the item's checklist entries only, not the checklists), and `ItemReminderEventHandler` (deletes reminders and cancels their WorkManager unique work)

#### 5. Repository Pattern
- Repositories encapsulate data access logic
- Example: `AndroidNotificationRepo` wraps `AndroidNotificationDao`
- Repositories handle complex queries and data transformations

#### 6. Per-Module Contributor Contract (ModuleContributorRegistry)
- `:base` hosts the `ModuleContributorRegistry` (package `base.contributor`), which collects 4 contributor kinds registered synchronously by each feature module inside `provides()` (never `registerAsync` — the registry must exist before modules register)
- `ModuleBackupContributor`: backup.json sections + image dirs; import with id remap
- `ModuleSpreadsheetContributor`: XLSX sheets, keyset-paged
- `ModuleDashboardContributor`: refresh triggers + stock deltas
- `ModulePdfContributor`: PDF report — per-module summary date column + per-item dated records
- Merge semantics are structural (registration order); two modules contributing to the same item is the expected case
- Labels/column headers are `:app`-owned string resource key NAMES (modules must not hard-code user-visible text)
- A new data-bearing module must also add an OrphanSweep branch (see the base `ModuleBackupContributor` javadoc)

### Architecture Diagram

```mermaid
graph TB
    subgraph "Application Layer"
        MA[MainActivity]
        NP[NavigatorProvider]
        NAV[Navigator]
    end

    subgraph "Base Module"
        BP[BaseProviderModule]
        DBP[DatabaseProviderModule]
        RX[RxProviderModule]
        AD[AppDatabase]
        ID[ItemDao]
        ICN[ItemChangeNotifier]
    end

    subgraph "Feature Module Example: item-maintenance"
        IMP[ItemMaintenanceProviderModule]
        IDP[ItemMaintenanceDatabaseProviderModule]
        ICP[ItemMaintenanceCmdProviderModule]
        IMDB[ItemMaintenanceDatabase]
        IMD[ItemMaintenanceDao]
        IMCN[ItemMaintenanceChangeNotifier]
        IMEH[ItemMaintenanceEventHandler]
        IMFC[ItemMaintenanceFileHelper]
        NIC[NewItemMaintenanceCmd]
        QIC[QueryItemMaintenanceCmd]
        PIC[PagedItemMaintenanceCmd]
        IMPs[ItemMaintenancesPage]
        IMPDP[ItemMaintenanceDetailPage]
    end

    MA -->|creates| NP
    NP -->|manages| NAV
    NAV -->|navigates to| StatefulView[StatefulView Pages]

    MA -->|initializes| Provider[Provider DI Container]
    Provider -->|registers| BP
    Provider -->|registers| RX
    BP -->|registers| DBP

    Provider -->|registers| IMP
    IMP -->|registers| IDP
    IMP -->|registers| ICP
    ICP -->|provides| NIC
    ICP -->|provides| QIC
    ICP -->|provides| PIC
    IMP -->|provides| IMCN
    IMP -->|provides| IMEH
    IMP -->|provides| IMFC

    IDP -->|provides| IMDB
    IMDB -->|provides| IMD

    DBP -->|provides| AD
    AD -->|provides| ID

    NIC -->|uses| IMD
    QIC -->|uses| IMD
    NIC -->|emits to| IMCN
    IMEH -->|listens to| ICN
    IMCN -->|notifies| StatefulView

    IMPs -->|invokes| QIC
    PIC -->|invokes| IMD

    StatefulView -->|injects dependencies via| Provider
    Command[NIC/QIC/PIC] -->|injects dependencies via| Provider
```

### Logical Flow

#### Startup Sequence
1.  **MainApplication**: Initializes global `Provider` (DI container) and registers `AppProviderModule` with all feature modules; registers `InventoryAlertScheduler` (async), which enqueues the unique daily periodic `AlertDigestWorker` work so the inventory alert digest is scheduled on every app start; initializes the POI spreadsheet context on Android 8.0+ (for XLSX export); installs a default uncaught-exception handler that logs the crash and then disposes the `Provider`
2.  **MainActivity**:
    *   Creates Activity-scoped Provider with `RxProviderModule`
    *   Retrieves global Provider via `BaseApplication.of(this).getProvider()`
    *   Gets `NavigatorProvider` which sets up navigation routes
    *   Sets up `RxDisposer` for subscription lifecycle
    *   Sets up theme change listener via `SettingsSharedPreferences`
    *   Registers back press handler
    *   Processes any pending notifications
    *   Forwards `onActivityResult` / `onRequestPermissionsResult` to the `Navigator`
    *   Re-processes notifications on `onNewIntent`
3.  **Navigator**:
    *   Loads `SplashPage` as initial route
    *   After initialization (or splash timeout), routes to `HomePage`
4.  **HomePage**:
    *   Creates nested Provider for StatefulView scope
    *   Injects required dependencies (`ExecutorService`, `AppNotificationHandler`, `RxDisposer`, `QueryItemCmd`, `DashboardCmd`)
    *   Sets up drawer navigation and button click handlers
    *   Subscribes to notification events to navigate to appropriate pages
    *   Renders the inventory overview card from `DashboardCmd` (debounced refresh on data/setting changes) and, via alert-aware deep links, navigates to a pre-filtered `ItemsPage` (clearable chip) when the daily digest notification or an affected overview-card row is tapped

```mermaid
sequenceDiagram
    participant OS as Android OS
    participant App as MainApplication
    participant GP as Global Provider
    participant AP as Activity Provider
    participant SV as StatefulView Provider
    participant Activity as MainActivity
    participant NP as NavigatorProvider
    participant Nav as Navigator
    participant Splash as SplashPage
    participant Home as HomePage

    OS->>App: onCreate()
    App->>GP: Create Provider with AppProviderModule
    GP->>GP: Register all modules (Base, ItemUsage, ItemMaintenance, etc.)

    OS->>Activity: onCreate()
    Activity->>AP: Create Provider with RxProviderModule
    Activity->>GP: Get global provider
    GP->>NP: Get NavigatorProvider
    NP->>NP: Setup navigation routes (map route names to StatefulViewFactory)
    NP->>Nav: Return Navigator instance
    Nav->>Splash: Push SplashPage as initial route
    Splash->>Home: Push HomePage after initialization
    Home->>SV: Create nested provider for StatefulView
    SV->>Home: Inject dependencies
    Home-->>Activity: Render Dashboard
```

#### Runtime Interaction Flow
1.  **User Interaction**: User clicks a button in a `StatefulView` (e.g., "Add Item")
2.  **Navigation**: `Navigator.push(routeName)` navigates to new StatefulView
3.  **View Creation**: New StatefulView's `createView()` is called
4.  **Dependency Injection**: StatefulView injects required Commands via Provider
5.  **Command Execution**: User input triggers `Command.execute()` method
6.  **Background Execution**: Command runs on `ExecutorService` background thread
7.  **Database Access**: Command uses DAO to perform database operations
8.  **Event Emission**: Notifier emits event via `PublishSubject`
9.  **UI Update**: RxJava subscription observes Flowable and updates UI on main thread
10. **Cleanup**: When StatefulView is disposed, `RxDisposer` clears all subscriptions

```mermaid
sequenceDiagram
    participant User as User
    participant SV as StatefulView (HomePage)
    participant Nav as Navigator
    participant Cmd as Command (NewItemCmd)
    participant ES as ExecutorService
    participant DAO as ItemDao
    participant DB as AppDatabase
    participant Notifier as ItemChangeNotifier
    participant Rx as RxDisposer
    participant SV2 as StatefulView (ItemsPage)

    User->>SV: Click "Add Item"
    SV->>Nav: push(ITEM_DETAIL_PAGE)
    Nav->>SV2: createView()
    SV2->>Cmd: Get from Provider
    User->>SV2: Enter item details and save
    SV2->>Cmd: execute(ItemState)
    Cmd->>ES: Submit task
    ES->>DAO: insertItem(ItemState)
    DAO->>DB: Perform INSERT
    DB-->>DAO: Result
    Notifier->>Notifier: itemAdded(ItemState)
    Cmd-->>SV2: Single<ItemState>
    SV2->>Rx: Add subscription
    Notifier->>SV2: Emit itemAdded event
    SV2->>Nav: pop() or navigate
    SV2->>Rx: Dispose all subscriptions
```

### Project Structure

```
a-personal-stuff/
├── app/                           # Main application module
│   ├── licenses.yml               # Manual license metadata overrides (licenses page)
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/app/
│   │   ├── MainActivity.java      # Single activity hosting all views
│   │   ├── MainApplication.java   # Application class with global provider
│   │   ├── entity/
│   │   │   └── BackupData.java    # Backup data entity
│   │   ├── receiver/
│   │   │   └── NotificationDeleteReceiver.java # Notification delete receiver
│   │   ├── provider/
│   │   │   ├── AppProviderModule.java          # Root DI module registration
│   │   │   ├── NavigatorProvider.java          # Navigation route setup
│   │   │   ├── StatefulViewProvider.java       # StatefulView-scoped provider
│   │   │   ├── StatefulViewProviderModule.java
│   │   │   ├── component/
│   │   │   │   ├── AppNotificationHandler.java   # Notification processing
│   │   │   │   ├── AutoBackupScheduler.java      # Schedules/keeps in sync the automatic backup work
│   │   │   │   ├── InventoryAlertScheduler.java  # Schedules the daily alert digest work
│   │   │   │   └── InventoryStatsCalculator.java # Shared inventory/expiry/low-stock aggregation
│   │   │   ├── command/
│   │   │   │   ├── CommandProviderModule.java
│   │   │   │   ├── NewItemCmd.java             # Create item command
│   │   │   │   ├── UpdateItemCmd.java          # Update item command
│   │   │   │   ├── DeleteItemCmd.java          # Delete item command
│   │   │   │   ├── QueryItemCmd.java           # Query item command
│   │   │   │   ├── PagedItemCmd.java           # Paged item query
│   │   │   │   ├── NewItemTagCmd.java          # Create item tag command
│   │   │   │   ├── DeleteItemTagCmd.java       # Delete item tag command
│   │   │   │   ├── NewItemImageCmd.java        # Create item image command
│   │   │   │   ├── DeleteItemImageCmd.java     # Delete item image command
│   │   │   │   ├── DuplicateItemCmd.java       # Duplicate item command
│   │   │   │   ├── DashboardCmd.java           # Dashboard overview card computation and refresh
│   │   │   │   ├── ExportCmd.java              # Export data command
│   │   │   │   ├── ExportSpreadsheetCmd.java   # XLSX export Rx adapter (engine in ExportService, Android 8.0+)
│   │   │   │   ├── ExportPdfReportCmd.java     # PDF inventory report Rx adapter (engine in ExportService)
│   │   │   │   └── ImportCmd.java              # Import data command
│   │   │   ├── service/
│   │   │   │   └── ExportService.java          # ZIP backup / PDF report / XLSX spreadsheet export builder (manual & automatic backup)
│   │   ├── workmanager/
│   │   │   ├── AutoBackupFileUtil.java        # Backup file naming and rotation (keep newest 5)
│   │   │   ├── WorkManagerConstants.java      # Unique work name constants
│   │   │   └── worker/
│   │   │       ├── AlertDigestWorker.java     # Daily inventory alert digest worker
│   │   │       └── AutoBackupWorker.java      # Automatic scheduled backup worker
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── SplashPage.java             # Splash screen
│   │       │   ├── HomePage.java               # Main dashboard
│   │       │   ├── ItemsPage.java              # Item list
│   │       │   ├── ItemDetailPage.java        # Item add/edit
│   │       │   ├── ItemSelectPage.java        # Item selection dialog
│   │       │   ├── ItemMultiSelectPage.java   # Multi-select item picker page
│   │       │   ├── ItemChecklistAddPage.java  # Add checklist page (paged, searchable item picker)
│   │       │   ├── ItemStockMovementsPage.java # Stock movements page
│   │       │   ├── AppItemChecklistDetailPage.java # Checklist detail (app wiring for item picker)
│   │       │   └── DonationsPage.java         # Donation page
│   │       ├── model/
│   │       │   ├── StockMovement.java         # Stock movement model (usage/purchase entry)
│   │       │   └── DashboardData.java         # Dashboard overview card model
│   │       └── component/
│   │           ├── StockMovementsListSV.java  # Stock movements list StatefulView
│   │           ├── StockMovementRecyclerViewAdapter.java
│   │           ├── item/
│   │           │   ├── ItemListSV.java        # Item list StatefulView
│   │           │   ├── ItemItemSV.java         # Item item StatefulView
│   │           │   ├── SelectableItemItemSV.java # Selectable item StatefulView
│   │           │   ├── CheckableItemItemSV.java  # Checkable (multi-select) item StatefulView
│   │           │   ├── ItemAdapter.java       # RecyclerView adapter
│   │           │   ├── ItemRecyclerViewAdapter.java
│   │           │   ├── SelectableItemRecyclerViewAdapter.java
│   │           │   └── CheckableItemRecyclerViewAdapter.java
│   │           └── adapter/
│   │               ├── ItemSuggestionAdapter.java
│   │               └── SuggestionAdapter.java
│
├── base/                         # Shared base module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/base/
│   │   ├── BaseApplication.java              # Base application class
│   │   ├── constants/
│   │   │   ├── Constants.java                # App constants (DB names)
│   │   │   └── Routes.java                   # Route name constants
│   │   ├── entity/
│   │   │   ├── Item.java                     # Item entity
│   │   │   ├── ItemImage.java                # Item image entity
│   │   │   ├── ItemTag.java                  # Item tag entity
│   │   │   └── AndroidNotification.java     # Notification entity
│   │   ├── model/
│   │   │   └── ItemState.java                # Item state model
│   │   ├── dao/
│   │   │   ├── ItemDao.java                  # Item data access object
│   │   │   └── AndroidNotificationDao.java  # Notification DAO
│   │   ├── room/
│   │   │   ├── AppDatabase.java              # Main Room database
│   │   │   ├── DbMigration.java              # Room migrations (MIGRATION_1_2: item.min_amount)
│   │   │   └── converter/Converter.java      # Type converters
│   │   ├── repository/
│   │   │   └── AndroidNotificationRepo.java  # Notification repository
│   │   ├── provider/
│   │   │   ├── BaseProviderModule.java       # Base DI module
│   │   │   ├── DatabaseProviderModule.java   # Database DI module
│   │   │   ├── RxProviderModule.java         # RxJava DI module
│   │   │   ├── FileHelper.java               # Base file helper
│   │   │   ├── notifier/
│   │   │   │   └── ItemChangeNotifier.java   # Item change event bus
│   │   │   ├── component/
│   │   │   │   └── ItemFileHelper.java       # File operations
│   │   │   └── IStatefulViewProvider.java    # SV provider interface
│   │   ├── rx/
│   │   │   └── RxDisposer.java               # Subscription manager
│   │   ├── ui/
│   │   │   ├── component/
│   │   │   │   ├── AppBarSV.java             # App bar StatefulView
│   │   │   │   └── adapter/
│   │   │   │       └── SuggestionAdapter.java
│   │   │   ├── page/
│   │   │   │   ├── common/
│   │   │   │   │   ├── ImageSV.java          # Image viewer SV
│   │   │   │   │   ├── ImageViewPage.java    # Image viewer page
│   │   │   │   │   ├── InputSVDialog.java    # Text input dialog SV (routed, config-change safe)
│   │   │   │   │   ├── ProgressSVDialog.java # Progress dialog SV
│   │   │   │   │   └── SelectionPage.java    # Selection dialog
│   │   │   └── recyclerview/
│   │   │       └── CustomLinearLayoutManager.java
│   │   └── util/
│   │       ├── NotificationPermissionHelper.java # Notification permission checks
│   │       └── UiUtils.java                      # UI utilities
│
├── item-maintenance/             # Item maintenance feature module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/item_maintenance/
│   │   ├── entity/
│   │   │   ├── ItemMaintenance.java          # Maintenance entity
│   │   │   └── ItemMaintenanceImage.java     # Maintenance image entity
│   │   ├── model/
│   │   │   └── ItemMaintenanceState.java     # Maintenance state model
│   │   ├── dao/
│   │   │   └── ItemMaintenanceDao.java       # Maintenance DAO
│   │   ├── room/
│   │   │   └── ItemMaintenanceDatabase.java  # Maintenance Room database
│   │   ├── provider/
│   │   │   ├── ItemMaintenanceProviderModule.java
│   │   │   ├── ItemMaintenanceDatabaseProviderModule.java
│   │   │   ├── ItemMaintenanceCmdProviderModule.java
│   │   │   ├── command/
│   │   │   │   ├── NewItemMaintenanceCmd.java
│   │   │   │   ├── UpdateItemMaintenanceCmd.java
│   │   │   │   ├── DeleteItemMaintenanceCmd.java
│   │   │   │   ├── QueryItemMaintenanceCmd.java
│   │   │   │   ├── PagedItemMaintenanceCmd.java
│   │   │   │   ├── NewItemMaintenanceImageCmd.java
│   │   │   │   └── DeleteItemMaintenanceImageCmd.java
│   │   │   ├── component/
│   │   │   │   ├── ItemMaintenanceFileHelper.java
│   │   │   │   └── ItemMaintenanceEventHandler.java
│   │   │   └── notifier/
│   │   │       └── ItemMaintenanceChangeNotifier.java
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── ItemMaintenancesPage.java
│   │       │   └── ItemMaintenanceDetailPage.java
│   │       └── component/
│   │           ├── ItemMaintenanceListSV.java
│   │           ├── ItemMaintenanceItemSV.java
│   │           └── ItemMaintenanceRecyclerViewAdapter.java # Maintenance list adapter
│
├── item-usage/                  # Item usage tracking module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/item_usage/
│   │   ├── entity/
│   │   │   ├── ItemUsage.java                    # Usage entity
│   │   │   └── ItemUsageImage.java               # Usage image entity
│   │   ├── model/
│   │   │   ├── ItemUsageState.java                # Usage state model
│   │   │   └── ItemUsageTotal.java                # Usage total per item (aggregate POJO)
│   │   ├── dao/
│   │   │   └── ItemUsageDao.java                 # Usage DAO
│   │   ├── room/
│   │   │   ├── ItemUsageDatabase.java            # Usage Room database
│   │   │   └── DbMigration.java                  # v1→v2: add usageDateTime column
│   │   ├── provider/
│   │   │   ├── ItemUsageProviderModule.java
│   │   │   ├── ItemUsageDatabaseProviderModule.java
│   │   │   ├── ItemUsageCmdProviderModule.java
│   │   │   ├── command/
│   │   │   │   ├── NewItemUsageCmd.java
│   │   │   │   ├── UpdateItemUsageCmd.java
│   │   │   │   ├── DeleteItemUsageCmd.java
│   │   │   │   ├── QueryItemUsageCmd.java
│   │   │   │   ├── PagedItemUsageCmd.java
│   │   │   │   ├── NewItemUsageImageCmd.java
│   │   │   │   └── DeleteItemUsageImageCmd.java
│   │   │   ├── component/
│   │   │   │   ├── ItemUsageFileHelper.java
│   │   │   │   └── ItemUsageEventHandler.java
│   │   │   └── notifier/
│   │   │       └── ItemUsageChangeNotifier.java
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── ItemUsagesPage.java
│   │       │   └── ItemUsageDetailPage.java
│   │       └── component/
│   │           ├── ItemUsageListSV.java
│   │           ├── ItemUsageItemSV.java
│   │           └── ItemUsageRecyclerViewAdapter.java
│
├── item-purchase/               # Item purchase tracking module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/item_purchase/
│   │   ├── entity/
│   │   │   ├── ItemPurchase.java                   # Purchase entity
│   │   │   └── ItemPurchaseImage.java              # Purchase image entity
│   │   ├── model/
│   │   │   ├── ItemPurchaseState.java              # Purchase state model
│   │   │   └── ItemPurchaseTotal.java              # Purchase total per item (aggregate POJO)
│   │   ├── dao/
│   │   │   └── ItemPurchaseDao.java                # Purchase DAO
│   │   ├── room/
│   │   │   └── ItemPurchaseDatabase.java           # Purchase Room database
│   │   ├── provider/
│   │   │   ├── ItemPurchaseProviderModule.java
│   │   │   ├── ItemPurchaseDatabaseProviderModule.java
│   │   │   ├── ItemPurchaseCmdProviderModule.java
│   │   │   ├── command/
│   │   │   │   ├── NewItemPurchaseCmd.java
│   │   │   │   ├── UpdateItemPurchaseCmd.java
│   │   │   │   ├── DeleteItemPurchaseCmd.java
│   │   │   │   ├── QueryItemPurchaseCmd.java
│   │   │   │   ├── PagedItemPurchaseCmd.java
│   │   │   │   ├── NewItemPurchaseImageCmd.java
│   │   │   │   └── DeleteItemPurchaseImageCmd.java
│   │   │   ├── component/
│   │   │   │   ├── ItemPurchaseFileHelper.java
│   │   │   │   └── ItemPurchaseEventHandler.java
│   │   │   └── notifier/
│   │   │       └── ItemPurchaseChangeNotifier.java
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── ItemPurchasesPage.java
│   │       │   └── ItemPurchaseDetailPage.java
│   │       └── component/
│   │           ├── ItemPurchaseListSV.java
│   │           ├── ItemPurchaseItemSV.java
│   │           └── ItemPurchaseRecyclerViewAdapter.java
│
├── item-reminder/               # Item reminder/notification module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/item_reminder/
│   │   ├── entity/
│   │   │   └── ItemReminder.java
│   │   ├── dao/
│   │   │   └── ItemReminderDao.java
│   │   ├── room/
│   │   │   └── ItemReminderDatabase.java
│   │   ├── provider/
│   │   │   ├── ItemReminderProviderModule.java
│   │   │   ├── ItemReminderDatabaseProviderModule.java
│   │   │   ├── ItemReminderCmdProviderModule.java
│   │   │   ├── command/
│   │   │   │   ├── NewItemReminderCmd.java
│   │   │   │   ├── UpdateItemReminderCmd.java
│   │   │   │   ├── DeleteItemReminderCmd.java
│   │   │   │   ├── QueryItemReminderCmd.java
│   │   │   │   └── PagedItemReminderCmd.java
│   │   │   ├── component/
│   │   │   │   ├── ItemReminderEventHandler.java
│   │   │   │   └── IItemReminderNotificationHandler.java
│   │   │   └── notifier/
│   │   │       └── ItemReminderChangeNotifier.java
│   │   ├── ui/
│   │   │   ├── page/
│   │   │   │   ├── ItemRemindersPage.java
│   │   │   │   └── ItemReminderDetailPage.java
│   │   │   └── component/
│   │   │       ├── ItemReminderListSV.java
│   │   │       ├── ItemReminderItemSV.java
│   │   │       └── ItemReminderRecyclerViewAdapter.java # Reminders list adapter
│   │   └── workmanager/
│   │       ├── WorkManagerConstants.java
│   │       └── worker/
│   │           └── ItemReminderNotificationWorker.java
│
├── item-checklist/              # Item checklist feature module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/item_checklist/
│   │   ├── entity/
│   │   │   ├── ItemChecklist.java
│   │   │   └── ItemChecklistItem.java
│   │   ├── model/
│   │   │   ├── ItemChecklistState.java
│   │   │   └── ItemChecklistProgress.java
│   │   ├── dao/
│   │   │   └── ItemChecklistDao.java
│   │   ├── room/
│   │   │   └── ItemChecklistDatabase.java
│   │   ├── provider/
│   │   │   ├── ItemChecklistProviderModule.java
│   │   │   ├── ItemChecklistDatabaseProviderModule.java
│   │   │   ├── ItemChecklistCmdProviderModule.java
│   │   │   ├── command/
│   │   │   │   ├── NewItemChecklistCmd.java
│   │   │   │   ├── UpdateItemChecklistCmd.java
│   │   │   │   ├── DeleteItemChecklistCmd.java
│   │   │   │   ├── QueryItemChecklistCmd.java
│   │   │   │   ├── PagedItemChecklistCmd.java
│   │   │   │   ├── AddItemChecklistItemCmd.java
│   │   │   │   ├── UpdateItemChecklistItemCmd.java
│   │   │   │   └── DeleteItemChecklistItemCmd.java
│   │   │   ├── component/
│   │   │   │   └── ItemChecklistEventHandler.java
│   │   │   └── notifier/
│   │   │       └── ItemChecklistChangeNotifier.java
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── ItemChecklistsPage.java
│   │       │   ├── ItemChecklistDetailPage.java
│   │       │   └── ItemChecklistSelectPage.java
│   │       └── component/
│   │           ├── ItemChecklistListSV.java
│   │           ├── ItemChecklistItemSV.java
│   │           ├── ItemChecklistEntrySV.java
│   │           ├── ItemChecklistRecyclerViewAdapter.java
│   │           └── ItemChecklistEntryRecyclerViewAdapter.java
│
├── barcode/                      # Barcode scanning module
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/barcode/
│   │   ├── provider/
│   │   │   └── BarcodeProviderModule.java
│   │   ├── ui/
│   │   │   ├── NavBarcodeConfig.java        # Navigation configuration
│   │   │   ├── ScanBarcodePage.java         # Barcode scanner page
│   │   │   └── component/
│   │   │       └── ScanBarcodePreview.java  # Camera preview
│
├── settings/                     # Settings module
│   ├── src/main/assets/
│   │   └── licenses.html        # Licenses page content (generated at build time)
│   ├── src/main/java/m/co/rh/id/a_personal_stuff/settings/
│   │   ├── provider/
│   │   │   ├── SettingsProviderModule.java
│   │   │   └── component/
│   │   │       └── SettingsSharedPreferences.java
│   │   └── ui/
│   │       ├── page/
│   │       │   ├── SettingsPage.java        # Main settings page
│   │       │   ├── LogPage.java             # Log viewer
│   │       │   └── LicensesPage.java        # Renders build-time generated licenses.html in a WebView
│   │       └── component/
│   │           ├── AutoBackupMenuSV.java    # Automatic backup settings (interval, folder picker)
│   │           ├── ThemeMenuSV.java         # Theme selector
│   │           ├── VersionMenuSV.java       # Version display
│   │           ├── LogMenuSV.java           # Log menu
│   │           ├── LicensesMenuSV.java      # Licenses menu
│   │           ├── AlertSettingsMenuSV.java # Alert settings (expiry/low-stock toggles)
│   │           └── LogLineAdapter.java      # Log line adapter
│
├── graphics/                     # App graphics (launcher icon, etc.)
├── fastlane/                     # App store metadata (descriptions, screenshots)
│   ├── metadata/android/en-US/
│   │   ├── images/               # Screenshots and feature graphic
│   │   ├── full_description.txt
│   │   ├── short_description.txt
│   │   └── title.txt
│   └── README.md
│
├── .github/workflows/            # CI/CD pipelines
│   ├── gradlew-build.yml         # Build verification
│   ├── android-release.yml      # Release build automation
│   └── android-emulator-test.yml # Emulator testing
│
├── gradle/                       # Gradle build configuration
│   ├── libs.versions.toml        # Version catalog (all dependency/plugin versions)
│   ├── license-html-generator.gradle # Generates licenses.html from app dependencies at build time
│   └── wrapper/                  # Gradle wrapper (pinned distribution + checksum)
├── build.gradle                  # Root build configuration (plugins applied via version catalog)
├── settings.gradle               # Project module configuration
├── gradle.properties            # Gradle build flags (JVM args, AndroidX settings)
└── README.md                     # This file
```

### Key Architectural Details

#### Dependency Injection Scopes
```
Application Scope (MainApplication)
  └── Global Provider
      ├── BaseProviderModule (executors, logger, WorkManager, base DB)
      ├── RxProviderModule (Rx utilities)
      ├── FeatureProviderModules (each feature's DI setup)
      ├── NavigatorProvider (navigation configuration)
      └── Notifiers (event publishers)

Activity Scope (MainActivity)
  └── Activity Provider
      ├── RxDisposer (subscription lifecycle)
      └── Navigator (navigation instance)

StatefulView Scope (each page)
  └── StatefulView Provider (nested)
      ├── Commands (business logic)
      ├── Component handlers
      └── View-specific dependencies
```

#### Threading Model
- **ExecutorService**: Weighted thread pool with max weight 5 for general async operations
- **ScheduledExecutorService**: Single-threaded for scheduled tasks
- **WorkManager**: For background notifications and reminders
- **RxJava Schedulers**:
  - `Schedulers.from(executorService)`: Background execution for commands
  - `AndroidSchedulers.mainThread()`: UI updates
  - `observeOn()` and `subscribeOn()` for thread switching

#### Event Flow Example
When an item is deleted:
1. `DeleteItemCmd.execute()` called with `ItemState`
2. Command deletes item from `AppDatabase` via `ItemDao`
3. `ItemChangeNotifier.itemDeleted(itemState)` emits event
4. `ItemUsageEventHandler`, `ItemPurchaseEventHandler`, `ItemMaintenanceEventHandler`, `ItemChecklistEventHandler`, and `ItemReminderEventHandler` subscribe to `ItemChangeNotifier`
5. On `itemDeleted` event, each handler deletes related records (usage, purchase, maintenance, the item's checklist entries, and reminders — cancelling their WorkManager unique work)
6. This cascade delete ensures data consistency across modules

#### State Management
- **ItemState**: Aggregate of Item, ItemImages, and ItemTags
- **Feature-specific states**: `ItemMaintenanceState`, `ItemUsageState`, `ItemPurchaseState`
- States are passed between views via navigation arguments
- States are cloned before modification to avoid reference issues

#### File Management
- `FileHelper`: Base class for file operations (app directory management)
- `ItemFileHelper`: Manages item-related files (images, etc.)
- `ItemUsageFileHelper`: Manages usage-related files
- `ItemPurchaseFileHelper`: Manages purchase-related files
- `ItemMaintenanceFileHelper`: Manages maintenance-related files
- File deletion cascades through event handlers

#### Android Manifest Highlights
The merged manifest is kept minimal; notable declarations:
- The app manifest itself declares no permissions: `CAMERA`/`FLASHLIGHT` are declared by the `:barcode` module manifest and `POST_NOTIFICATIONS` by `:item-reminder` (WorkManager contributes `WAKE_LOCK` etc.); all sensitive permissions are requested at runtime.
- `ACCESS_NETWORK_STATE` is explicitly removed from the manifest merge (`tools:node="remove"`) — the app is fully offline and holds no internet permission.
- Single `MainActivity`: `launchMode="singleTop"` with a broad `android:configChanges` list, so rotation/locale/theme changes are handled by the Navigator (views rebuilt) instead of Activity recreation.
- A `FileProvider` (authority `m.co.rh.id.a_personal_stuff.fileprovider`, paths in `@xml/filepaths`) backs sharing of exported backups and spreadsheets.
- `NotificationDeleteReceiver` is registered (not exported) to clean up notification records when the user dismisses a notification.
- WorkManager's default initializer is removed from `androidx.startup`; `BaseApplication` implements `Configuration.Provider` so WorkManager is created on demand through the app's configuration.
- `tools:overrideLibrary` allows the a-poi-spreadsheet libraries (which declare a higher minSdk) to merge into the app while minSdk stays 21; the XLSX feature is additionally gated at runtime to Android 8.0+.

## Automation & CI/CD

The project leverages automation to ensure quality and streamline releases.

### GitHub Actions
Located in `.github/workflows/`, the project has three main pipelines:

1.  **Android CI (`gradlew-build.yml`)**:
    *   Triggers on push/PR to `master`
    *   JDK 17 (Temurin)
    *   Runs `./gradlew build` to ensure project builds successfully
    *   All actions are pinned to commit SHAs

2.  **Android Release (`android-release.yml`)**:
    *   Triggers when a tag starting with `v*` is pushed (e.g., `v1.3.0`)
    *   JDK 17 (Temurin)
    *   Builds debug and release APKs with signing
    *   Uses repository secrets for signing configuration:
        *   `SIGNING_KEY`: Base64-encoded keystore
        *   `KEY_STORE_PASSWORD`: Keystore password
        *   `ALIAS`: Key alias
        *   `KEY_PASSWORD`: Key password
    *   Creates GitHub Release with:
        *   Both `app-debug.apk` and `app-release.apk` uploaded as release assets, plus the changelog copy `changelog.txt` as a third asset
        *   Release body taken from `fastlane/metadata/android/en-US/changelogs/{versionCode}.txt` (the build copies it to `changelog.txt`)

3.  **Emulator Test (`android-emulator-test.yml`)**:
    *   Triggers on push/PR to `master`
    *   Runs `./gradlew connectedCheck` on an Android emulator matrix — API levels 23, 26, 31 and 36 on the `default` target (x86_64) — with KVM, a run-time dalvik-heap re-raise fallback (when pre-warmed snapshot heap props are missing), hard-gated emulator readiness checks, and emulator/`crashpad_handler` processes killed after runs to prevent runner pipe hangs

### Fastlane
The `fastlane/` directory contains metadata for store listings:
- `metadata/android/en-US/`: Store metadata for English (US)
  - `images/featureGraphic.png`: Feature graphic (1024x500)
  - `images/icon.png`: App icon (512x512)
  - `images/phoneScreenshots/`: Phone screenshots (1.png to 8.png)
  - `full_description.txt`: Full app description
  - `short_description.txt`: Short app description (80 characters max)
  - `title.txt`: App title
  - `changelogs/{versionCode}.txt`: Per-version changelog

This structure allows for version-controlled store presence management. There are 11 locale directories (de-DE, en-US, et, fr-FR, id, is-IS, it-IT, nb-NO, nn-NO, rm, zh-CN), each containing title/short description/full description/changelogs/images.

### Licenses page (build-time generation)
- `gradle/license-html-generator.gradle` defines the `generateLicenseHtml` task, wired to run before every build and before asset merging for all modules.
- It resolves `:app` dependencies' POMs, applies manual overrides from `app/licenses.yml`, and writes `settings/src/main/assets/licenses.html`, which the in-app LicensesPage renders in a WebView.
- The build fails if a dependency lacks license metadata.

## Testing

All tests are instrumented component tests (JUnit 4 — zero Mockito anywhere) that run on the emulator / CI matrix: every suite builds a real `Provider` from an inline test `ProviderModule` and wires real in-memory Room databases, so assertions run against actual SQL and committed components rather than mocks.

### Instrumented Tests
Suites, run on the emulator matrix in CI (see Automation & CI/CD above):

- **`:app/src/androidTest/` — BackupIntegrationTest.java**: ZIP backup/restore round-trip against in-memory Room databases.
- **`:app/src/androidTest/` — ExportSpreadsheetCmdTest.java**: verifies XLSX export output; API-gated via `assumeTrue` (skipped below API 26).
- **`:app/src/androidTest/` — ExportPdfReportCmdTest.java**: verifies the PDF report export (page counts via PdfRenderer, an empirical chromatic-color guard that photos actually rendered, image-budget placeholder behavior, progress messages, and a second-contributor regression test proving merged contributor data renders).
- **`:app/src/androidTest/` — PagedItemCmdTest.java, InventoryStatsCalculatorTest.java, GenerateShoppingListCmdTest.java, AutoBackupFileUtilTest.java** (former JVM unit tests under `:app/src/test/`, relocated as component tests): paged item search against a real DAO (state emission, empty-list fallback when the database is closed, dedup/membership of merged search ids, page-size doubling on `loadNextPage`, empty-filter short-circuit, multi-id filter); inventory statistics over real usage/purchase databases (zeroed summary for empty data, inventory value aggregation, expiry boundary splitting, low-stock detection from derived remaining stock); designated shopping-list generation through the real `ItemChecklistService` and `SettingsSharedPreferences` (find-or-create, id persistence, title adoption, regeneration, and a two-thread overlap test); and 7 auto-backup rotation tests (file name format, keep-newest-5 rotation, order independence, non-matching names, null/empty input).
- **`:item-checklist/src/androidTest/` — ItemChecklistServiceTest.java, QueryItemChecklistCmdTest.java** (former JVM unit tests, relocated as component tests): every mutation of the shared `ItemChecklistService` (persistence, timestamp bumps, notifier flow emissions, missing-parent guards) and `QueryItemChecklistCmd` existence checks (`existsById`, plus the stale-id case where the state query's `Maybe` completes empty).
- **`:base/src/androidTest/` — ItemDaoTest.java**: pins the exact ordering of every `ItemDao` sort-matrix entry across all query families, and unit tests for `ItemDao`'s static helpers — `assembleItemStates` grouping of images/tags onto their items (order-preserving, with empty-list edge cases) and `chunkIds` ID chunking boundaries.
- **`:item-checklist/src/androidTest/` — ItemChecklistDaoTest.java**: pins the exact ordering of `findItemChecklistWithLimit` for every order key plus the composite default.

Shared test fixtures live in `:base`'s testFixtures source set (`m.co.rh.id.a_personal_stuff.base.test`): `NoOpLogger` (silent `ILogger` for test provider modules), `AndroidTestUtils.await` (polling helper with a custom `Condition` SAM, minSdk-safe), and `DirectExecutorService` (same-thread executor for deterministic Rx assertions). `:app`'s androidTest additionally shares `app/src/androidTest/java/m/co/rh/id/a_personal_stuff/app/testutil/TestSeeds.java` — static entity factories with sensible defaults plus `insertItemWithRelations` — used by the backup/spreadsheet/PDF export tests.

Available tooling:
- JUnit 4.13.2
- AndroidX Test / Espresso
- AndroidX Test JUnit
- Room Testing 2.7.2 (uses exported schemas in `schemas/` directories)
- Test Runner: AndroidJUnitRunner

To run tests:
```bash
# Run all component tests (requires connected device/emulator)
./gradlew connectedAndroidTest
```

## Building the Project

### Prerequisites
- JDK 17
- Android SDK with compileSdk 37
- Minimum supported Android version: 5.0 Lollipop (API 21)
- Gradle wrapper 9.8.0 / Android Gradle Plugin 9.4.1 (via Gradle Wrapper included)
- Java 17 source/target with core library desugaring enabled

> **Note**: XLSX export requires a device running Android 8.0 (API 26) or newer; the app itself runs on Android 5.0+.

### Build Commands
```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK (requires signing)
./gradlew assembleRelease

# Clean build
./gradlew clean
```

### Build Artifacts
- **Debug APK**: `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK**: `app/build/outputs/apk/release/app-release.apk`

## Screenshots
<img src="fastlane/metadata/android/en-US/images/featureGraphic.png" width="1024"/>

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" height="512"/>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" height="512"/>

## Support this project
Consider donation to support this project
<table>
  <tr>
    <td><a href="https://teer.id/rh-id">https://teer.id/rh-id</a></td>
  </tr>
</table>

## License

This project is licensed under the [GPL-3.0 License](LICENSE).
