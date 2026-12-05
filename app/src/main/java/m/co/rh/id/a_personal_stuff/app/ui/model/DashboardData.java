package m.co.rh.id.a_personal_stuff.app.ui.model;

import java.util.ArrayList;
import java.util.List;

import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;

public class DashboardData {
    public int totalItems;
    /** Nullable — null when the inventory has no valued items. */
    public Double inventoryValue;
    public int expiredCount;
    public int expiringCount;
    public List<Item> expiredSamples = new ArrayList<>();
    public List<Item> expiringSamples = new ArrayList<>();
    public int lowStockCount;
    public List<Item> lowStockSamples = new ArrayList<>();
    public List<ItemReminder> upcomingReminders = new ArrayList<>();
    public int upcomingReminderCount;
    /**
     * Distinct locations holding at least one ACTIVE item (the count query
     * is active-only, consistent with {@code totalItems} — archived items
     * must not surface in the dashboard totals). Zero when nothing is
     * located (the hosting row hides itself).
     */
    public int locationCount;
    /**
     * The busiest locations' breadcrumb paths ("Kitchen > Fridge"), at most
     * the sample limit, as the row's sample lines (render-ready — the
     * expiring/low-stock samples stay raw entities because they format
     * per-item suffixes; a location's display value IS its path).
     */
    public List<String> locationSamples = new ArrayList<>();
    /**
     * Every located ACTIVE item's id (all counted locations expanded to
     * their descendants; active-only to match {@link #locationCount} and
     * the counts it derives from, so the deep-link can never pin archived
     * rows into the active items list), precomputed at refresh time so the
     * row's click handler can deep-link into the filtered items list
     * without touching a DAO on the main thread.
     */
    public List<Long> locationItemIds = new ArrayList<>();
}
