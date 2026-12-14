package app.zenithboard.settings

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Connects the interfaces the rest of the app asks for to their only implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsBindingModule {

    /** API keys are sealed with the Android Keystore; there is no plaintext fallback. */
    @Binds
    @Singleton
    abstract fun bindSecretCipher(implementation: KeystoreSecretCipher): SecretCipher

    /** Every cloud call in the app is handed out by the proxy-aware, policy-checked provider. */
    @Binds
    @Singleton
    abstract fun bindHttpClientProvider(implementation: ProxyTunnel): HttpClientProvider
}
