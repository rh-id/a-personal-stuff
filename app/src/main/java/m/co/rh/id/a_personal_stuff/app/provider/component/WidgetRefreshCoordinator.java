package m.co.rh.id.a_personal_stuff.app.provider.component;

import android.content.Context;

import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import m.co.rh.id.a_personal_stuff.app.widget.InventoryWidgetProvider;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderDisposable;

/**
 * Process-lifetime owner of the widget's event-driven refresh triggers
 * (issue #27), mirroring DashboardCmd's ownership model: a
 * provider-registered {@link ProviderDisposable} whose dispose cancels the
 * subscriptions.
 * <ul>
 *     <li>any inventory item change → 700 ms debounce (the DashboardCmd
 *     constant: an import emits one event per item) → one-shot render
 *     enqueue;</li>
 *     <li>an expiry-lead-days setting change → the same debounced enqueue
 *     (the "expiring soon" row is computed with the lead window, so changing
 *     the setting changes the widget's data without any item event);</li>
 *     <li>any unlock transition (AppLockManager's unlock funnel) → immediate
 *     one-shot render enqueue, so a widget stuck on the "Locked" placeholder
 *     re-renders the data the moment the session unlocks.</li>
 * </ul>
 * The coordinator only ENQUEUES: {@code InventoryWidgetRenderWorker} applies
 * its own pinned-widget and lock checks at delivery time.
 */
public class WidgetRefreshCoordinator implements ProviderDisposable {

    private static final String TAG = WidgetRefreshCoordinator.class.getName();

    /** Same 700 ms debounce as {@code DashboardCmd}: an import emits one event per item. */
    private static final long REFRESH_DEBOUNCE_MILLIS = 700;

    private final Context mAppContext;
    private final ILogger mLogger;
    private final CompositeDisposable mCompositeDisposable;

    public WidgetRefreshCoordinator(Provider provider) {
        mAppContext = provider.getContext().getApplicationContext();
        mLogger = provider.get(ILogger.class);
        ItemChangeNotifier itemChangeNotifier = provider.get(ItemChangeNotifier.class);
        SettingsSharedPreferences settingsSharedPreferences =
                provider.get(SettingsSharedPreferences.class);
        AppLockManager appLockManager = provider.get(AppLockManager.class);
        mCompositeDisposable = new CompositeDisposable();
        mCompositeDisposable.add(Flowable.merge(
                // the Object cast lets the item stream and the integer
                // setting stream share one debounce (DashboardCmd pattern)
                itemChangeNotifier.getAnyItemChangeFlow()
                        .map(itemState -> (Object) itemState),
                settingsSharedPreferences.getExpiryAlertLeadDaysFlow()
                        .map(leadDays -> (Object) leadDays))
                .debounce(REFRESH_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS)
                .subscribe(ignored -> enqueueRender(),
                        throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
        mCompositeDisposable.add(appLockManager.getUnlockedFlow()
                .subscribe(ignored -> enqueueRender(),
                        throwable -> mLogger.e(TAG, throwable.getMessage(), throwable)));
    }

    private void enqueueRender() {
        try {
            InventoryWidgetProvider.enqueueRenderOneShot(mAppContext);
        } catch (Throwable throwable) {
            mLogger.e(TAG, throwable.getMessage(), throwable);
        }
    }

    @Override
    public void dispose(Context context) {
        mCompositeDisposable.dispose();
    }
}
