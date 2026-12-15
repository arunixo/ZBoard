package app.zenithboard.ime

import app.zenithboard.core.command.CommandRegistry
import app.zenithboard.core.command.HackerModeController
import app.zenithboard.core.privacy.PrivacyStateFlow
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * The input method's own singletons: the palette's command catalogue, the Hacker Mode
 * controller that owns the layout-mode state machine, and the live privacy decision for
 * the bound field. One of each for the whole process; the per-field controller reads
 * them, it never owns them.
 */
@Module
@InstallIn(SingletonComponent::class)
object ImeModule {
    @Provides
    @Singleton
    fun commandRegistry(): CommandRegistry = CommandRegistry()

    @Provides
    @Singleton
    fun hackerModeController(registry: CommandRegistry): HackerModeController = HackerModeController(registry)

    @Provides
    @Singleton
    fun privacyStateFlow(): PrivacyStateFlow = PrivacyStateFlow()
}
