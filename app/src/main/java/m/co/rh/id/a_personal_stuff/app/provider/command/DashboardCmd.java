package m.co.rh.id.a_personal_stuff.app.provider.command;

import android.content.Context;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import io.reactivex.rxjava3.subjects.Subject;
import m.co.rh.id.a_personal_stuff.app.provider.component.InventoryStatsCalculator;
import m.co.rh.id.a_personal_stuff.app.ui.model.DashboardData;
import m.co.rh.id.a_personal_stuff.base.contributor.ModuleContributorRegistry;
import m.co.rh.id.a_personal_stuff.base.contributor.ModuleDashboardContributor;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.model.ItemLocationItemCount;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.util.ItemLocationPaths;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderDisposable;

public class DashboardCmd implements ProviderDisposable {

    private static final String TAG = DashboardCmd.class.getName();

    /**
     * Delays the refresh triggered by bursts of change events (e.g. an import
     * emits one event per item) so the dashboard recomputes only once.
     */
    private static final long REFRESH_DEBOUNCE_MILLIS = 700;
    private static final int SAMPLE_LIMIT = 3;

    private ExecutorService mExecutorService;
    private InventoryStatsCalculator mInventoryStatsCalculator;
    private ItemDao mItemDao;
    private ItemLocationDao mItemLocationDao;
    private ItemReminderDao mItemReminderDao;
    private SettingsSharedPreferences mSettingsSharedPreferences;
    private ItemChangeNotifier mItemChangeNotifier;
    private ModuleContributorRegistry mContributorRegistry;
    private ILogger mLogger;
    private CompositeDisposable mCompositeDisposable;
    private final BehaviorSubject<DashboardData> mDashboardSubject;
    private final Subject<DashboardData> mDashboardEmitter;

    public DashboardCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mInventoryStatsCalculator = provider.get(InventoryStatsCalculator.class);
        mItemDao = provider.get(ItemDao.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
        mItemReminderDao = provider.get(ItemReminderDao.class);
        mSettingsSharedPreferences = provider.get(SettingsSharedPreferences.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
        mContributorRegistry = provider.get(ModuleContributorRegistry.class);
        mLogger = provider.get(ILogger.class);
        mDashboardSubject = BehaviorSubject.createDefault(new DashboardData());
        mDashboardEmitter = mDashboardSubject.toSerialized();
        mCompositeDisposable = new CompositeDisposable();
        init();
        refresh();
    }

    private void init() {
        mCompositeDisposable.add(refreshTrigger()
                .debounce(REFRESH_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS)
                .subscribe(ignored -> refresh(),
                        throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
    }

    private Flowable<Object> refreshTrigger() {
        // base-DB item changes plus the per-module refresh flows contributed
        // through the ModuleContributorRegistry (usage/purchase any-change,
        // reminder add/update/delete)
        List<Flowable<Object>> triggers = new ArrayList<>();
        triggers.add(mItemChangeNotifier.getAnyItemChangeFlow().map(itemState -> (Object) itemState));
        // location edits (add/rename/re-parent/delete) emit no ITEM events,
        // so without their own triggers the locations row would keep its
        // stale counts until the next unrelated item change
        triggers.add(mItemChangeNotifier.getAddedItemLocationFlow()
                .map(itemLocation -> (Object) itemLocation));
        triggers.add(mItemChangeNotifier.getUpdatedItemLocationFlow()
                .map(itemLocation -> (Object) itemLocation));
        triggers.add(mItemChangeNotifier.getDeletedItemLocationFlow()
                .map(itemLocation -> (Object) itemLocation));
        for (ModuleDashboardContributor contributor : mContributorRegistry.getDashboardContributors()) {
            triggers.addAll(contributor.getRefreshTriggers());
        }
        triggers.add(mSettingsSharedPreferences.getExpiryAlertLeadDaysFlow()
                .map(leadDays -> (Object) leadDays));
        return Flowable.merge(triggers);
    }

    public synchronized void refresh() {
        mExecutorService.execute(() -> {
            try {
                DashboardData dashboardData = new DashboardData();
                Date now = new Date();
                int leadDays = mSettingsSharedPreferences.getExpiryAlertLeadDays();
                InventoryStatsCalculator.AlertSummary alertSummary =
                        mInventoryStatsCalculator.compute(now, leadDays);
                dashboardData.totalItems = alertSummary.totalItems;
                dashboardData.inventoryValue = alertSummary.inventoryValue;
                dashboardData.expiredCount = alertSummary.expiredCount;
                dashboardData.expiringCount = alertSummary.expiringCount;
                // expiringItems has an open lower bound (includes expired);
                // partition it so each count's samples show only that
                // count's own items
                List<Item> expiredItems = new ArrayList<>();
                List<Item> futureExpiringItems = new ArrayList<>();
                for (Item item : alertSummary.expiringItems) {
                    if (item.expiredDateTime.after(now)) {
                        futureExpiringItems.add(item);
                    } else {
                        expiredItems.add(item);
                    }
                }
                dashboardData.expiredSamples = expiredItems.subList(0,
                        Math.min(SAMPLE_LIMIT, expiredItems.size()));
                dashboardData.expiringSamples = futureExpiringItems.subList(0,
                        Math.min(SAMPLE_LIMIT, futureExpiringItems.size()));
                dashboardData.lowStockCount = alertSummary.lowStockItems.size();
                dashboardData.lowStockSamples = alertSummary.lowStockItems.subList(0,
                        Math.min(SAMPLE_LIMIT, alertSummary.lowStockItems.size()));
                // Upcoming-reminder CONTENT stays :app-owned (not via the
                // contributor registry): it is the alert-digest payload shape
                // the :app notification renderer consumes, and the reminder
                // DAO queries are already module-agnostic SELECTs.
                dashboardData.upcomingReminders = mItemReminderDao.findNextReminders(now, SAMPLE_LIMIT);
                dashboardData.upcomingReminderCount = mItemReminderDao.countUpcomingReminders(now);
                computeLocationRow(dashboardData);
                mDashboardEmitter.onNext(dashboardData);
            } catch (Throwable throwable) {
                mLogger.e(TAG, throwable.getMessage(), throwable);
            }
        });
    }

    public Flowable<DashboardData> getDashboardFlow() {
        return Flowable.fromObservable(mDashboardEmitter, BackpressureStrategy.BUFFER);
    }

    /**
     * Computes the locations row: {@link DashboardData#locationCount} is the
     * number of distinct locations holding at least one ACTIVE item
     * ({@code countItemsByLocationIds} is active-only and simply omits
     * empty locations - the active-only convention keeps it consistent with
     * {@code totalItems}), the samples are the top-3 busiest locations'
     * breadcrumb paths (count DESC, ties case-insensitively by name - the
     * same NOCASE convention as the location listings), and
     * {@link DashboardData#locationItemIds} is the deep-link set: every
     * counted location expanded to its descendants (shared
     * {@link ItemLocationPaths#expandWithDescendants}) resolved to ACTIVE
     * item ids (findActiveItemIdsByLocationIds - active-only like the
     * counts, so the deep-link can never pin archived rows into the
     * active items list) NOW, while refresh is already on the executor
     * thread, so the row's click handler never touches a DAO on the main
     * thread. No-op (row stays empty/hidden) when there are no locations
     * or no located items.
     */
    private void computeLocationRow(DashboardData dashboardData) {
        List<ItemLocation> allLocations = mItemLocationDao.findAll();
        if (allLocations.isEmpty()) {
            return;
        }
        List<Long> allLocationIds = new ArrayList<>(allLocations.size());
        Map<Long, ItemLocation> locationsById = new HashMap<>();
        for (ItemLocation itemLocation : allLocations) {
            allLocationIds.add(itemLocation.id);
            locationsById.put(itemLocation.id, itemLocation);
        }
        // locations with no active items are absent from the result
        List<ItemLocationItemCount> counts = mItemDao.countItemsByLocationIds(allLocationIds);
        if (counts.isEmpty()) {
            return;
        }
        counts.sort((a, b) -> {
            if (a.itemCount != b.itemCount) {
                // busiest first
                return Integer.compare(b.itemCount, a.itemCount);
            }
            // tie: case-insensitive by name, nulls first (mirrors
            // ItemLocation#compareTo's NOCASE listing convention)
            ItemLocation locationA = locationsById.get(a.locationId);
            ItemLocation locationB = locationsById.get(b.locationId);
            String nameA = locationA == null ? null : locationA.name;
            String nameB = locationB == null ? null : locationB.name;
            if (nameA == null || nameB == null) {
                return nameA == null && nameB == null ? 0
                        : (nameA == null ? -1 : 1);
            }
            return String.CASE_INSENSITIVE_ORDER.compare(nameA, nameB);
        });
        dashboardData.locationCount = counts.size();
        Map<Long, String> pathsById = ItemLocationPaths.buildPaths(allLocations);
        List<Long> countedLocationIds = new ArrayList<>(counts.size());
        int sampleLimit = Math.min(SAMPLE_LIMIT, counts.size());
        for (int i = 0; i < counts.size(); i++) {
            ItemLocationItemCount count = counts.get(i);
            countedLocationIds.add(count.locationId);
            if (i < sampleLimit) {
                dashboardData.locationSamples.add(pathsById.get(count.locationId));
            }
        }
        dashboardData.locationItemIds = mItemDao.findActiveItemIdsByLocationIds(
                ItemLocationPaths.expandWithDescendants(allLocations, countedLocationIds));
    }

    @Override
    public void dispose(Context context) {
        mCompositeDisposable.dispose();
    }
}
