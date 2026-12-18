package m.co.rh.id.a_personal_stuff.settings.provider;

import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockAuth;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

public class SettingsProviderModule implements ProviderModule {
    @Override
    public void provides(ProviderRegistry providerRegistry, Provider provider) {
        providerRegistry.registerAsync(SettingsSharedPreferences.class, () -> new SettingsSharedPreferences(provider));
        // singleton owner of the app-lock prompt lifecycle (generation
        // guards, presenting flag): needs the provider for the main Handler,
        // so everything in the app resolves it through the provider instead
        // of new'ing it at the call sites (SecurityMenuSV, LockPage).
        // registerLazy: constructed on first use (Security menu / LockPage),
        // not eagerly on the main thread during provider build
        providerRegistry.registerLazy(AppLockAuth.class, () -> new AppLockAuth(provider));
        // lock state keeper: depends on the async SettingsSharedPreferences
        // registration above, resolved lazily post-build by NavigatorProvider
        // (initial-route pick) and MainActivity (gate) — the constructor's
        // provider.get() on the async registration simply blocks until the
        // factory completes
        providerRegistry.registerLazy(AppLockManager.class, () -> new AppLockManager(provider));
    }
}
