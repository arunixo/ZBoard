package app.zenithboard.ime

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** The two ports [KeyboardController] talks to, bound to the engine-backed implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ControllerModule {
    @Binds
    @Singleton
    abstract fun bindSuggestionSource(implementation: EngineSuggestions): SuggestionSource

    @Binds
    @Singleton
    abstract fun bindGlideDecoder(implementation: DictionaryGlideDecoder): GlideDecoder
}
