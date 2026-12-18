package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import java.util.List;

import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.component.AppNotificationHandler;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockAuth;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavActivityLifecycle;
import m.co.rh.id.anavigator.component.NavBackPressResult;
import m.co.rh.id.anavigator.component.NavOnBackPressed;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

/**
 * Full-screen lock route for the biometric app lock (issue #30). Opaque over
 * whatever route stack was restored, non-dismissable with back, and the ONLY
 * place that lifts the lock: a successful system authentication marks the
 * process unlocked before any navigation happens, then replays the
 * notification intents MainActivity deferred while the lock was up.
 * <p>
 * Navigation on success is derived from the LIVE stack shape, not from the
 * recorded engagement mode: {@code isInitialRoute()} is exactly the
 * initial-route engagement (LockPage is the stack's only route -> replace
 * with HOME), while any deeper stack means the overlay engagement or a
 * snapshot-restored LockPage (-> pop). The mode recorded in
 * {@link AppLockManager} stays as engagement metadata; deriving from the
 * stack is what keeps a LockPage deserialized from a saved-state snapshot
 * correct, because no engagement ran in that process to record a mode.
 * <p>
 * NO prompting in initState nor as the primary createView path: initState is
 * SKIPPED for a view deserialized from a saved-state snapshot (so a prompt
 * there would never fire on a restored-stack launch), while createView
 * re-runs on reBuildAllRoute (so prompting as createView's primary path
 * would re-request on every rebuild). The prompt fires from
 * {@link NavActivityLifecycle#onNavActivityResumed} instead — the navigator
 * dispatches that on every activity resume to all stack views — and dedupes
 * through the presenting flag owned by the {@link AppLockAuth} singleton
 * (generation-guarded; stale callbacks of superseded presentations are
 * discarded there). That hook alone still misses one ordering: on a
 * restored-stack launch the gate listener pushes this page during the
 * restore announcement and the navigator builds the view only after
 * onResume, so the resume dispatch sees an unbuilt view; createView
 * therefore re-fires the prompt itself when the activity is already
 * resumed. Injection needs no per-instance wiring flag: the navigator owns
 * it through {@code provideComponent}/{@code @NavInject}, which re-run on
 * every fresh push and snapshot restore (unlike initState). reBuildAllRoute
 * re-runs createView but NOT the injection — the resolved singleton refs
 * simply persist through a rebuild — which is exactly why the old manual
 * in-createView resolution needed a no-fetch-on-rebuild flag and this
 * scheme needs none. The Unlock button retries through forcePresent, which
 * recovers even from a silently wedged presentation. All prompt-related
 * state is transient: re-authenticating after a process death is the
 * feature working.
 */
public class LockPage extends StatefulView<Activity> implements RequireComponent<Provider>,
        NavActivityLifecycle<Activity>, NavOnBackPressed<Activity>, View.OnClickListener {

    @NavInject
    private transient INavigator mNavigator;
    private transient AppLockManager mAppLockManager;
    private transient AppNotificationHandler mAppNotificationHandler;
    private transient AppLockAuth mAppLockAuth;

    private transient View mButtonUnlock;
    private transient View mTextNoAuth;
    private transient View mButtonOpenSecuritySettings;

    @Override
    public void provideComponent(Provider provider) {
        mAppLockManager = provider.get(AppLockManager.class);
        mAppNotificationHandler = provider.get(AppNotificationHandler.class);
        mAppLockAuth = provider.get(AppLockAuth.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View view = activity.getLayoutInflater().inflate(R.layout.page_lock, container, false);
        mButtonUnlock = view.findViewById(R.id.button_unlock);
        mTextNoAuth = view.findViewById(R.id.text_no_auth);
        mButtonOpenSecuritySettings = view.findViewById(R.id.button_open_security_settings);
        mButtonUnlock.setOnClickListener(this);
        mButtonOpenSecuritySettings.setOnClickListener(this);
        updateAuthUi(activity);
        // The resume hook can run BEFORE this view exists: on a restored-stack
        // launch the gate listener pushes this page during the restore
        // announcement — the tail of a main-thread handler post, which can
        // land before OR after onResume — while the navigator builds views
        // through the main handler AFTER onResume — so onNavActivityResumed
        // saw an unbuilt view and skipped the auto-prompt (the provider refs
        // themselves are NOT missed on restore: provideComponent re-runs for
        // deserialized views). The isAtLeast(RESUMED) check below covers
        // both orderings: if the activity is already resumed here, that
        // missed resume is re-fired now; in the other order (initial-route
        // cold start, view built first) the state is below RESUMED here and
        // onNavActivityResumed handles it.
        if (activity instanceof LifecycleOwner
                && ((LifecycleOwner) activity).getLifecycle()
                .getCurrentState().isAtLeast(Lifecycle.State.RESUMED)
                && mAppLockManager != null
                && mAppLockManager.isLocked()
                && !mAppLockAuth.isPresenting()) {
            presentPrompt(activity, false);
        }
        return view;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mNavigator = null;
        mAppLockManager = null;
        mAppNotificationHandler = null;
        if (mAppLockAuth != null) {
            // the system prompt must never outlive the lock surface
            // (a-medic-log LockDialog invariant): dispose-time cancel, a
            // no-op when nothing is presenting
            mAppLockAuth.cancel();
        }
        mAppLockAuth = null;
        mButtonUnlock = null;
        mTextNoAuth = null;
        mButtonOpenSecuritySettings = null;
    }

    @Override
    public void onNavActivityResumed(Activity activity) {
        // covers: first attach, return from background (the feature's whole
        // point), and return from the device security settings (the user may
        // have set up a screen lock meanwhile -> re-evaluate support).
        // mButtonUnlock == null IS the "createView has not run yet" test: the
        // dispatch can observe this route before its view is built (a
        // restored-stack launch dispatches resume before the navigator builds
        // views). ensurePresented itself dedupes while a presentation is in
        // flight (the presenting flag is owned by AppLockAuth), so every
        // resume is safe to request through.
        if (mButtonUnlock == null || mAppLockManager == null || !mAppLockManager.isLocked()) {
            return;
        }
        updateAuthUi(activity);
        if (!mAppLockAuth.isPresenting()) {
            presentPrompt(activity, false);
        }
    }

    @Override
    public NavBackPressResult onBackPressed(View currentView, Activity activity, INavigator navigator) {
        // the lock is never dismissable with back: noPop() swallows the
        // press (shouldInterceptBack() stays true so the predictive-back
        // dispatcher keeps animating)
        return NavBackPressResult.noPop();
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == R.id.button_unlock) {
            // explicit user intent to (re)try the authentication: force=true
            // recovers even from a silently wedged presentation (a-medic-log
            // AppLockAuthHandler pattern), covering prompt-cancel, lockout
            // and any resume where the auto-prompt did not fire
            Activity activity = (Activity) v.getContext();
            updateAuthUi(activity);
            presentPrompt(activity, true);
        } else if (id == R.id.button_open_security_settings) {
            try {
                v.getContext().startActivity(
                        new Intent(Settings.ACTION_SECURITY_SETTINGS));
            } catch (ActivityNotFoundException e) {
                // exotic devices without a security settings screen: nothing
                // sensible to open, the lock page simply stays as-is
            }
        }
    }

    /**
     * Toggles between the normal (unlock button) and no-auth (explanation +
     * device-settings CTA) states. Called from createView and every resume so
     * a screen lock set up WHILE the page is showing is picked up without a
     * process restart.
     */
    private void updateAuthUi(Activity activity) {
        boolean supported = AppLockAuth.isSupported(activity);
        mButtonUnlock.setVisibility(supported ? View.VISIBLE : View.GONE);
        mTextNoAuth.setVisibility(supported ? View.GONE : View.VISIBLE);
        mButtonOpenSecuritySettings.setVisibility(
                supported ? View.GONE : View.VISIBLE);
    }

    /**
     * Requests the system authentication prompt through the AppLockAuth
     * singleton, which owns the presenting flag and discards callbacks of
     * superseded presentations. {@code force} is for explicit user intent
     * (the Unlock button): it resets the presenting flag so a silently
     * wedged presentation can still be retried; the automatic resume path
     * passes false and lets the presenting flag dedupe. The fault-isolation
     * try/catch lives inside AppLockAuth's deferred presentation.
     */
    private void presentPrompt(Activity activity, boolean force) {
        if (!(activity instanceof FragmentActivity)) {
            // defensive: the prompt facade needs FragmentActivity; the only
            // activity in this app (MainActivity) always satisfies it
            return;
        }
        AppLockAuth.Callback callback = new AppLockAuth.Callback() {
            @Override
            public void onAuthSuccess() {
                unlock();
            }

            @Override
            public void onAuthError(int errorCode) {
                // stayed locked: the system prompt already showed the
                // reason (cancel / wrong biometric / timeout). Lockout
                // variants additionally get the device-settings CTA,
                // because only leaving the app (or waiting out the
                // lockout) helps there. Null-guarded: dispose() (during a
                // concurrent unlock/teardown) nulls the view refs while a
                // same-generation callback can still arrive
                View cta = mButtonOpenSecuritySettings;
                if (cta != null
                        && (errorCode == AppLockAuth.ERROR_LOCKOUT
                        || errorCode == AppLockAuth.ERROR_LOCKOUT_PERMANENT)) {
                    cta.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onAuthUnavailable() {
                Activity attached = currentActivity();
                if (attached != null) {
                    updateAuthUi(attached);
                }
            }
        };
        CharSequence title = activity.getString(R.string.app_lock_title);
        CharSequence subtitle = activity.getString(R.string.app_lock_description);
        if (force) {
            mAppLockAuth.forcePresent((FragmentActivity) activity, title, subtitle, callback);
        } else {
            mAppLockAuth.ensurePresented((FragmentActivity) activity, title, subtitle, callback);
        }
    }

    /**
     * Lifts the lock and leaves this route. Order is load-bearing:
     * markUnlocked BEFORE the navigation mutation (the lock-gate listener in
     * MainActivity observes every route change and would re-push this page
     * otherwise), pending intents AFTER it (in INITIAL mode the replaced-in
     * HomePage buffers the notification queue flows until it subscribes; in
     * OVERLAY mode the restored pages are already subscribed). Both
     * collaborators are captured BEFORE the navigation call because pop()/
     * replace() dispose this StatefulView synchronously — dispose() nulls
     * the fields, and using them after the navigation call NPEs (caught live
     * on the unlock E2E path).
     */
    private void unlock() {
        // All three collaborators are captured BEFORE the navigation call:
        // pop()/replace() dispose this StatefulView synchronously — dispose()
        // nulls the fields, and using any of them after the navigation call
        // NPEs (caught live on the unlock E2E path, twice)
        AppLockManager appLockManager = mAppLockManager;
        AppNotificationHandler notificationHandler = mAppNotificationHandler;
        INavigator navigator = mNavigator;
        if (appLockManager == null || notificationHandler == null || navigator == null) {
            // disposed view answering a stale callback: nothing to lift
            return;
        }
        appLockManager.markUnlocked();
        if (navigator.isInitialRoute()) {
            navigator.replace(Routes.HOME_PAGE);
        } else {
            navigator.pop();
        }
        // Heal the view container after the unlock navigation. On API 36 the
        // prompt-to-pop sequence can leave the NavViewLayout with an EMPTY
        // child list while the route stack and its views stay intact (caught
        // live: the revealed page rendered once, then the hierarchy went
        // empty and the page stopped scrolling — animateTo() bails on
        // getCurrentView()==null). reBuildAllRoute rebuilds every route view
        // into a fresh NavViewLayout and re-installs the content view, the
        // same mechanism MainActivity already uses on configuration changes,
        // so it repairs any such state regardless of its exact trigger.
        navigator.reBuildAllRoute();
        Activity activity = navigator.getActivity();
        if (activity != null) {
            // the content swap skips the initial inset dispatch (see the
            // matching requestApplyInsets in MainActivity's rebuild flow)
            activity.getWindow().getDecorView().requestApplyInsets();
            // the session is unlocked: unblock screen capture again — the
            // flag is HELD while the lock is enforced (reviewer P1-3), so
            // the unlock side must clear it or foreground screenshots stay
            // blocked until the next resume
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        List<Intent> pendingIntents = appLockManager.drainPendingIntents();
        for (Intent intent : pendingIntents) {
            notificationHandler.processNotification(intent);
        }
    }

    private Activity currentActivity() {
        return mNavigator != null ? mNavigator.getActivity() : null;
    }
}
