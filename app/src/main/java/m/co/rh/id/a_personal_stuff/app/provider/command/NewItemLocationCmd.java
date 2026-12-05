package m.co.rh.id.a_personal_stuff.app.provider.command;

import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.base.dao.ItemLocationDao;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.aprovider.Provider;

public class NewItemLocationCmd {
    private ExecutorService mExecutorService;
    private ItemChangeNotifier mItemChangeNotifier;
    private ItemLocationDao mItemLocationDao;

    public NewItemLocationCmd(Provider provider) {
        mExecutorService = provider.get(ExecutorService.class);
        mItemChangeNotifier = provider.get(ItemChangeNotifier.class);
        mItemLocationDao = provider.get(ItemLocationDao.class);
    }

    public Single<ItemLocation> execute(ItemLocation itemLocation) {
        return Single.fromCallable(() -> {
                    mItemLocationDao.insertLocation(itemLocation);
                    mItemChangeNotifier.itemLocationAdded(itemLocation.clone());
                    return itemLocation;
                }).subscribeOn(Schedulers.from(mExecutorService));
    }
}
