package app.zboard.voice.di

import android.content.Context
import app.zboard.core.di.IoDispatcher
import app.zboard.core.translate.LocalTranslationEngine
import app.zboard.core.translate.TranslationEngine
import app.zboard.settings.HttpClientProvider
import app.zboard.settings.SettingsRepository
import app.zboard.voice.ApiTranslationEngine
import app.zboard.voice.ApiWritingEngine
import app.zboard.voice.AudioCapture
import app.zboard.voice.CloudSpeech
import app.zboard.voice.CloudSpeechEngine
import app.zboard.voice.CloudTranslate
import app.zboard.voice.LocalTranslate
import app.zboard.voice.OnDeviceSpeech
import app.zboard.voice.SpeechEngine
import app.zboard.voice.SystemSpeechEngine
import app.zboard.voice.VoiceRecorder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

/** Wires the two speech engines and the two translation engines behind their qualifiers. */
@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {

    @Provides
    @Singleton
    fun provideRecorder(
        @ApplicationContext context: Context,
    ): VoiceRecorder = AudioCapture(context)

    @Provides
    @Singleton
    @OnDeviceSpeech
    fun provideOnDeviceEngine(
        @ApplicationContext context: Context,
    ): SpeechEngine = SystemSpeechEngine(context, preferOffline = true)

    @Provides
    @Singleton
    @CloudSpeech
    fun provideCloudEngine(
        http: HttpClientProvider,
        settings: SettingsRepository,
        recorder: VoiceRecorder,
        @IoDispatcher io: CoroutineDispatcher,
    ): SpeechEngine = CloudSpeechEngine(http, settings, recorder, io)

    @Provides
    @Singleton
    @LocalTranslate
    fun provideLocalTranslator(): TranslationEngine = LocalTranslationEngine()

    @Provides
    @Singleton
    @CloudTranslate
    fun provideCloudTranslator(
        http: HttpClientProvider,
        settings: SettingsRepository,
        @IoDispatcher io: CoroutineDispatcher,
    ): TranslationEngine = ApiTranslationEngine(http, settings, io)

    /** The AI writing tools share the chat endpoint and the translation key. */
    @Provides
    @Singleton
    fun provideWritingEngine(
        http: HttpClientProvider,
        settings: SettingsRepository,
        @IoDispatcher io: CoroutineDispatcher,
    ): ApiWritingEngine = ApiWritingEngine(http, settings, io)
}
