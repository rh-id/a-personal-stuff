package m.co.rh.id.a_personal_stuff.base.model;

import java.io.Serializable;

/**
 * Room query POJO for {@code ItemDao#countItemsByLocationIds}: the
 * per-location ACTIVE item count (archived items are excluded, matching
 * the dashboard's active-only totals). Field names must match the query
 * aliases (locationId / itemCount) for Room's mapping.
 */
public class ItemLocationItemCount implements Serializable {
    public long locationId;
    public int itemCount;
}
