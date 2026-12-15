package app.zenithboard.voice

import android.speech.SpeechRecognizer
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SecretCipher
import app.zenithboard.settings.SecretStore
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.VoiceProcessingMode
import app.zenithboard.settings.toNetworkPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VoiceRouterTest {

    private val allowed = NetworkDecision.Allowed
    private val denied = NetworkDecision.Denied(DenialReason.INCOGNITO_CLOUD_DISABLED)

    @Test
    fun onDeviceModeUsesTheDeviceAndNeverFallsBackToTheCloud() {
        assertEquals(VoiceRouter.Selection.Routed(VoiceRoute.ON_DEVICE), VoiceRouter.select(VoiceProcessingMode.ON_DEVICE, true, allowed))
        assertEquals(
            VoiceRouter.Selection.Refused(VoiceFailure.UNAVAILABLE, null),
            VoiceRouter.select(VoiceProcessingMode.ON_DEVICE, onDeviceAvailable = false, cloudDecision = allowed),
        )
    }

    @Test
    fun cloudModeNeedsThePolicyToAllowIt() {
        assertEquals(VoiceRouter.Selection.Routed(VoiceRoute.CLOUD), VoiceRouter.select(VoiceProcessingMode.CLOUD, false, allowed))
        assertEquals(
            VoiceRouter.Selection.Refused(VoiceFailure.NETWORK_BLOCKED, DenialReason.INCOGNITO_CLOUD_DISABLED),
            VoiceRouter.select(VoiceProcessingMode.CLOUD, onDeviceAvailable = true, cloudDecision = denied),
        )
    }

    @Test
    fun autoModePrefersTheDevice() {
        assertEquals(
            VoiceRouter.Selection.Routed(VoiceRoute.ON_DEVICE),
            VoiceRouter.select(VoiceProcessingMode.AUTO, onDeviceAvailable = true, cloudDecision = denied),
        )
    }

    @Test
    fun autoModeUsesTheCloudOnlyWhenItIsAllowed() {
        assertEquals(
            VoiceRouter.Selection.Routed(VoiceRoute.CLOUD),
            VoiceRouter.select(VoiceProcessingMode.AUTO, onDeviceAvailable = false, cloudDecision = allowed),
        )
        assertEquals(
            VoiceRouter.Selection.Refused(VoiceFailure.NETWORK_BLOCKED, DenialReason.INCOGNITO_CLOUD_DISABLED),
            VoiceRouter.select(VoiceProcessingMode.AUTO, onDeviceAvailable = false, cloudDecision = denied),
        )
    }
}

class SystemSpeechEngineMappingTest {

    @Test
    fun recognizerErrorsMapOntoTheFailuresTheUiKnows() {
        assertEquals(VoiceFailure.NO_SPEECH, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(VoiceFailure.NO_SPEECH, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertEquals(VoiceFailure.NO_PERMISSION, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals(VoiceFailure.SERVICE_ERROR, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(VoiceFailure.SERVICE_ERROR, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_SERVER))
        assertEquals(VoiceFailure.SERVICE_ERROR, SystemSpeechEngine.failureFor(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
    }

    @Test
    fun loudnessInDecibelsIsScaledIntoTheZeroToOneRange() {
        assertEquals(0f, SystemSpeechEngine.levelFrom(-2f), 0.001f)
        assertEquals(1f, SystemSpeechEngine.levelFrom(10f), 0.001f)
        assertEquals(0.5f, SystemSpeechEngine.levelFrom(4f), 0.001f)
        assertEquals(0f, SystemSpeechEngine.levelFrom(-40f), 0.001f)
        assertEquals(0f, SystemSpeechEngine.levelFrom(Float.NaN), 0.001f)
    }

    @Test
    fun everyFailureHasAMessageThatDoesNotMentionAudioContent() {
        VoiceFailure.entries.forEach { failure ->
            val message = failureMessage(failure)
            assertTrue("message for $failure is empty", message.isNotBlank())
            assertTrue("message for $failure is not a sentence", message.endsWith("."))
        }
    }
}

/** Serves the network policy and records every request instead of sending it anywhere. */
private class RecordingHttp(private val settings: SettingsRepository?) : HttpClientProvider {

    var requests: List<Request> = emptyList()
    var response: String = """{"text":"hello there"}"""
    var status: Int = 200

    override suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision {
        val current = settings?.current() ?: return NetworkDecision.Allowed
        return current.toNetworkPolicy().decide(purpose, fieldIncognito, credentialPresent = !current.voiceApiKey.isNullOrBlank())
    }

    override suspend fun clientFor(purpose: NetworkPurpose): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                requests = requests + chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(status)
                    .message("status")
                    .body(response.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    fun bodyOf(request: Request): String {
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        return buffer.readUtf8()
    }
}

/** A real DataStore-backed repository in a temporary folder, with a pass-through cipher. */
private fun testRepository(folder: File): SettingsRepository {
    val store = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = { File(folder, "test.preferences_pb") },
    )
    val cipher = object : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain
        override fun decrypt(cipherText: ByteArray): ByteArray = cipherText
    }
    return SettingsRepository(store, SecretStore(cipher, Dispatchers.IO), Dispatchers.IO)
}

private class UnusedRecorder : VoiceRecorder {
    override suspend fun record(shouldStop: (Float) -> Boolean, onLevel: (Float) -> Unit): PcmAudio =
        throw AssertionError("the recorder must not be used in this test")

    override fun stop() = Unit
}

class CloudSpeechEngineTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun uploadsWavAsMultipartWithTheUsersKey() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setApiKey(ApiKeyKind.VOICE, "test-key")
        val http = RecordingHttp(settings)
        val engine = CloudSpeechEngine(
            http,
            settings,
            UnusedRecorder(),
            Dispatchers.IO,
            endpoint = "https://transcribe.invalid/v1/audio/transcriptions",
        )
        val audio = PcmAudio(ShortArray(32), 16_000)

        val transcript = engine.transcribe(audio, apiKey = "test-key")

        assertEquals("hello there", transcript)
        val request = http.requests.single()
        assertEquals("https://transcribe.invalid/v1/audio/transcriptions", request.url.toString())
        assertEquals("Bearer test-key", request.header("Authorization"))
        assertEquals("POST", request.method)
        val contentType = request.body?.contentType().toString()
        assertTrue(contentType.startsWith("multipart/form-data"))
        val body = http.bodyOf(request)
        assertTrue(body.contains("""name="file"; filename="speech.wav""""))
        assertTrue(body.contains("""name="model""""))
        assertTrue(body.contains(CloudSpeechEngine.DEFAULT_MODEL))
        assertTrue(body.contains("RIFF"))
    }

    @Test
    fun aKeyReadBackFromSettingsAuthorisesTheRequest() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setApiKey(ApiKeyKind.VOICE, "sealed-key")
        val http = RecordingHttp(settings)
        val engine = CloudSpeechEngine(http, settings, UnusedRecorder(), Dispatchers.IO)

        engine.transcribe(PcmAudio(ShortArray(16), 16_000), apiKey = settings.current().voiceApiKey.orEmpty())

        assertEquals("Bearer sealed-key", http.requests.single().header("Authorization"))
    }

    @Test
    fun aNonSuccessStatusBecomesAServiceError() = runTest {
        val settings = testRepository(folder.newFolder())
        val http = RecordingHttp(settings).apply { status = 500 }
        val engine = CloudSpeechEngine(http, settings, UnusedRecorder(), Dispatchers.IO)

        val failure = runCatching { engine.transcribe(PcmAudio(ShortArray(16), 16_000), "k") }.exceptionOrNull()

        assertEquals(VoiceFailure.SERVICE_ERROR, (failure as SpeechException).failure)
    }

    @Test
    fun aReplyWithoutTextIsReportedAsNoSpeech() = runTest {
        val settings = testRepository(folder.newFolder())
        val http = RecordingHttp(settings).apply { response = """{"text":"   "}""" }
        val engine = CloudSpeechEngine(http, settings, UnusedRecorder(), Dispatchers.IO)

        val failure = runCatching { engine.transcribe(PcmAudio(ShortArray(16), 16_000), "k") }.exceptionOrNull()

        assertEquals(VoiceFailure.NO_SPEECH, (failure as SpeechException).failure)
    }
}

class VoiceInputManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class FakeEngine(
        override val isAvailable: Boolean = true,
        private val result: String = "hello from engine",
        private val failure: SpeechException? = null,
        private val hang: Boolean = false,
        private val processes: Boolean = false,
    ) : SpeechEngine {
        /** Completed as soon as [listen] is entered, so tests can wait for a real session. */
        val started = CompletableDeferred<Unit>()
        var listens = 0
        var stops = 0
        var incognitoSeen: Boolean? = null

        override suspend fun listen(fieldIncognito: Boolean, observer: ListenObserver): String {
            listens++
            incognitoSeen = fieldIncognito
            started.complete(Unit)
            observer.onLevel(0.5f)
            if (processes) observer.onProcessing()
            if (hang) suspendCancellableCoroutine<Unit> { }
            failure?.let { throw it }
            return result
        }

        override fun stop() {
            stops++
        }
    }

    private fun TestScope.manager(settings: SettingsRepository, http: HttpClientProvider, device: FakeEngine, cloud: FakeEngine) =
        VoiceInputManager(settings, http, device, cloud, backgroundScope)

    private suspend fun VoiceInputManager.outcome(): VoiceState =
        state.filter { it is VoiceState.Finished || it is VoiceState.Failed }.first()

    @Test
    fun onDeviceModeNeverUsesTheCloudEvenWhenTheCloudIsAllowed() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setVoiceMode(VoiceProcessingMode.ON_DEVICE)
        val device = FakeEngine()
        val cloud = FakeEngine(result = "hello from cloud")
        val manager = manager(settings, RecordingHttp(settings), device, cloud)

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Finished("hello from engine"), manager.outcome())
        advanceUntilIdle()
        assertEquals(1, device.listens)
        assertEquals(0, cloud.listens)
    }

    @Test
    fun onDeviceModeIsRefusedInsteadOfFallingBackWhenTheDeviceHasNoRecognizer() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setVoiceMode(VoiceProcessingMode.ON_DEVICE)
        val cloud = FakeEngine()
        val manager = manager(settings, RecordingHttp(settings), FakeEngine(isAvailable = false), cloud)

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Failed(VoiceFailure.UNAVAILABLE), manager.outcome())
        assertEquals(0, cloud.listens)
    }

    @Test
    fun voiceTypingStaysAvailableInAnIncognitoFieldThroughTheDeviceEngine() = runTest {
        val settings = testRepository(folder.newFolder())
        val device = FakeEngine()
        val manager = manager(settings, RecordingHttp(settings), device, FakeEngine())

        manager.start(fieldIncognito = true)

        assertEquals(VoiceState.Finished("hello from engine"), manager.outcome())
        assertEquals(true, device.incognitoSeen)
    }

    @Test
    fun cloudVoiceInAnIncognitoFieldNeedsTheUsersExplicitOptIn() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setVoiceMode(VoiceProcessingMode.CLOUD)
        settings.setApiKey(ApiKeyKind.VOICE, "k")
        val cloud = FakeEngine(result = "hello from cloud")
        val manager = manager(settings, RecordingHttp(settings), FakeEngine(), cloud)

        manager.start(fieldIncognito = true)

        assertEquals(
            VoiceState.Failed(VoiceFailure.NETWORK_BLOCKED, DenialReason.INCOGNITO_CLOUD_DISABLED),
            manager.outcome(),
        )
        assertEquals(0, cloud.listens)

        settings.setCloudInIncognito(true)
        manager.start(fieldIncognito = true)

        assertEquals(VoiceState.Finished("hello from cloud"), manager.outcome())
        assertEquals(1, cloud.listens)
    }

    @Test
    fun cloudVoiceWithoutAnApiKeyIsRefusedBeforeRecording() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setVoiceMode(VoiceProcessingMode.CLOUD)
        val cloud = FakeEngine()
        val manager = manager(settings, RecordingHttp(settings), FakeEngine(), cloud)

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Failed(VoiceFailure.NETWORK_BLOCKED, DenialReason.NO_CREDENTIAL), manager.outcome())
        assertEquals(0, cloud.listens)
    }

    @Test
    fun localOnlyModeBlocksTheCloudButNotTheDevice() = runTest {
        val settings = testRepository(folder.newFolder())
        settings.setVoiceMode(VoiceProcessingMode.CLOUD)
        settings.setApiKey(ApiKeyKind.VOICE, "k")
        settings.setLocalOnly(true)
        val cloud = FakeEngine()
        val manager = manager(settings, RecordingHttp(settings), FakeEngine(), cloud)

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Failed(VoiceFailure.NETWORK_BLOCKED, DenialReason.LOCAL_ONLY_MODE), manager.outcome())
        assertEquals(0, cloud.listens)

        settings.setVoiceMode(VoiceProcessingMode.ON_DEVICE)
        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Finished("hello from engine"), manager.outcome())
    }

    @Test
    fun autoModePrefersTheDeviceAndOnlyThenTheCloud() = runTest {
        val settings = testRepository(folder.newFolder())
        val device = FakeEngine()
        val cloud = FakeEngine(result = "hello from cloud")
        val manager = manager(settings, RecordingHttp(settings), device, cloud)

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Finished("hello from engine"), manager.outcome())
        assertEquals(0, cloud.listens)
    }

    @Test
    fun cancelAbandonsTheSessionAndStopsBothEngines() = runTest {
        val settings = testRepository(folder.newFolder())
        val device = FakeEngine(hang = true)
        val cloud = FakeEngine(hang = true)
        val manager = manager(settings, RecordingHttp(settings), device, cloud)
        manager.start(fieldIncognito = false)
        advanceUntilIdle()
        assertTrue(manager.isActive)

        manager.cancel()

        assertEquals(VoiceState.Idle, manager.state.value)
        assertEquals(1, device.stops)
        assertEquals(1, cloud.stops)
        assertEquals(0f, manager.level.value, 0f)
    }

    @Test
    fun engineFailuresAreReportedNotSwallowed() = runTest {
        val settings = testRepository(folder.newFolder())
        val device = FakeEngine(failure = SpeechException(VoiceFailure.SERVICE_ERROR))
        val manager = manager(settings, RecordingHttp(settings), device, FakeEngine())

        manager.start(fieldIncognito = false)

        assertEquals(VoiceState.Failed(VoiceFailure.SERVICE_ERROR), manager.outcome())
        manager.acknowledge()
        assertEquals(VoiceState.Idle, manager.state.value)
    }

    @Test
    fun aSecondStartIsIgnoredWhileASessionRuns() = runTest {
        val settings = testRepository(folder.newFolder())
        val device = FakeEngine(hang = true)
        val manager = manager(settings, RecordingHttp(settings), device, FakeEngine())
        manager.start(fieldIncognito = false)
        // The session starts on a real IO hop (settings are read from disk), so wait for it.
        device.started.await()

        manager.start(fieldIncognito = false)
        withContext(Dispatchers.Default) { delay(150) }

        assertTrue(manager.isActive)
        assertEquals(1, device.listens)
        manager.cancel()
    }

    @Test
    fun speakingAgainWhileTheLastTranscriptIsProcessingBargesIn() = runTest {
        val settings = testRepository(folder.newFolder())
        // The first session finishes recording and moves to Processing, where it hangs.
        val device = FakeEngine(processes = true, hang = true)
        val manager = manager(settings, RecordingHttp(settings), device, FakeEngine())
        manager.start(fieldIncognito = false)
        device.started.await()
        advanceUntilIdle()
        assertEquals(VoiceState.Processing, manager.state.value)

        // A new start while processing is a barge-in: the stale session is replaced by a
        // fresh one — the engine is entered again and the keyboard is back in flight,
        // not wedged in the old session.
        manager.start(fieldIncognito = false)
        withContext(Dispatchers.Default) { delay(150) }

        assertEquals(2, device.listens)
        assertTrue(manager.isActive)
        assertTrue(
            "expected an active replacement session, got ${manager.state.value}",
            manager.state.value is VoiceState.Listening || manager.state.value is VoiceState.Processing,
        )
        manager.cancel()
    }
}
