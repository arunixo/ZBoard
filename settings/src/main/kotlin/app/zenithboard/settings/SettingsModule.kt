package app.zenithboard.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.di.DefaultDispatcher
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.privacy.NetworkPolicy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {

    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
        context.preferencesDataStoreFile("zenith_settings")
    }
}

/** Process-wide coroutines: one application-lifetime scope and the two dispatchers in use. */
@Module
@InstallIn(SingletonComponent::class)
object ConcurrencyModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @DefaultDispatcher default: CoroutineDispatcher,
    ): CoroutineScope =
        CoroutineScope(SupervisorJob() + default)

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

/**
 * A policy bound to one settings snapshot. Decisions are made inside suspend functions
 * that read the repository first, so every decision reflects what the user has just
 * changed without any listener plumbing.
 */
fun UserSettings.toNetworkPolicy(): NetworkPolicy = NetworkPolicy(
    localOnly = { localOnly },
    cloudAllowedInIncognito = { cloudInIncognito },
)
