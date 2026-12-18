package m.co.rh.id.a_personal_stuff.app;

import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import co.rh.id.lib.concurrent_utils.concurrent.executor.WeightedThreadPool;
import m.co.rh.id.a_personal_stuff.base.test.NoOpLogger;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * State-machine tests for the biometric app lock keeper
 * {@link AppLockManager} (issue #30), running against a REAL
 * SettingsSharedPreferences through an inline test ProviderModule (the
 * BackupIntegrationTest pattern — no mocks). The BiometricPrompt UI itself is
 * deliberately NOT covered here: CI emulators carry no enrolled credentials,
 * so the prompt path can only be verified manually.
 * <p>
 * Model under test (screen-off re-lock): the lock engages at process start
 * and re-locks ONLY via {@link AppLockManager#markLocked()} (the
 * application-scope ACTION_SCREEN_OFF receiver contract) or via process
 * death (the unlocked flag is in-memory and never persisted). Backgrounding
 * without a screen-off never re-locks —
 * {@link AppLockManager#consumeBackgroundedReturn()} only tells the caller a
 * return happened; the LOCK DECISION is made via
 * {@link AppLockManager#shouldEngageLock()}, which consults the injectable
 * device-unlock grace on every entry point.
 */
@RunWith(AndroidJUnit4.class)
public class AppLockManagerTest {

    private Context mContext;
    private Provider mProvider;
    private SettingsSharedPreferences mSettings;
    private ExecutorService mExecutorService;
    private final FakeUnlockGuard mUnlockGuard = new FakeUnlockGuard();

    @Before
    public void setUp() throws Exception {
        mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mProvider = Provider.createProvider(mContext, new TestAppLockProviderModule());
        mExecutorService = mProvider.get(ExecutorService.class);
        mSettings = mProvider.get(SettingsSharedPreferences.class);
        // prefs files persist across test methods in one instrumentation
        // process: force the default state so every test starts clean
        mSettings.setAppLockEnabled(SettingsSharedPreferences.DEFAULT_APP_LOCK_ENABLED);
        awaitPrefWrites();
    }

    @After
    public void tearDown() {
        if (mExecutorService != null) {
            try {
                mExecutorService.shutdownNow();
            } catch (Exception ignored) {
            }
        }
        if (mProvider != null) {
            mProvider.dispose();
        }
    }

    /**
     * Barrier: runs after every queued pref-write task on the same pool, so
     * when it returns the SharedPreferences file reflects all setters.
     */
    private void awaitPrefWrites() throws Exception {
        Future<?> barrier = mExecutorService.submit(() -> null);
        barrier.get(5, TimeUnit.SECONDS);
    }

    private AppLockManager createManager() {
        // reset the shared fake guard so test ordering cannot leak skip state
        mUnlockGuard.recentlyUnlocked = false;
        return new AppLockManager(mProvider, mUnlockGuard);
    }

    /**
     * Deterministic device-unlock oracle: the real implementation asks the
     * Android Keystore whether a device-auth token is within the grace
     * window, which an emulator test cannot control — the fake flips a flag.
     */
    private static class FakeUnlockGuard implements AppLockManager.DeviceUnlockGuard {
        boolean recentlyUnlocked;

        @Override
        public boolean isDeviceRecentlyUnlocked() {
            return recentlyUnlocked;
        }
    }

    // ---- base lock state machine ----

    @Test
    public void defaultPrefNeverLocks() {
        AppLockManager appLockManager = createManager();
        assertFalse(appLockManager.shouldLock());
        assertFalse(appLockManager.isLocked());
    }

    @Test
    public void enabledPrefFreshManagerLocks() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        assertTrue(createManager().shouldLock());
    }

    @Test
    public void markUnlockedDisengagesLock() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        assertTrue(appLockManager.isLocked());
        appLockManager.markUnlocked();
        assertFalse(appLockManager.isLocked());
        assertFalse(appLockManager.shouldLock());
    }

    @Test
    public void markLockedRelocksUnlockedManager() throws Exception {
        // the screen-off receiver contract: markLocked() is the ONLY runtime
        // call that re-locks a session the user already authenticated
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        assertTrue(appLockManager.isLocked());
        appLockManager.markUnlocked();
        assertFalse(appLockManager.isLocked());
        // screen turns off: the application-scope receiver fires markLocked
        appLockManager.markLocked();
        assertTrue(appLockManager.isLocked());
        assertTrue(appLockManager.shouldLock());
    }

    @Test
    public void markLockedIsHarmlessWhenFeatureDisabled() {
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        appLockManager.markLocked();
        // the gate consults the pref: a disabled lock never engages
        assertFalse(appLockManager.isLocked());
        assertFalse(appLockManager.shouldLock());
    }

    @Test
    public void unlockedFlagIsNotPersistedAcrossFreshManagers() throws Exception {
        // pins the process-death regression: a manager that authenticated
        // (markUnlocked) must not leak its unlocked state into a fresh
        // manager, because a new process starts with a new manager instance
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager authenticated = createManager();
        assertTrue(authenticated.isLocked());
        authenticated.markUnlocked();
        assertFalse(authenticated.isLocked());
        // "new process": fresh manager over the same enabled pref
        assertTrue(createManager().shouldLock());
    }

    @Test
    public void disabledPrefNeverLocksRegardlessOfState() {
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        assertFalse(appLockManager.shouldLock());
        assertFalse(appLockManager.isLocked());
    }

    @Test
    public void midSessionEnableKeepsCurrentSessionUnlocked() throws Exception {
        // the load-bearing skip(1) subscription: enabling the lock while the
        // app is running must not ambush the current session — it unlocks
        // THIS manager and only a fresh process re-locks
        AppLockManager appLockManager = createManager();
        assertFalse(appLockManager.isLocked());
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        // the mid-session enable marks the live session unlocked, even
        // though the manager itself never authenticated
        assertFalse(appLockManager.isLocked());
        assertFalse(appLockManager.shouldLock());
        // ...but the next process starts locked
        assertTrue(createManager().shouldLock());
    }

    // ---- background-return flag (consumeBackgroundedReturn) ----

    @Test
    public void consumeBackgroundedReturnIsFalseOnColdStart() {
        AppLockManager appLockManager = createManager();
        // fresh process, never backgrounded: the cold-start lock is owned by
        // the initial-route pick / restore gate, not by the resume path
        assertFalse(appLockManager.consumeBackgroundedReturn());
    }

    @Test
    public void consumeBackgroundedReturnIsOneShot() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        appLockManager.onBackgrounded();
        // first resume after the background return consumes the flag
        assertTrue(appLockManager.consumeBackgroundedReturn());
        // the flag is cleared once consumed: a second resume (the activity
        // can resume multiple times without a fresh backgrounding) must not
        // report another return
        assertFalse(appLockManager.consumeBackgroundedReturn());
    }

    @Test
    public void backgroundReturnNeverRelocksByItself() throws Exception {
        // the screen-off model: backgrounding WITHOUT a screen-off must not
        // re-lock, no matter how long the app stays away
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        appLockManager.onBackgrounded();
        assertTrue(appLockManager.consumeBackgroundedReturn());
        // the flag alone changes nothing about the lock state
        assertFalse(appLockManager.isLocked());
        assertFalse(appLockManager.shouldLock());
    }

    // ---- pending notification intents ----

    @Test
    public void pendingIntentsStashAndDrainInOrder() {
        AppLockManager appLockManager = createManager();
        Intent first = new Intent("m.co.rh.id.a_personal_stuff.TEST_LOCK_INTENT");
        first.putExtra("order", 1);
        Intent second = new Intent("m.co.rh.id.a_personal_stuff.TEST_LOCK_INTENT");
        second.putExtra("order", 2);

        appLockManager.stashPendingIntent(first);
        appLockManager.stashPendingIntent(second);

        // flush delivers both, FIFO tap order preserved
        List<Intent> drained = appLockManager.drainPendingIntents();
        assertEquals(2, drained.size());
        assertSame(first, drained.get(0));
        assertSame(second, drained.get(1));

        // the list is cleared by the flush: nothing is double-delivered
        assertTrue(appLockManager.drainPendingIntents().isEmpty());
    }

    @Test
    public void lockModeIsRemembered() {
        AppLockManager appLockManager = createManager();
        // default: overlay (the safer guess for a snapshot-restored page)
        assertEquals(AppLockManager.MODE_OVERLAY, appLockManager.getLockMode());
        appLockManager.noteLockEngaged(AppLockManager.MODE_INITIAL);
        assertEquals(AppLockManager.MODE_INITIAL, appLockManager.getLockMode());
        appLockManager.noteLockEngaged(AppLockManager.MODE_OVERLAY);
        assertEquals(AppLockManager.MODE_OVERLAY, appLockManager.getLockMode());
    }

    // ---- device-unlock grace (engagement decision via shouldEngageLock) ----

    @Test
    public void freshDeviceUnlockSkipsEngagementOnColdStart() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        // the OS just verified the device credential (user unlocked the
        // phone moments ago): the engagement decision is PURE (no side
        // effect) and must answer "do not engage"
        mUnlockGuard.recentlyUnlocked = true;
        assertFalse(appLockManager.shouldEngageLock());
        // the CALLER (HomePage.initState) marks the session unlocked on the
        // veto — the whole engage chain then stands down
        appLockManager.markUnlocked();
        assertFalse(appLockManager.isLocked());
        assertFalse(appLockManager.shouldLock());
    }

    @Test
    public void expiredOrMissingDeviceUnlockEngagesNormally() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        // guard answers "not recently unlocked" (fail-closed default)
        AppLockManager appLockManager = createManager();
        assertTrue(appLockManager.shouldEngageLock());
    }

    @Test
    public void trustedDeviceReturnVetoesEngagement() throws Exception {
        // the chosen device-trust model on the background-return path: a
        // screen-off re-lock is skipped when the OS still trusts the device
        // (returning right after unlocking the phone must not ask for the
        // same credential twice)
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        // screen off (receiver marks locked), then background return
        appLockManager.markLocked();
        appLockManager.onBackgrounded();
        assertTrue(appLockManager.consumeBackgroundedReturn());
        mUnlockGuard.recentlyUnlocked = true;
        // the resume path consults the grace and it vetoes: the caller then
        // marks the session unlocked (mirrors the restore-gate veto branch)
        assertFalse(appLockManager.shouldEngageLock());
        appLockManager.markUnlocked();
        assertFalse(appLockManager.isLocked());
    }

    @Test
    public void untrustedDeviceReturnEngages() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        // screen off (receiver marks locked), then background return with a
        // device the OS does NOT currently trust (grace expired / device
        // locked again): the resume path engages
        appLockManager.markLocked();
        appLockManager.onBackgrounded();
        assertTrue(appLockManager.consumeBackgroundedReturn());
        mUnlockGuard.recentlyUnlocked = false;
        assertTrue(appLockManager.shouldEngageLock());
        assertTrue(appLockManager.isLocked());
    }

    @Test
    public void disabledPrefNeverEngagesOnBackgroundReturn() throws Exception {
        AppLockManager appLockManager = createManager();
        appLockManager.markUnlocked();
        appLockManager.markLocked();
        appLockManager.onBackgrounded();
        assertTrue(appLockManager.consumeBackgroundedReturn());
        // engagement consults the pref first: a disabled lock never engages
        assertFalse(appLockManager.shouldEngageLock());
        assertFalse(appLockManager.isLocked());
    }

    @Test
    public void skipIsOneShotNextColdStartEngagesAgain() throws Exception {
        mSettings.setAppLockEnabled(true);
        awaitPrefWrites();
        AppLockManager appLockManager = createManager();
        mUnlockGuard.recentlyUnlocked = true;
        assertFalse(appLockManager.shouldEngageLock());
        // later in the session the guard flips (window expired): a NEW
        // manager (process death) engages again
        mUnlockGuard.recentlyUnlocked = false;
        assertTrue(createManager().shouldEngageLock());
    }

    /**
     * Inline module mirroring production wiring: the real settings store over
     * a fresh pool + no-op logger (BackupIntegrationTest pattern).
     */
    private static class TestAppLockProviderModule implements ProviderModule {
        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.register(ExecutorService.class, this::getExecutorService);
            providerRegistry.register(ILogger.class, NoOpLogger::new);
            // async registration like SettingsProviderModule so the test
            // exercises the same resolution path production uses
            providerRegistry.registerAsync(SettingsSharedPreferences.class,
                    () -> new SettingsSharedPreferences(provider));
        }

        private ExecutorService getExecutorService() {
            // thread pool to be used throughout this app lifecycle
            WeightedThreadPool weightedThreadPool = new WeightedThreadPool();
            weightedThreadPool.setMaxWeight(5);
            return weightedThreadPool;
        }
    }
}
