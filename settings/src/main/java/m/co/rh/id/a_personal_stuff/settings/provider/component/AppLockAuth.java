package m.co.rh.id.a_personal_stuff.settings.provider.component;

import android.content.Context;
import android.os.Build;
import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import java.util.concurrent.Executor;

import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Single owner of the app-lock biometric prompt lifecycle, registered as a
 * singleton in {@code SettingsProviderModule} and shared by its two consumers
 * (:app's LockPage and this module's SecurityMenuSV). View layers only request
 * a presentation ({@link #ensurePresented}) or retry through
 * {@link #forcePresent}; the presenting flag and the stale-callback
 * generations are owned here, never mutated by callers.
 * <p>
 * Concurrency model (ported from a-medic-log's AppLockAuthHandler, adapted to
 * this app's {@link Callback} vocabulary): every request bumps the
 * {@link #mPresentation} generation, the actual presentation is deferred one
 * main-loop turn (so a superseded request is discarded before it ever reaches
 * the system), and callbacks of superseded generations are silently dropped —
 * with the facade being a shared singleton, a late callback of one consumer
 * must never mutate the shared presenting state underneath another
 * consumer's prompt. {@link #forcePresent} is the wedge recovery: an explicit
 * user intent (Unlock button, security-menu changes) resets the presenting
 * flag unconditionally so a silently wedged presentation can never lock the
 * user out.
 * <p>
 * Device support model: the device must offer EITHER biometric+credential
 * (weak biometrics combined with the screen lock credential) OR the bare
 * credential. When only the credential is usable the prompt shows the system
 * screen-lock entry (PIN/pattern/password) instead of the biometric sheet —
 * that still authenticates the owner, which is all the app lock needs.
 * <p>
 * Class-level API note: androidx.biometric declares minSdk 23, so every
 * entry point is gated on {@code SDK_INT >= 23} (the manifest override
 * allows the library on 21-22 where it is simply never invoked).
 */
public class AppLockAuth {

    /**
     * Mirror of {@code BiometricPrompt.ERROR_LOCKOUT}: biometrics are
     * temporarily locked out (too many attempts) — restated here so callers
     * can branch on it without importing androidx.biometric (:app has no
     * biometric dependency; the types stay inside this module).
     */
    public static final int ERROR_LOCKOUT = 7;
    /**
     * Mirror of {@code BiometricPrompt.ERROR_LOCKOUT_PERMANENT}: hard
     * lockout, only a device credential unlock or waiting clears it.
     */
    public static final int ERROR_LOCKOUT_PERMANENT = 9;

    /**
     * Outcome callbacks of a presentation. Invoked on the main thread and
     * only for the current presentation generation — callbacks of superseded
     * presentations are discarded as stale by this class.
     */
    public interface Callback {
        /**
         * The user authenticated successfully (biometric or credential).
         */
        void onAuthSuccess();

        /**
         * The authentication attempt failed for an interactive/transient
         * reason (user cancel, lockout, timeout, ...). The caller stays
         * locked and may retry.
         *
         * @param errorCode a {@code BiometricPrompt.ERROR_*} constant
         */
        void onAuthError(int errorCode);

        /**
         * Authentication cannot even start on this device: no suitable
         * authenticator is available or nothing is enrolled. The caller
         * should present its no-auth fallback (device settings CTA).
         */
        void onAuthUnavailable();
    }

    private final ProviderValue<Handler> mHandler;
    /**
     * Generation token: every request and every cancel bumps it, callbacks
     * and deferred posts of superseded generations are discarded as stale
     */
    private int mPresentation;
    private BiometricPrompt mActivePrompt;
    /**
     * True while a prompt presentation is in flight. volatile because
     * provider construction may run on a background thread while reads
     * happen on the main thread
     */
    private volatile boolean mPresenting;

    public AppLockAuth(Provider provider) {
        mHandler = provider.lazyGet(Handler.class);
    }

    /**
     * @return true while a presentation is in flight (a prompt was requested
     * and has not resolved yet)
     */
    public boolean isPresenting() {
        return mPresenting;
    }

    /**
     * Requests the system authentication prompt on the calling activity,
     * unless a presentation is already in flight. The request is deferred
     * one main-loop turn so it can never race the cancel of a superseded
     * presentation, and results are delivered on the main thread through the
     * main executor.
     *
     * @param activity the hosting FragmentActivity (MainActivity in this app)
     * @param title    required prompt title
     * @param subtitle optional prompt subtitle, may be null
     * @param callback result receiver, never invoked after
     *                 {@link #cancel()} discards its generation
     */
    public void ensurePresented(@NonNull FragmentActivity activity,
                                @NonNull CharSequence title,
                                @Nullable CharSequence subtitle,
                                @NonNull Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            callback.onAuthUnavailable();
            return;
        }
        if (mPresenting) {
            return;
        }
        // availability pre-check (mirrors a-medic-log AppLockAuthHandler):
        // nothing to authenticate with → surface unavailable directly
        // instead of issuing a prompt that can only fail
        if (!isSupported(activity)) {
            callback.onAuthUnavailable();
            return;
        }
        final int presentation = ++mPresentation;
        mHandler.get().post(() -> {
            if (presentation != mPresentation) {
                // superseded by cancel() or a newer request while deferred
                return;
            }
            doPresent(activity, title, subtitle, callback, presentation);
        });
    }

    /**
     * Wedge recovery for explicit user intent (Unlock button, security-menu
     * changes): resets the presenting flag unconditionally and delegates to
     * {@link #ensurePresented} — a silently wedged presentation can never
     * leave the user without a way to retry.
     */
    public void forcePresent(@NonNull FragmentActivity activity,
                             @NonNull CharSequence title,
                             @Nullable CharSequence subtitle,
                             @NonNull Callback callback) {
        mPresenting = false;
        ensurePresented(activity, title, subtitle, callback);
    }

    /**
     * Tears the current presentation down: bumps the generation (callbacks of
     * the current or of a queued not-yet-started presentation are discarded
     * as stale) and cancels the system prompt when one is active. Callers
     * that own a lock surface use this so the system prompt never outlives
     * their lock surface.
     */
    public void cancel() {
        mPresentation++;
        BiometricPrompt activePrompt = mActivePrompt;
        if (activePrompt != null) {
            activePrompt.cancelAuthentication();
            mActivePrompt = null;
        }
        mPresenting = false;
    }

    private void doPresent(@NonNull FragmentActivity activity,
                           @NonNull CharSequence title,
                           @Nullable CharSequence subtitle,
                           @NonNull Callback callback,
                           int presentation) {
        if (mPresenting || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        BiometricManager biometricManager = BiometricManager.from(activity);
        int authenticators;
        if (biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
                        | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                == BiometricManager.BIOMETRIC_SUCCESS) {
            authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        } else {
            // fall back to credential-only; if even that is gone the prompt
            // errors with NONE_ENROLLED/NO_DEVICE_CREDENTIAL which the error
            // mapping below reports as unavailable
            authenticators = BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        }
        // NO negative button text: it is forbidden (IllegalArgumentException)
        // when the allowed authenticators include DEVICE_CREDENTIAL, because
        // the system UI supplies its own cancel affordance
        BiometricPrompt.PromptInfo.Builder promptBuilder =
                new BiometricPrompt.PromptInfo.Builder()
                        .setTitle(title)
                        .setSubtitle(subtitle)
                        .setAllowedAuthenticators(authenticators);
        Executor mainExecutor = ContextCompat.getMainExecutor(activity);
        BiometricPrompt biometricPrompt = new BiometricPrompt(activity,
                mainExecutor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(
                    @NonNull BiometricPrompt.AuthenticationResult result) {
                if (presentation != mPresentation) {
                    // stale callback of a superseded presentation
                    return;
                }
                mActivePrompt = null;
                mPresenting = false;
                callback.onAuthSuccess();
            }

            @Override
            public void onAuthenticationError(int errorCode,
                                              @NonNull CharSequence errString) {
                if (presentation != mPresentation) {
                    // stale callback of a superseded presentation
                    return;
                }
                mActivePrompt = null;
                mPresenting = false;
                handleAuthenticationError(errorCode, callback);
            }

            // onAuthenticationFailed is intentionally not forwarded: the
            // prompt stays up and retries internally on a mismatched
            // fingerprint/face
        });
        // fault isolation (a-medic-log AppLockAuthHandler pattern): biometric
        // versions have had verified silent no-op paths (state already saved,
        // activity gone, prompt already showing) that never call back — a
        // throwing authenticate must reset the presenting flag instead of
        // wedging it forever, with the no-auth fallback UI as the recovery
        try {
            mPresenting = true;
            mActivePrompt = biometricPrompt;
            biometricPrompt.authenticate(promptBuilder.build());
        } catch (Exception e) {
            mActivePrompt = null;
            mPresenting = false;
            callback.onAuthUnavailable();
        }
    }

    /**
     * Translates androidx.biometric error events into the module-neutral
     * {@link Callback}. Fail-closed split: everything that means "this
     * device cannot authenticate right now at all" maps to
     * {@link Callback#onAuthUnavailable()}; user-interaction outcomes
     * (cancel/lockout/timeout) map to {@link Callback#onAuthError(int)} so
     * the caller keeps its retry affordances.
     */
    private static void handleAuthenticationError(int errorCode, Callback callback) {
        switch (errorCode) {
            case BiometricPrompt.ERROR_HW_UNAVAILABLE:
            case BiometricPrompt.ERROR_HW_NOT_PRESENT:
            case BiometricPrompt.ERROR_NO_BIOMETRICS:
            case BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL:
            case BiometricPrompt.ERROR_NO_SPACE:
                callback.onAuthUnavailable();
                break;
            default:
                // ERROR_USER_CANCELED / ERROR_NEGATIVE_BUTTON /
                // ERROR_CANCELED / ERROR_LOCKOUT /
                // ERROR_LOCKOUT_PERMANENT / ERROR_TIMEOUT ...
                callback.onAuthError(errorCode);
                break;
        }
    }

    /**
     * @return true when this device can run an app-lock authentication at
     * all (API 23+ with biometric+credential or at least the screen-lock
     * credential usable).
     */
    public static boolean isSupported(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        BiometricManager biometricManager = BiometricManager.from(context);
        int combined = biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
                        | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        if (combined == BiometricManager.BIOMETRIC_SUCCESS) {
            return true;
        }
        // biometrics absent/unenrolled: credential-only still locks the app
        // behind the device screen lock
        return biometricManager.canAuthenticate(
                BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                == BiometricManager.BIOMETRIC_SUCCESS;
    }
}
