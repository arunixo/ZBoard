package app.zenithboard.engine.di

import android.content.Context
import app.zenithboard.core.di.DefaultDispatcher
import app.zenithboard.core.predict.NeuralBackend
import app.zenithboard.core.predict.NeuralLanguageModel
import app.zenithboard.core.predict.NgramModel
import app.zenithboard.core.predict.PredictionEngine
import app.zenithboard.core.predict.TrieDictionary
import app.zenithboard.engine.AssetDictionarySource
import app.zenithboard.engine.DictionarySource
import app.zenithboard.engine.PredictiveEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

/**
 * Dependency graph of the predictive engine.
 *
 * Everything here is process-scoped: the dictionary is loaded once and the session model
 * lives as long as the process, which is safe because it is memory-only and wiped on
 * every field switch.
 */
@Module
@InstallIn(SingletonComponent::class)
object EngineModule {

    @Provides
    @Singleton
    fun provideTrieDictionary(): TrieDictionary = TrieDictionary()

    @Provides
    @Singleton
    fun provideNgramModel(): NgramModel = NgramModel.withDefaultSeeds()

    @Provides
    @Singleton
    fun providePredictionEngine(dictionary: TrieDictionary, ngrams: NgramModel): PredictionEngine =
        // The neural slot stays a stub until an on-device runtime is wired in; the engine
        // already handles its absence by falling back to the n-gram table.
        PredictionEngine(dictionary, ngrams, NeuralLanguageModel(NoNeuralBackend))

    @Provides
    @Singleton
    fun provideDictionarySource(
        @ApplicationContext context: Context,
    ): DictionarySource =
        AssetDictionarySource(context.assets, BUNDLED_DICTIONARY)

    @Provides
    @Singleton
    fun providePredictiveEngine(
        core: PredictionEngine,
        dictionary: TrieDictionary,
        source: DictionarySource,
        @DefaultDispatcher dispatcher: CoroutineDispatcher,
    ): PredictiveEngine = PredictiveEngine(core, dictionary, source, dispatcher)

    const val BUNDLED_DICTIONARY = "dictionaries/en.txt"
}

/** Backend used until a neural runtime is attached: never ready, never consulted. */
private object NoNeuralBackend : NeuralBackend {
    override val isReady = false
    override fun propose(context: List<String>, limit: Int): List<String> = emptyList()
    override fun score(context: List<String>, candidates: List<String>): DoubleArray = DoubleArray(0)
}
