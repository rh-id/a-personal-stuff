package m.co.rh.id.a_personal_stuff.base.provider.notifier;

import java.util.List;

import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.subjects.PublishSubject;
import io.reactivex.rxjava3.subjects.Subject;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;

public class ItemChangeNotifier {
    private Subject<ItemState> mAddedSubject;
    private Subject<ItemState> mUpdatedSubject;
    private Subject<ItemState> mDeletedSubject;
    private Subject<ItemState> mArchivedSubject;
    private Subject<ItemState> mUnarchivedSubject;
    private Subject<List<ItemImage>> mDeletedItemImagesSubject;
    private Subject<ItemImage> mAddedItemImageSubject;
    private Subject<ItemTag> mDeletedItemTagSubject;
    private Subject<ItemTag> mAddedItemTagSubject;
    private Subject<ItemLocation> mAddedItemLocationSubject;
    private Subject<ItemLocation> mUpdatedItemLocationSubject;
    private Subject<ItemLocation> mDeletedItemLocationSubject;
    private Subject<List<ItemState>> mItemsUpdatedSubject;
    private Subject<List<ItemState>> mItemsDeletedSubject;
    private Subject<List<ItemState>> mItemsArchivedSubject;
    private Subject<List<ItemState>> mItemsUnarchivedSubject;

    public ItemChangeNotifier() {
        mAddedSubject = PublishSubject.<ItemState>create().toSerialized();
        mUpdatedSubject = PublishSubject.<ItemState>create().toSerialized();
        mDeletedSubject = PublishSubject.<ItemState>create().toSerialized();
        mArchivedSubject = PublishSubject.<ItemState>create().toSerialized();
        mUnarchivedSubject = PublishSubject.<ItemState>create().toSerialized();
        mItemsUpdatedSubject = PublishSubject.<List<ItemState>>create().toSerialized();
        mItemsDeletedSubject = PublishSubject.<List<ItemState>>create().toSerialized();
        mItemsArchivedSubject = PublishSubject.<List<ItemState>>create().toSerialized();
        mItemsUnarchivedSubject = PublishSubject.<List<ItemState>>create().toSerialized();
        mDeletedItemImagesSubject = PublishSubject.<List<ItemImage>>create().toSerialized();
        mAddedItemImageSubject = PublishSubject.<ItemImage>create().toSerialized();
        mDeletedItemTagSubject = PublishSubject.<ItemTag>create().toSerialized();
        mAddedItemTagSubject = PublishSubject.<ItemTag>create().toSerialized();
        mAddedItemLocationSubject = PublishSubject.<ItemLocation>create().toSerialized();
        mUpdatedItemLocationSubject = PublishSubject.<ItemLocation>create().toSerialized();
        mDeletedItemLocationSubject = PublishSubject.<ItemLocation>create().toSerialized();
    }

    public void itemAdded(ItemState itemState) {
        mAddedSubject.onNext(itemState);
    }

    public void itemUpdated(ItemState itemState) {
        mUpdatedSubject.onNext(itemState);
    }

    public void itemDeleted(ItemState itemState) {
        mDeletedSubject.onNext(itemState);
    }

    public void itemArchived(ItemState itemState) {
        mArchivedSubject.onNext(itemState);
    }

    public void itemUnarchived(ItemState itemState) {
        mUnarchivedSubject.onNext(itemState);
    }

    public Flowable<ItemState> getAddedItemFlow() {
        return Flowable.fromObservable(mAddedSubject, BackpressureStrategy.BUFFER);
    }

    public Flowable<ItemState> getUpdatedItemFlow() {
        return Flowable.fromObservable(mUpdatedSubject, BackpressureStrategy.BUFFER);
    }

    public Flowable<ItemState> getDeletedItemFlow() {
        return Flowable.fromObservable(mDeletedSubject, BackpressureStrategy.BUFFER);
    }

    public Flowable<ItemState> getArchivedItemFlow() {
        return Flowable.fromObservable(mArchivedSubject, BackpressureStrategy.BUFFER);
    }

    public Flowable<ItemState> getUnarchivedItemFlow() {
        return Flowable.fromObservable(mUnarchivedSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Emits the affected item on any item add/update/delete/archive/unarchive
     * (singular and batch emissions, the latter flattened to their member
     * states). Convenience for consumers that only need to know "something
     * about this item changed". Its consumers (DashboardCmd,
     * StatisticsPage, StockMovementsListSV) are all refresh-style: they
     * re-read derived data per emission and never patch rows from the
     * payload, so a batch emission must remain DERIVED-DATA REFRESH SAFE -
     * each flattened member is a complete ItemState carrying the same
     * flow semantics as its source batch flow (a flattened
     * {@link #getDeletedItemsFlow()} member means "item + all module child
     * data wiped", exactly like the singular flow), so a consumer can treat
     * a batch-driven burst like the equivalent series of singular events.
     */
    public Flowable<ItemState> getAnyItemChangeFlow() {
        return Flowable.mergeArray(
                getAddedItemFlow(),
                getUpdatedItemFlow(),
                getDeletedItemFlow(),
                getArchivedItemFlow(),
                getUnarchivedItemFlow(),
                getUpdatedItemsFlow().flatMapIterable(itemStates -> itemStates),
                getDeletedItemsFlow().flatMapIterable(itemStates -> itemStates),
                getArchivedItemsFlow().flatMapIterable(itemStates -> itemStates),
                getUnarchivedItemsFlow().flatMapIterable(itemStates -> itemStates));
    }

    public void itemImageDeleted(List<ItemImage> itemImages) {
        mDeletedItemImagesSubject.onNext(itemImages);
    }

    public Flowable<List<ItemImage>> getDeletedItemImagesFlow() {
        return Flowable.fromObservable(mDeletedItemImagesSubject, BackpressureStrategy.BUFFER);
    }

    public void itemImageAdded(ItemImage itemImage) {
        mAddedItemImageSubject.onNext(itemImage);
    }

    public Flowable<ItemImage> getAddedItemImageFlow() {
        return Flowable.fromObservable(mAddedItemImageSubject, BackpressureStrategy.BUFFER);
    }

    public void itemTagDeleted(ItemTag itemTag) {
        mDeletedItemTagSubject.onNext(itemTag);
    }

    public Flowable<ItemTag> getDeletedItemTagFlow() {
        return Flowable.fromObservable(mDeletedItemTagSubject, BackpressureStrategy.BUFFER);
    }

    public void itemTagAdded(ItemTag itemTag) {
        mAddedItemTagSubject.onNext(itemTag);
    }

    public Flowable<ItemTag> getAddedItemTagFlow() {
        return Flowable.fromObservable(mAddedItemTagSubject, BackpressureStrategy.BUFFER);
    }

    public void itemLocationAdded(ItemLocation itemLocation) {
        mAddedItemLocationSubject.onNext(itemLocation);
    }

    public Flowable<ItemLocation> getAddedItemLocationFlow() {
        return Flowable.fromObservable(mAddedItemLocationSubject, BackpressureStrategy.BUFFER);
    }

    public void itemLocationUpdated(ItemLocation itemLocation) {
        mUpdatedItemLocationSubject.onNext(itemLocation);
    }

    public Flowable<ItemLocation> getUpdatedItemLocationFlow() {
        return Flowable.fromObservable(mUpdatedItemLocationSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Carries the deleted location's PRE-DELETE snapshot (its id, name and
     * old parentLocationId) so subscribers can remove the picker row. The
     * item rows affected by the delete (promotion of child locations,
     * unlocating the location's items) are signaled SEPARATELY through
     * {@link #itemUpdated(ItemState)} broadcasts from
     * {@code DeleteItemLocationCmd} - and NEVER on
     * {@link #getDeletedItemFlow()}: that flow means "item + all module
     * child data wiped" (see ArchiveItemCmd), which a location delete is not.
     */
    public void itemLocationDeleted(ItemLocation itemLocation) {
        mDeletedItemLocationSubject.onNext(itemLocation);
    }

    public Flowable<ItemLocation> getDeletedItemLocationFlow() {
        return Flowable.fromObservable(mDeletedItemLocationSubject, BackpressureStrategy.BUFFER);
    }

    // batch (bulk-edit) item flows: the list-valued mirrors of the five
    // singular item flows above. A batch payload is a list of COMPLETE
    // ItemStates (item row + images + tags + resolved location), cloned by
    // the emitting command, and it is emitted ONCE per bulk operation -
    // never per item. Batch flows carry the same per-item semantics as
    // their singular counterparts.

    /**
     * Emits the complete post-write states of every item changed by a bulk
     * operation that is neither an archive toggle nor a delete (bulk
     * location move, bulk tag add/remove). Like
     * {@link #itemUpdated(ItemState)}: subscribers patch their in-memory
     * rows from the payload or refresh the referenced item - the states
     * carry what the write produced, not a pre-write snapshot.
     */
    public void itemsUpdated(List<ItemState> itemStates) {
        mItemsUpdatedSubject.onNext(itemStates);
    }

    public Flowable<List<ItemState>> getUpdatedItemsFlow() {
        return Flowable.fromObservable(mItemsUpdatedSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Emits the pre-delete complete states wiped by a bulk delete. Same
     * hard semantics as {@link #itemDeleted(ItemState)}: the item row AND
     * ALL module child data (the six module tables) are gone once this
     * flows - the module event handlers listening to
     * {@link #getDeletedItemFlow()} are the wipe mechanism, so a bulk
     * delete NEVER emits here while any child rows survive.
     */
    public void itemsDeleted(List<ItemState> itemStates) {
        mItemsDeletedSubject.onNext(itemStates);
    }

    public Flowable<List<ItemState>> getDeletedItemsFlow() {
        return Flowable.fromObservable(mItemsDeletedSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Emits the complete post-write states of every item a bulk operation
     * archived. Same semantics as {@link #itemArchived(ItemState)}: the
     * row is toggled IN PLACE (no child data touched), so these flows
     * NEVER carry deleted semantics - nothing may react to them by wiping
     * child rows.
     */
    public void itemsArchived(List<ItemState> itemStates) {
        mItemsArchivedSubject.onNext(itemStates);
    }

    public Flowable<List<ItemState>> getArchivedItemsFlow() {
        return Flowable.fromObservable(mItemsArchivedSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Emits the complete post-write states of every item a bulk operation
     * unarchived. Same semantics as {@link #itemUnarchived(ItemState)}
     * (and the sibling {@link #itemsArchived(List)}): the row is toggled
     * IN PLACE, so these flows NEVER carry deleted semantics.
     */
    public void itemsUnarchived(List<ItemState> itemStates) {
        mItemsUnarchivedSubject.onNext(itemStates);
    }

    public Flowable<List<ItemState>> getUnarchivedItemsFlow() {
        return Flowable.fromObservable(mItemsUnarchivedSubject, BackpressureStrategy.BUFFER);
    }
}
