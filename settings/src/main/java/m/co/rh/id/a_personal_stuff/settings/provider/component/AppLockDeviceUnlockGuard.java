package m.co.rh.id.a_personal_stuff.settings.provider.component;

import android.os.Build;
import android.security.keystore.UserNotAuthenticatedException;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;

import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.UnrecoverableKeyException;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * Answers "does the OS currently trust this device?" for the app lock's
 * double-prompt skip (issue #30): after the user unlocks the phone, OPENING
 * the app should not ask for the same credential again.
 * <p>
 * Mechanism: one AES key in the Android Keystore bound to device
 * authentication with a validity window. Probing it with a
 * {@link Cipher#init(int, java.security.Key)} asks the OS whether a device
 * auth token (lockscreen PIN/pattern/password, biometric — or the app's own
 * BiometricPrompt, which produces the same token) still authorizes the key.
 * The OS tracks those tokens itself, so the answer survives process death —
 * which is exactly the cold-start case a broadcast listener (screen on/off,
 * USER_PRESENT) could never cover, and USER_PRESENT does not even imply an
 * authenticated unlock (swipe-only lockscreens, trust agents).
 * <p>
 * VERIFIED OS SEMANTICS (API 36 emulator, confirmed live): the token stays
 * valid for as long as the device REMAINS unlocked — the timeout restarts on
 * each lock→unlock cycle rather than counting from the credential entry
 * while the device stays up. The effective model is therefore "the app
 * trusts the device for as long as the OS does" (the Aegis-style device-lock
 * model), NOT "unlocked within the last N seconds" — no public API exposes
 * the unlock timestamp. Also observed live: while the device is in the
 * unlocked (strong-auth satisfied) state, the probe can succeed even with no
 * credential enrolled at all.
 * <p>
 * SCOPE: this guard is consulted by ALL engagement entry points
 * (HomePage.initState for the cold start after the splash, the
 * snapshot-restore gate listener in MainActivity, AND the
 * background/screen-off return path in MainActivity.onResume) — under the
 * screen-off re-lock model every engagement consults the device-trust grace,
 * so returning to the app right after unlocking the phone never asks for the
 * same credential twice (issue #30 rework; the old "timing modes deliberately
 * do not consult it" caveat is gone together with the timing modes).
 * <p>
 * Failure policy is fail-closed: any Keystore surprise — including the
 * credential re-enrollment invalidation that wipes auth-bound keys — answers
 * "not trusted" so the lock engages normally. The key is recreated on the
 * next probe after an invalidation. The deliberate fail-open case: someone
 * holding a phone the OS currently trusts (unlocked) passes without a
 * prompt — the same trade-off Aegis and similar apps make.
 * <p>
 * Internal implementation detail of {@link AppLockManager} (its
 * {@link AppLockManager.DeviceUnlockGuard} default): deliberately
 * package-private — consumers depend on the manager and the interface, not
 * this class.
 */
class AppLockDeviceUnlockGuard implements AppLockManager.DeviceUnlockGuard {

    /**
     * Requested grace for the device-unlock skip. SEMANTICS DIVERGE BY API
     * LEVEL (verified live on 36): on API 30+ the auth token stays valid for
     * as long as the device remains unlocked — the timeout restarts per
     * lock→unlock cycle — so this behaves as "trusted while the OS trusts
     * the device", not as a countdown from the unlock; on API 23-29 the
     * pre-R Keystore branch below is a true 60-second validity window from
     * the last credential verification.
     */
    static final int GRACE_SECONDS = 60;

    private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String KEY_ALIAS = "app_lock_device_unlock_guard";
    private static final String CIPHER_TRANSFORMATION =
            KeyProperties.KEY_ALGORITHM_AES + "/"
                    + KeyProperties.BLOCK_MODE_GCM + "/"
                    + KeyProperties.ENCRYPTION_PADDING_NONE;

    @Override
    public boolean isDeviceRecentlyUnlocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // the app lock itself is unavailable below 23 anyway
            return false;
        }
        try {
            SecretKey key = loadOrCreateKey();
            // init does NOT consume the window: validity-duration keys stay
            // authorized for the whole window regardless of how often used
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            return true;
        } catch (UserNotAuthenticatedException e) {
            // the grace window expired (or never armed since the last boot /
            // credential change): the lock must prompt
            return false;
        } catch (KeyPermanentlyInvalidatedException e) {
            // secure-lockscreen enrollment changed — auth-bound keys are
            // wiped by the OS. Recreate for next time, fail closed now.
            deleteKey();
            return false;
        } catch (UnrecoverableKeyException e) {
            deleteKey();
            return false;
        } catch (Throwable t) {
            // any other keystore failure: prompt normally
            return false;
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private SecretKey loadOrCreateKey() throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
        keyStore.load(null);
        SecretKey existing = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        if (existing != null) {
            return existing;
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER);
        KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(128);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // lockscreen credential or strong (Class 3) biometric — Keystore
            // auth-bound keys only ever accept strong biometrics, and any
            // secure screen unlock arms the grace window
            spec.setUserAuthenticationParameters(GRACE_SECONDS,
                    KeyProperties.AUTH_DEVICE_CREDENTIAL
                            | KeyProperties.AUTH_BIOMETRIC_STRONG);
        } else {
            // pre-30 there are no auth flags: validity-duration keys are
            // armed by secure screen unlock (GateKeeper auth token)
            spec.setUserAuthenticationValidityDurationSeconds(GRACE_SECONDS);
        }
        generator.init(spec.build());
        return generator.generateKey();
    }

    private void deleteKey() {
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS);
            }
        } catch (Throwable ignored) {
            // best effort: a stale key is recreated/replaced on a later probe
        }
    }
}
