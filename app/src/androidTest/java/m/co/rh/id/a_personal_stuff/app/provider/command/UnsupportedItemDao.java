package m.co.rh.id.a_personal_stuff.app.provider.command;

import androidx.sqlite.db.SupportSQLiteQuery;

import java.util.Date;
import java.util.List;

import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemLocationItemCount;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;

/**
 * Shared failure-injection base for the bulk-edit command tests: every
 * abstract {@link ItemDao} method throws
 * {@link UnsupportedOperationException} so a subclass declares ONLY the
 * overrides its scenario needs (one read delegation to the REAL dao plus
 * one throwing write - see the per-test subclasses). Room annotations are
 * not repeated here because this subclass is a plain Java stub never seen
 * by Room's annotation processor. Forcing a real Room write failure is
 * impractical: closing the in-memory DB does NOT work - Room's
 * SupportSQLiteOpenHelper lazily re-opens a closed database on the next
 * write, so the write silently succeeds against a fresh, empty DB and the
 * failure is masked (same reasoning as ArchiveItemCmdTest's
 * FailingItemDao).
 */
abstract class UnsupportedItemDao extends ItemDao {
    private static final String NOT_USED_MESSAGE = "not used by the failure-injection tests";

    @Override
    protected void deleteItemImagesByItemId(long itemId) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected void deleteItemTagsByItemId(long itemId) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected long insert(Item item) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected void update(Item item) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected void delete(Item item) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<ItemTag> findItemTagsByItemId(Long itemId) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<ItemImage> findItemImagesByItemIds(List<Long> itemIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<ItemTag> findItemTagsByItemIds(List<Long> itemIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> searchItem(String search) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> searchArchivedItem(String search) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> searchItemBarcode(String search) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<ItemTag> searchItemTag(String search) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<Long> findItemIdsByTagsChunk(List<String> tags) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<String> findDistinctTags() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<Long> findItemIdsByLocationIdsChunk(List<Long> locationIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<Long> findActiveItemIdsByLocationIdsChunk(List<Long> locationIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<ItemLocationItemCount> countItemsByLocationIds(List<Long> locationIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<ItemLocation> findItemLocationsByLocationIds(List<Long> locationIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> findItemsByBarcode(String barcode) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<Item> findItemsRaw(SupportSQLiteQuery query) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected List<Long> findItemIdsRaw(SupportSQLiteQuery query) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected long insert(ItemImage itemImage) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected void delete(ItemImage itemImage) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<ItemImage> findItemImagesByItemId(long itemId) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public ItemImage findItemImageByFileName(String fileName) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public long insert(ItemTag itemTag) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public void delete(ItemTag itemTag) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public Item findItemById(long itemId) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> findAllItems() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Long> getAllItemIds() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public int countItems() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public int countAllItems() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public Double sumInventoryValue() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public Double sumInventoryValueIncludingArchived() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> findItemsExpiringBefore(Date to) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public int countItemsExpiringBefore(Date to) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    public List<Item> findItemsWithMinAmount() {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected int setArchivedByIdsChunk(List<Long> itemIds, boolean archived,
                                        Date updatedDateTime) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected int setLocationIdByIdsChunk(List<Long> itemIds, Long locationId,
                                          Date updatedDateTime) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected void addTagToItemIdsChunk(String tag, List<Long> itemIds,
                                        Date createdDateTime) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }

    @Override
    protected int removeTagFromItemIdsChunk(String tag, List<Long> itemIds) {
        throw new UnsupportedOperationException(NOT_USED_MESSAGE);
    }
}
