package app.zenithboard.voice

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ApiTranslationEngineTest {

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
    fun sendsTheKeyAndParsesTheReply() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)
        http.response = """{"choices":[{"message":{"content":"  hello there  "}}]}"""

        val result = ApiTranslationEngine(http, repo, Dispatchers.IO).translate("some text", "bn", "en", false)

        assertEquals("hello there", result!!.translated)
        assertFalse(result.usedLocal)
        val sent = http.requests.single()
        assertEquals("Bearer k1", sent.header("Authorization"))
        assertTrue(http.bodyOf(sent).contains("\"model\""))
        assertTrue(http.bodyOf(sent).contains("some text"))
    }

    @Test
    fun refusesWithoutAKey() = runTest {
        val repo = testRepository(folder.newFolder())
        val http = CannedHttp(repo)

        assertNull(ApiTranslationEngine(http, repo, Dispatchers.IO).translate("text", "bn", "en", false))
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun anIncognitoFieldIsRefusedByThePolicy() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)

        assertNull(ApiTranslationEngine(http, repo, Dispatchers.IO).translate("text", "bn", "en", fieldIncognito = true))
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun identicalLanguagesShortCircuitBeforeAnyRequest() = runTest {
        val repo = testRepository(folder.newFolder())
        repo.setApiKey(ApiKeyKind.TRANSLATION, "k1")
        val http = CannedHttp(repo)

        assertNull(ApiTranslationEngine(http, repo, Dispatchers.IO).translate("text", "en", "en", false))
        assertTrue(http.requests.isEmpty())
    }
}
