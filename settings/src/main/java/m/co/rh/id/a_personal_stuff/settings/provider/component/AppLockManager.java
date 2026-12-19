package m.co.rh.id.a_personal_stuff.settings.provider.component;

import android.content.Intent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import co.rh.id.lib.rx3_utils.subject.QueueSubject;
import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.disposables.Disposable;
import m.co.rh.id.aprovider.Provider;

/**
 * Process-lifetime state keeper for the biometric app lock (issue #30).
 * <p>
 * The lock model is fixed (no user-selectable timing): the app is LOCKED at
 * process start and re-locks ONLY when the SCREEN TURNS OFF
 * ({@code ACTION_SCREEN_OFF}, delivered to the application-scope receiver in
 * MainApplication which calls {@link #markLocked()}) or when the process
 * dies ({@link #mUnlocked} is deliberately NOT persisted, so a fresh process
 * starts locked — pinned by the :app androidTest
 * AppLockManagerTest#unlockedFlagIsNotPersistedAcrossFreshManagers).
 * Backgrounding without a screen-off (home press, app switch, screen stays
 * on) NEVER re-locks: the session unlock from {@link #markUnlocked()} stands
 * for the whole time the screen stays on.
 * <p>
 * Every engagement entry point (cold start, snapshot-restore gate, and the
 * background/screen-off return in MainActivity.onResume) consults
 * {@link #shouldEngageLock()}, which on top of the pref/unlock state asks the
 * device-unlock grace (see {@link AppLockDeviceUnlockGuard}): when the OS
 * currently trusts the device, the engagement is skipped so returning right
 * after unlocking the phone does not ask for the same credential twice.
 * <p>
 * It also carries two pieces of cross-component state that have no other
 * owner:
 * <ul>
 *     <li>the pending notification {@link Intent}s stashed by MainActivity
 *     while the lock screen is up (deferring
 *     {@code AppNotificationHandler.processNotification} keeps HomePage's
 *     "push regardless of current page" subscriptions from firing under the
 *     lock screen), drained and flushed by LockPage after a successful
 *     unlock;</li>
 *     <li>the mode the lock engaged with, purely informational (LockPage
 *     derives its exit navigation from the live navigator stack shape, which
 *     also covers a LockPage restored from a saved-state snapshot where no
 *     engagement ran in this process).</li>
 * </ul>
 * All access happens on the main thread (activity lifecycle, navigator
 * callbacks, and the BiometricPrompt executor are all main-thread), so the
 * mutable state needs no locking — with ONE exception: {@link #mUnlocked} is
 * volatile (see its field javadoc).
 */
public class AppLockManager {

    /**
     * Lock engaged as the INITIAL route (empty restored stack: true first
     * start or after an app update cleared the snapshot). Unlock replaces the
     * route with the home page.
     * <p>
     * No longer produced as of the splash-flow redesign (the initial route is
     * always the splash page; the cold-start engagement now pushes the lock
     * OVER the home page from HomePage.initState, recording
     * {@link #MODE_OVERLAY}). The constant stays because a lock page
     * deserialized from an OLD saved-state snapshot may still carry it, and
     * LockPage's exit navigation derives from the live stack shape anyway.
     */
    public static final int MODE_INITIAL = 0;
    /**
     * Lock pushed OVER a restored route stack (process death / force-stop /
     * recents swipe-away). Unlock pops back to the route beneath.
     */
    public static final int MODE_OVERLAY = 1;

    /**
     * Answers "was the DEVICE unlocked within the recent grace window?"
     * (see {@link AppLockDeviceUnlockGuard}) so the lock can skip its own
     * prompt right after the user unlocked the phone. Injectable for tests.
     */
    public interface DeviceUnlockGuard {
        boolean isDeviceRecentlyUnlocked();
    }

    /**
     * Processes a stashed notification intent on the caller's thread.
     * Implemented by the app module's AppNotificationHandler so this
     * settings-module class needs no app-module import.
     */
    public interface PendingIntentProcessor {
        void processNotification(Intent intent);
    }

    private final SettingsSharedPreferences mSettingsSharedPreferences;
    private final DeviceUnlockGuard mDeviceUnlockGuard;
    /**
     * Subscription to the app-lock-enabled pref flow, owned for this
     * component's process lifetime (the global provider is only disposed on
     * crash-exit, so no explicit dispose is needed). See the constructor for
     * what the subscription does.
     */
    private final Disposable mAppLockEnabledSubscription;
    /**
     * Volatile on purpose: besides the main thread (activity lifecycle,
     * navigator callbacks) this flag is ALSO read from WorkManager threads —
     * the inventory widget render worker (issue #27) calls {@link
     * #isLocked()} off-main to decide between the data and the "Locked"
     * placeholder render. Without the volatile write the widget could keep
     * showing stale lock state after an unlock (no happens-before edge from
     * the unlocking thread to the worker thread).
     */
    private volatile boolean mUnlocked;
    /**
     * Unlock funnel for the widget refresh (issue #27): fed by {@link
     * #markUnlocked()} itself, so EVERY unlock trigger site is covered
     * through this single seam — LockPage's successful authentication,
     * MainActivity's restore-gate trust veto and background-return trust
     * veto, HomePage's cold-start trust veto, and the mid-session pref
     * enable (whose emission is a deliberately redundant, harmless render —
     * the widget render worker re-checks {@link #isLocked()} anyway).
     * QueueSubject (the AppNotificationHandler relay pattern) so a subscriber
     * registering after an unlock — the async provider wiring can complete
     * after HomePage.initState — still receives the emission.
     */
    private final QueueSubject<Object> mUnlockedSubject = new QueueSubject<>();
    /**
     * Set when the activity leaves the foreground ({@link #onBackgrounded()}),
     * consumed exactly once by {@link #consumeBackgroundedReturn()}. The LOCK
     * DECISION is NOT made here — MainActivity uses this only to tell a
     * background return apart from a cold start; the lock decision itself is
     * made by the caller via {@link #shouldEngageLock()}/{@link #isLocked()}.
     */
    private boolean mBackgrounded;
    private int mLockMode;
    private final ArrayList<Intent> mPendingIntents;

    public AppLockManager(Provider provider) {
        this(provider, new AppLockDeviceUnlockGuard());
    }

    public AppLockManager(Provider provider, DeviceUnlockGuard deviceUnlockGuard) {
        // resolved from the CONSTRUCTOR provider on purpose: the first get()
        // happens during startup wiring (MainActivity.onCreate resolves this
        // component through BaseApplication.of(...).getProvider()), when the
        // global provider is already fully built. provider.get() on the
        // async settings registration simply blocks until the factory
        // completes.
        mSettingsSharedPreferences = provider.get(SettingsSharedPreferences.class);
        mDeviceUnlockGuard = deviceUnlockGuard;
        mUnlocked = false;
        mBackgrounded = false;
        mLockMode = MODE_OVERLAY;
        mPendingIntents = new ArrayList<>();
        // REACTIVE session semantics for a mid-session enable (the auth-gated
        // SecurityMenuSV toggle only writes the pref; this state owner reacts
        // to the flow): enabling the lock while the app is running must not
        // ambush the user — the process was already trusted this session, so
        // it stays unlocked and the lock engages on the next app open / after
        // the next screen-off. skip(1) drops the startup-replay emission (the
        // loaded pref value): a pref already true at construction is a
        // fresh-process cold start and MUST stay locked. Stale subscriptions
        // of discarded test managers only ever see emissions that mark
        // themselves unlocked — harmless.
        mAppLockEnabledSubscription = mSettingsSharedPreferences
                .getAppLockEnabledFlow()
                .skip(1)
                .subscribe(appLockEnabled -> {
                    if (appLockEnabled) {
                        markUnlocked();
                    }
                });
    }

    /**
     * @return true when the lock should be enforced for a fresh process
     * start: the user setting is enabled and this process has not
     * authenticated yet.
     */
    public boolean shouldLock() {
        return mSettingsSharedPreferences.isAppLockEnabled() && !mUnlocked;
    }

    /**
     * Alias of {@link #shouldLock()} read as "is the gate currently
     * enforced" — the flag the lock-gate route-changed listener and the
     * notification deferral in MainActivity consult.
     */
    public boolean isLocked() {
        return shouldLock();
    }

    /**
     * Marks this process authenticated. MUST be called BEFORE the unlock
     * navigation mutation so the lock-gate listener (which observes every
     * route change) does not immediately re-push the lock page.
     * <p>
     * Also feeds the unlock funnel ({@link #getUnlockedFlow()}) consumed by
     * the :app module's WidgetRefreshCoordinator so the home-screen widget
     * re-renders as soon as the session unlocks (see the field javadoc for
     * why the funnel lives here).
     */
    public void markUnlocked() {
        mUnlocked = true;
        mUnlockedSubject.onNext(Boolean.TRUE);
    }

    /**
     * @return a replaying flow of unlock transitions (one emission per
     * {@link #markUnlocked()} call), for process-lifetime subscribers that
     * must react to the session becoming unlocked regardless of which of the
     * unlock trigger sites ran.
     */
    public Flowable<Object> getUnlockedFlow() {
        return Flowable.fromObservable(mUnlockedSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Re-engages the lock: invalidates this process's session unlock so
     * {@link #isLocked()} flips back to true. Called by the application-scope
     * {@code ACTION_SCREEN_OFF} receiver in MainApplication — under the
     * screen-off model this is the ONLY background event that re-locks
     * (process death re-locks implicitly via the non-persisted flag).
     * Harmless when the lock feature is disabled: {@link #shouldLock()}
     * consults the pref, so the gate stays open.
     */
    public void markLocked() {
        mUnlocked = false;
    }

    /**
     * Engagement decision for ALL entry points (HomePage initState after the
     * splash, the snapshot-restore gate listener, AND the background /
     * screen-off return path in MainActivity.onResume): true when the lock
     * must engage NOW. On top of the plain pref/unlock state this consults
     * the device-unlock grace — when the OS currently trusts the device (it
     * is unlocked with a live auth token; see {@link AppLockDeviceUnlockGuard}
     * for the verified semantics), the engagement is skipped, so opening or
     * returning to the app right after unlocking the phone does not ask for
     * the same credential twice.
     * <p>
     * PURE: this method has NO side effects (an earlier version marked the
     * session unlocked on a trust veto, which let the restore-gate listener
     * veto-and-pop a lock the background-return path had just pushed —
     * caught live). Callers that accept the veto decide themselves whether
     * to {@link #markUnlocked()}.
     */
    public boolean shouldEngageLock() {
        if (!mSettingsSharedPreferences.isAppLockEnabled()) {
            return false;
        }
        if (mUnlocked) {
            return false;
        }
        return !mDeviceUnlockGuard.isDeviceRecentlyUnlocked();
    }

    /**
     * Records that the activity left the foreground. Called from
     * {@code MainActivity.onPause}/{@code MainActivity.onStop} when
     * {@code isFinishing()} is false — finishing is activity teardown, not
     * backgrounding. Feeds ONLY the background-return flag consumed by
     * {@link #consumeBackgroundedReturn()}; it never re-locks by itself.
     */
    public void onBackgrounded() {
        mBackgrounded = true;
    }

    /**
     * One-shot "did the activity come back from the background?" probe,
     * called from {@code MainActivity.onResume} on EVERY resume. Returns true
     * exactly once per background return and then clears the flag.
     * <p>
     * Cold start returns false (never backgrounded in this process):
     * HomePage.initState and the snapshot-restore gate listener own that
     * path, and pushing here would race the asynchronous restore which
     * replaces the whole route stack.
     * <p>
     * This is NOT the lock decision — it only distinguishes a background
     * return from a cold start. The caller decides engagement via
     * {@link #shouldEngageLock()}/{@link #isLocked()}.
     */
    public boolean consumeBackgroundedReturn() {
        boolean wasBackgrounded = mBackgrounded;
        mBackgrounded = false;
        return wasBackgrounded;
    }

    /**
     * Records how the lock engaged in this process. Called by the two
     * engagement entry points: {@code MainActivity.pushLockOverStack()}
     * (shared by the snapshot-restore gate listener and the
     * background/screen-off return path in onResume) and HomePage's
     * initState (cold start after the splash).
     */
    public void noteLockEngaged(int mode) {
        mLockMode = mode;
    }

    public int getLockMode() {
        return mLockMode;
    }

    /**
     * Defers a notification-tap {@link Intent} while the lock screen is up.
     * The DB row backing the notification stays in AndroidNotificationRepo
     * until flush time — acceptable, dismissed notifications are cleaned by
     * NotificationDeleteReceiver independently.
     */
    public void stashPendingIntent(Intent intent) {
        mPendingIntents.add(intent);
    }

    /**
     * Delivers the pending list to the caller and clears it atomically (the
     * caller then routes each intent through
     * {@code AppNotificationHandler.processNotification}). FIFO order is
     * preserved so multiple notification taps replay in tap order.
     */
    public List<Intent> drainPendingIntents() {
        if (mPendingIntents.isEmpty()) {
            return Collections.emptyList();
        }
        List<Intent> drained = new ArrayList<>(mPendingIntents);
        mPendingIntents.clear();
        return drained;
    }

    /**
     * Drains and processes every stashed notification intent through the
     * given processor. Callers flush as soon as the session is known unlocked
     * WITHOUT a LockPage present — the device-unlock grace skips engagement
     * after the intents were already stashed (MainActivity.onCreate runs
     * before any engagement decision), and LockPage.unlock never runs on
     * that path (reviewer P1-1: the tapped notification would be silently
     * swallowed).
     */
    public void flushPendingIntents(PendingIntentProcessor processor) {
        List<Intent> intents = drainPendingIntents();
        for (Intent intent : intents) {
            processor.processNotification(intent);
        }
    }
}
