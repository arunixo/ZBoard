package app.zenithboard.voice

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SecretCipher
import app.zenithboard.settings.SecretStore
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.toNetworkPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ApiWritingEngineTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Serves a canned body and records every request; the policy runs for real. */
    private class CannedHttp(private val settings: SettingsRepository) : HttpClientProvider {
        var requests: List<Request> = emptyList()
        var response: String = ""
        var status: Int = 200

        override suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision {
            val current = settings.current()
            return current.toNetworkPolicy()
                .decide(purpose, fieldIncognito, credentialPresent = !current.translationApiKey.isNullOrBlank())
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

    private fun testRepository(folder: File): SettingsRepository {
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { File(folder, "test.preferences_pb") },
        )
        val cipher =
            object : SecretCipher {
                override fun encrypt(plain: ByteArray): ByteArray = plain
                override fun decrypt(cipherText: ByteArray): ByteArray = cipherText
            }
        return SettingsRepository(store, SecretStore(cipher, Dispatchers.IO), Dispatchers.IO)
    }

    @Test
    fun sendsTheSelectionAndParsesTheReply() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)
        http.response = """{"choices":[{"message":{"content":"  fixed text  "}}]}"""

        val outcome = ApiWritingEngine(http, repo, Dispatchers.IO).rewrite("bad text", AiWritingAction.FIX, false)

        assertEquals(ApiWritingEngine.Outcome.Done("fixed text"), outcome)
        val sent = http.requests.single()
        assertEquals("Bearer k1", sent.header("Authorization"))
        val body = http.bodyOf(sent)
        assertTrue(body.contains("\"model\""))
        assertTrue(body.contains("bad text"))
        assertTrue(body.contains("grammar"))
        assertFalse(body.contains("voice"))
    }

    @Test
    fun refusesWithoutAKey() = runTest {
        val repo = testRepository(folder.newFolder())
        val http = CannedHttp(repo)

        val outcome = ApiWritingEngine(http, repo, Dispatchers.IO).rewrite("text", AiWritingAction.REWRITE, false)

        assertEquals(ApiWritingEngine.Outcome.NoKey, outcome)
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun anIncognitoFieldIsRefusedByThePolicy() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)

        val outcome = ApiWritingEngine(http, repo, Dispatchers.IO).rewrite("text", AiWritingAction.FORMAL, fieldIncognito = true)

        assertEquals(ApiWritingEngine.Outcome.Blocked, outcome)
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)
        http.status = 500
        http.response = "boom"

        val outcome = ApiWritingEngine(http, repo, Dispatchers.IO).rewrite("text", AiWritingAction.CASUAL, false)

        assertEquals(ApiWritingEngine.Outcome.Failed, outcome)
    }

    @Test
    fun anUnparseableBodyIsAFailure() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)
        http.response = "not json at all"

        val outcome = ApiWritingEngine(http, repo, Dispatchers.IO).rewrite("text", AiWritingAction.REWRITE, false)

        assertEquals(ApiWritingEngine.Outcome.Failed, outcome)
    }
}
