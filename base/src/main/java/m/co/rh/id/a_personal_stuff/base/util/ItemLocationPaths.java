package m.co.rh.id.a_personal_stuff.base.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;

/**
 * Shared breadcrumb-path builder for the location tree: one in-memory pass
 * over a full location listing that produces the id → "Kitchen > Fridge"
 * map (names joined root → leaf) used by both the item queries
 * ({@code QueryItemCmd#findLocationPaths}) and the spreadsheet export's
 * Location column (ExportService). Extracted so the two renderers cannot
 * drift apart in format or edge-case behavior. Pure static function over
 * the caller-supplied rows — it performs no I/O, so the caller owns the
 * DAO query and the threading.
 * <p>
 * Also hosts the shared descendant EXPANSION over the same tree shape
 * ({@link #expandWithDescendants(List, Collection)}) used by the item
 * filter ({@code PagedItemCmd}) and the dashboard's locations row
 * ({@code DashboardCmd}) — one walk implementation so both callers agree
 * on which subtrees a parent selection covers.
 */
public final class ItemLocationPaths {

    /** Separator between the root → leaf names of one breadcrumb path. */
    public static final String SEPARATOR = " > ";

    private ItemLocationPaths() {
    }

    /**
     * Builds id → breadcrumb path for every given location. Names are
     * joined root → leaf, and a location's parent chain is resolved via the
     * by-id lookup so the output is independent of the caller's row
     * ordering; a visited-set breaks a (data-corrupting) cyclic chain
     * instead of looping forever, and a dangling parent id (row already
     * gone - tolerated like elsewhere in the locations feature) stops the
     * walk with whatever was collected so far.
     */
    public static Map<Long, String> buildPaths(List<ItemLocation> locations) {
        Map<Long, ItemLocation> locationsById = new HashMap<>();
        for (ItemLocation itemLocation : locations) {
            locationsById.put(itemLocation.id, itemLocation);
        }
        Map<Long, String> paths = new HashMap<>();
        for (ItemLocation itemLocation : locations) {
            Deque<String> chain = new ArrayDeque<>();
            Set<Long> visited = new LinkedHashSet<>();
            Long cursor = itemLocation.id;
            while (cursor != null) {
                ItemLocation current = locationsById.get(cursor);
                if (current == null || !visited.add(cursor)) {
                    // dangling parent id or a corrupt cycle: stop the walk
                    // with whatever was collected so far
                    break;
                }
                // StringJoiner rejects null elements; a null name (the
                // entity allows it, see compareTo) renders as empty
                chain.push(current.name == null ? "" : current.name);
                cursor = current.parentLocationId;
            }
            paths.put(itemLocation.id, String.join(SEPARATOR, chain));
        }
        return paths;
    }

    /**
     * Expands the selected location ids to include every DESCENDANT in the
     * given full location listing (filtering by "Kitchen" must also match
     * items in "Kitchen > Fridge"). One in-memory tree walk over
     * {@code locations} — location counts are small (user-created rows, no
     * bulk import path), so this is cheaper than a recursive SQL CTE and
     * needs no new DAO query. Shared by {@code PagedItemCmd} (the location
     * filter and the location-name search union) and {@code DashboardCmd}
     * (the locations row's deep-link id set) so neither can drift from the
     * other's notion of a subtree. A selected id that has no row in
     * {@code locations} (deleted mid-flight) still survives into the output
     * so the caller's IN(...) can bind it (it will simply match nothing).
     */
    public static List<Long> expandWithDescendants(List<ItemLocation> locations,
                                                   Collection<Long> selectedLocationIds) {
        Map<Long, List<Long>> childrenByParent = new HashMap<>();
        for (ItemLocation itemLocation : locations) {
            List<Long> children =
                    childrenByParent.get(itemLocation.parentLocationId);
            if (children == null) {
                children = new ArrayList<>();
                childrenByParent.put(itemLocation.parentLocationId, children);
            }
            children.add(itemLocation.id);
        }
        LinkedHashSet<Long> expanded = new LinkedHashSet<>();
        Deque<Long> pending = new ArrayDeque<>(selectedLocationIds);
        while (!pending.isEmpty()) {
            Long locationId = pending.pop();
            // a selected id can be reached twice through overlapping
            // subtrees; the set keeps the expansion a union
            if (!expanded.add(locationId)) {
                continue;
            }
            List<Long> children = childrenByParent.get(locationId);
            if (children != null) {
                pending.addAll(children);
            }
        }
        return new ArrayList<>(expanded);
    }
}
