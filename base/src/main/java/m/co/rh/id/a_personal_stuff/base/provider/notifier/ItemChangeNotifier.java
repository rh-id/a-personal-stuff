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

    public ItemChangeNotifier() {
        mAddedSubject = PublishSubject.<ItemState>create().toSerialized();
        mUpdatedSubject = PublishSubject.<ItemState>create().toSerialized();
        mDeletedSubject = PublishSubject.<ItemState>create().toSerialized();
        mArchivedSubject = PublishSubject.<ItemState>create().toSerialized();
        mUnarchivedSubject = PublishSubject.<ItemState>create().toSerialized();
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
     * Emits the affected item on any item add/update/delete/archive/unarchive.
     * Convenience for consumers that only need to know "something about this item changed".
     */
    public Flowable<ItemState> getAnyItemChangeFlow() {
        return Flowable.mergeArray(
                getAddedItemFlow(),
                getUpdatedItemFlow(),
                getDeletedItemFlow(),
                getArchivedItemFlow(),
                getUnarchivedItemFlow());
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
}
