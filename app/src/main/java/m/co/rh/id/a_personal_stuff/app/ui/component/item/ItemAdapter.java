package m.co.rh.id.a_personal_stuff.app.ui.component.item;

import android.app.Activity;

import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import m.co.rh.id.a_personal_stuff.base.model.ItemState;

public abstract class ItemAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    abstract void notifyItemAdded(ItemState item);

    abstract void notifyItemUpdated(ItemState item);

    abstract void notifyItemDeleted(ItemState item);

    abstract void dispose(Activity activity);

    abstract void notifyItemRefreshed();

    /**
     * Batch counterpart of {@link #notifyItemUpdated(ItemState)} for one
     * bulk operation's payload: every state is found and replaced
     * individually (rows not loaded are skipped), then ONE full-range
     * rebind tells RecyclerView about them together - per-item change
     * notifications for a whole bulk op would fire hundreds of events for
     * a single user action.
     */
    void notifyItemsUpdated(List<ItemState> items) {
        for (ItemState item : items) {
            notifyItemUpdated(item);
        }
        notifyItemRangeChanged(0, getItemCount());
    }

    /**
     * Batch counterpart of {@link #notifyItemDeleted(ItemState)}. Default
     * no-op: removals are structural changes each adapter must compute
     * against its own backing list (see
     * {@link ItemRecyclerViewAdapter#notifyItemsDeleted(List)}); an adapter
     * that only rebinds has nothing to do here.
     */
    void notifyItemsDeleted(List<ItemState> items) {
        // no-op by default; the removal logic is adapter-specific
    }

}
