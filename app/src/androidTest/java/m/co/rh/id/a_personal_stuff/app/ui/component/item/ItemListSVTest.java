package m.co.rh.id.a_personal_stuff.app.ui.component.item;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Decision-matrix tests for {@link ItemListSV#shouldLiveAppend} — the guard
 * behind the {@code createView_onItemAdded} live-append (issue #27
 * tap-through repro): the adapter append bypasses PagedItemCmd's query, so it
 * must happen ONLY when nothing narrows the list (item-id-set / tag /
 * location filter, live search text) and the row sits on this list's archive
 * side.
 * <p>
 * A full ItemListSV component run is deliberately NOT used here: building
 * the SV needs a live Activity + navigator + RecyclerView adapter tree,
 * while the guard itself is a pure function of the filter state — extracted
 * package-private for exactly this purpose (the OrphanSweepTest-side
 * component coverage still exercises the surrounding handler through the
 * real flows at runtime).
 */
@RunWith(AndroidJUnit4.class)
public class ItemListSVTest {

    @Test
    public void noFilterMatchingArchiveSideAppends() {
        // the unfiltered main list: live-append stays (existing behavior)
        assertTrue(ItemListSV.shouldLiveAppend(null, null, null, "", true));
    }

    @Test
    public void itemIdSetFilterSkipsLiveAppend() {
        // the widget tap-through repro: a filtered items page ("Expired (1)"
        // id-set filter) must not absorb ANY added row — even one whose id
        // is IN the set is skipped (conservative; refresh reconciles)
        List<Long> filter = Arrays.asList(1L, 2L);
        assertFalse(ItemListSV.shouldLiveAppend(filter, null, null, "", true));
    }

    @Test
    public void emptyItemIdSetFilterStillCountsAsActive() {
        // an EMPTY id set filters everything out (documented setter
        // contract), so it is an active narrowing filter too
        assertFalse(ItemListSV.shouldLiveAppend(Collections.<Long>emptyList(),
                null, null, "", true));
    }

    @Test
    public void tagFilterSkipsLiveAppend() {
        assertFalse(ItemListSV.shouldLiveAppend(null,
                new LinkedHashSet<>(Collections.singletonList("dairy")), null, "", true));
    }

    @Test
    public void locationFilterSkipsLiveAppend() {
        assertFalse(ItemListSV.shouldLiveAppend(null, null,
                new LinkedHashSet<>(Collections.singletonList(3L)), "", true));
    }

    @Test
    public void activeSearchSkipsLiveAppend() {
        assertFalse(ItemListSV.shouldLiveAppend(null, null, null, "milk", true));
    }

    @Test
    public void emptyTagAndLocationCollectionsStayInactive() {
        // null or EMPTY collections mean "no filter" per the setter
        // contracts: an all-clear list keeps the live-append
        assertTrue(ItemListSV.shouldLiveAppend(null,
                Collections.<String>emptySet(), Collections.<Long>emptySet(), "", true));
    }

    @Test
    public void archiveSideMismatchStillSkips() {
        // the pre-existing rule is preserved: an archived import row never
        // enters the main list (and vice versa) even with no filters
        assertFalse(ItemListSV.shouldLiveAppend(null, null, null, "", false));
    }
}
