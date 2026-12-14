package app.zenithboard.voice

import javax.inject.Qualifier

/** The engine that runs on the device's own speech service. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class OnDeviceSpeech

/** The engine that uploads the recording to the user's chosen transcription endpoint. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class CloudSpeech

/** The offline translation engine: the built-in phrase table, no network. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class LocalTranslate

/** The cloud translation engine: the user's own key and endpoint. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class CloudTranslate
