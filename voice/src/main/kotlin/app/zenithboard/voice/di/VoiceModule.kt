package app.zenithboard.voice.di

import android.content.Context
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.translate.LocalTranslationEngine
import app.zenithboard.core.translate.TranslationEngine
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.voice.ApiTranslationEngine
import app.zenithboard.voice.ApiWritingEngine
import app.zenithboard.voice.AudioCapture
import app.zenithboard.voice.CloudSpeech
import app.zenithboard.voice.CloudSpeechEngine
import app.zenithboard.voice.CloudTranslate
import app.zenithboard.voice.LocalTranslate
import app.zenithboard.voice.OnDeviceSpeech
import app.zenithboard.voice.SpeechEngine
import app.zenithboard.voice.SystemSpeechEngine
import app.zenithboard.voice.VoiceRecorder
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
