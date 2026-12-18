package m.co.rh.id.a_personal_stuff.settings.ui.component;

import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.Toast;

import androidx.fragment.app.FragmentActivity;

import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.settings.R;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockAuth;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

/**
 * Security section of the settings page: the biometric app-lock toggle.
 * Both directions (enabling AND disabling) are auth-gated — the user must
 * prove their identity with the system biometric/credential prompt before
 * the setting is written, so nobody can silently turn an established lock
 * off (nor on).
 */
public class SecurityMenuSV extends StatefulView<Activity> implements RequireComponent<Provider>,
        CompoundButton.OnCheckedChangeListener {

    private transient Provider mSvProvider;
    private transient SettingsSharedPreferences mSettingsSharedPreferences;
    private transient AppLockAuth mAppLockAuth;
    private transient Activity mActivity;
    private transient View mView;

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mSettingsSharedPreferences = mSvProvider.get(SettingsSharedPreferences.class);
        mAppLockAuth = mSvProvider.get(AppLockAuth.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        mActivity = activity;
        View view = activity.getLayoutInflater().inflate(R.layout.menu_security, container, false);
        mView = view;
        CompoundButton switchAppLock = view.findViewById(R.id.switch_app_lock);
        // apply current values before attaching the listeners so initialization
        // does not write back to the shared preferences (ThemeMenuSV recipe)
        switchAppLock.setChecked(mSettingsSharedPreferences.isAppLockEnabled());
        switchAppLock.setOnCheckedChangeListener(this);
        return view;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mActivity = null;
        mView = null;
        if (mAppLockAuth != null) {
            // the system prompt must never outlive the lock surface: a
            // dispose-time cancel, a no-op when nothing is presenting
            mAppLockAuth.cancel();
        }
        mAppLockAuth = null;
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    /**
     * Re-applies the current pref values onto the views ACTUALLY attached
     * right now: {@link #mView} is re-pointed by a mid-prompt rebuild, so
     * syncing through it lands on the live views instead of the detached
     * ones the callbacks captured.
     */
    private void syncViewsToPrefs() {
        View view = mView;
        if (view == null) {
            return;
        }
        CompoundButton currentSwitch = view.findViewById(R.id.switch_app_lock);
        boolean enabled = mSettingsSharedPreferences.isAppLockEnabled();
        // setChecked re-enters onCheckedChanged; the pref-equality guard
        // there treats it as a no-op
        currentSwitch.setChecked(enabled);
    }

    @Override
    public void onCheckedChanged(CompoundButton compoundButton, boolean isChecked) {
        // re-entrancy guard: reverting the checkbox below (and only that
        // programmatic set) re-enters here with the value the preference
        // already holds — treat it as a no-op
        if (isChecked == mSettingsSharedPreferences.isAppLockEnabled()) {
            return;
        }
        if (mAppLockAuth.isPresenting()) {
            // a prompt is already answering the previous toggle; put the
            // checkbox back until that resolves
            compoundButton.setChecked(!isChecked);
            return;
        }
        Activity activity = mActivity;
        if (activity == null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || !AppLockAuth.isSupported(activity)) {
            // device cannot authenticate at all (pre-23, no screen lock, no
            // biometrics): never write the pref, restore the checkbox and
            // tell the user why (plain Toast — this module has no snackbar/
            // feedback widget precedent)
            compoundButton.setChecked(!isChecked);
            Toast.makeText(activity, R.string.settings_use_app_lock_unavailable,
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!(activity instanceof FragmentActivity)) {
            // defensive: the prompt API needs FragmentActivity; MainActivity
            // (AppCompatActivity) always satisfies this
            compoundButton.setChecked(!isChecked);
            return;
        }
        CharSequence title = activity.getString(R.string.security_settings_auth_title);
        CharSequence subtitle = activity.getString(R.string.security_settings_auth_subtitle);
        // forcePresent: explicit user intent, recovers even from a silently
        // wedged presentation (a-medic-log AppLockAuthHandler pattern)
        mAppLockAuth.forcePresent((FragmentActivity) activity, title, subtitle,
                new AppLockAuth.Callback() {
                    @Override
                    public void onAuthSuccess() {
                        // the ONLY place the pref is written, for both
                        // directions: the identity check is what gates the
                        // change, not the direction of the change
                        mSettingsSharedPreferences.setAppLockEnabled(isChecked);
                        // sync the CURRENT views: a uiMode rebuild during
                        // the prompt replaced them, and they were built
                        // from the pre-prompt pref values (reviewer P2-5)
                        syncViewsToPrefs();
                    }

                    @Override
                    public void onAuthError(int errorCode) {
                        // user cancelled, lockout, timeout ...: nothing was
                        // written, restore the checkbox silently — the system
                        // prompt already surfaced the reason
                        compoundButton.setChecked(!isChecked);
                    }

                    @Override
                    public void onAuthUnavailable() {
                        compoundButton.setChecked(!isChecked);
                        Activity attached = mActivity;
                        if (attached != null) {
                            Toast.makeText(attached,
                                    R.string.settings_use_app_lock_unavailable,
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }
}
