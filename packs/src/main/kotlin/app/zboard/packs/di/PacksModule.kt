package app.zboard.packs.di

import android.content.Context
import app.zboard.core.di.IoDispatcher
import app.zboard.packs.LanguagePackManager
import app.zboard.settings.HttpClientProvider
import app.zboard.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import javax.inject.Singleton

/** Builds the pack manager against the app's private storage. */
@Module
@InstallIn(SingletonComponent::class)
object PacksModule {

    @Provides
    @Singleton
    fun provideLanguagePackManager(
        http: HttpClientProvider,
        settings: SettingsRepository,
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): LanguagePackManager = LanguagePackManager(http, settings, File(context.filesDir, "packs"), io)
}
