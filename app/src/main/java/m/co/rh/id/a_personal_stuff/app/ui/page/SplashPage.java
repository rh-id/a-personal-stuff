package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;

import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

public class SplashPage extends StatefulView<Activity> implements RequireComponent<Provider> {
    @NavInject
    private transient INavigator mNavigator;
    private transient Runnable mNavigateRunnable;
    private transient Handler mHandler;

    private String mNextPage;

    public SplashPage(String nextPage) {
        mNextPage = nextPage;
    }

    @Override
    public void provideComponent(Provider provider) {
        // provideComponent ALWAYS re-runs — including for a SplashPage
        // deserialized from a snapshot whose top is SPLASH (process death
        // during the splash second). Scheduling here instead of initState is
        // what makes such a relaunch self-heal instead of wedging.
        mNavigateRunnable = this::navigateToNext;
        mHandler = provider.get(Handler.class);
        mHandler.postDelayed(mNavigateRunnable, 1000);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        return activity.getLayoutInflater().inflate(R.layout.page_splash, container, false);
    }

    private void navigateToNext() {
        // Fire-time guard — the pending heal can outlive the splash being
        // the live top in two real ways, and a stale fire MUST be a no-op:
        // (a) another route — e.g. an engaged LockPage — covers the splash
        // when the fire lands: a bare replace() pops the CURRENT top route,
        // which would be an unlock bypass; (b) the activity already tore
        // down: the old unguarded replace() hit an empty stack after exit
        // and fell back to a push. Only act while this splash is still the
        // live top. (Scheduling context: provideComponent DOES re-run on
        // snapshot restore — that re-scheduling is the process-death wedge
        // fix — but injection does NOT re-run on reBuildAllRoute, which
        // rebuilds the existing instance without re-injecting.)
        NavRoute current = mNavigator.getCurrentRoute();
        if (current != null
                && Routes.SPLASH_PAGE.equals(current.getRouteName())) {
            mNavigator.replace(mNextPage);
        }
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        // the provider Handler has no per-view lifecycle: a disposed splash
        // must never fire its pending navigation
        mHandler.removeCallbacks(mNavigateRunnable);
        mHandler = null;
        mNavigator = null;
    }
}
