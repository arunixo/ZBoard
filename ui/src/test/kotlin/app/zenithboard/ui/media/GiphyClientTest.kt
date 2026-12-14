package app.zenithboard.ui.media

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.LocalOnlyInterceptor
import app.zenithboard.settings.SecretCipher
import app.zenithboard.settings.SecretStore
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.ui.icons.IconPacks
import app.zenithboard.ui.keyboard.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GiphyClientTest {

    @Test
    fun aPageIsReadFromTheDocumentedResponseShape() {
        val json = """
            {"data":[
              {"id":"1","title":"happy dance","images":{
                 "fixed_height":{"url":"https://media.example/200.gif","width":"200","height":"100"},
                 "preview_gif":{"url":"https://media.example/100.gif"}}},
              {"id":"2","title":"no images at all"},
              {"id":"3","title":"original only","images":{
                 "original":{"url":"https://media.example/orig.gif","width":"480","height":"270"}}}
            ],
            "pagination":{"total_count":60,"count":3,"offset":24},"meta":{"status":200,"msg":"OK"}}
        """.trimIndent()

        val page = GiphyClient.parsePage(json, offset = 24)

        assertEquals(listOf("1", "3"), page.items.map { it.id })
        val first = page.items[0]
        assertEquals("https://media.example/100.gif", first.previewUrl)
        assertEquals("https://media.example/200.gif", first.fullUrl)
        assertEquals(2f, first.aspectRatio, 0.001f)
        // Without a preview the full file is used, so the grid still has something to show.
        assertEquals("https://media.example/orig.gif", page.items[1].previewUrl)
        assertEquals(480, page.items[1].width)
        assertEquals(60, page.totalCount)
        assertEquals(24, page.offset)
        assertFalse(page.endReached)
        assertTrue(page.copy(totalCount = 26).endReached)
    }

    @Test
    fun theSearchUrlCarriesTheKeyAndTheTermAndNothingElseAboutTheUser() {
        val url = GiphyClient.searchUrl(MediaKind.STICKERS, "happy dance", "key-123", offset = 24, limit = 12)

        assertEquals("https", url.scheme)
        assertEquals("api.giphy.com", url.host)
        assertEquals("/v1/stickers/search", url.encodedPath)
        assertEquals(setOf("api_key", "q", "limit", "offset", "rating"), url.queryParameterNames)
        assertEquals("key-123", url.queryParameter("api_key"))
        assertEquals("happy dance", url.queryParameter("q"))
        assertEquals("24", url.queryParameter("offset"))
        assertEquals("g", url.queryParameter("rating"))
    }

    @Test
    fun withoutAKeyTheSearchIsRefusedBeforeAnyRequestIsBuilt() = runBlocking {
        val http = FakeHttp()
        val client = GiphyClient(http, repository(), Dispatchers.Unconfined)

        val failure = failureOf { client.search(MediaKind.GIF, "cat", fieldIncognito = false, offset = 0) }

        assertEquals(MediaFailure.NO_CREDENTIAL, failure.failure)
        assertEquals(DenialReason.NO_CREDENTIAL, failure.reason)
        assertNull(http.lastRequest)
    }

    @Test
    fun aBlockedFieldProducesNoRequest() = runBlocking {
        val repository = repository()
        repository.setApiKey(ApiKeyKind.GIF, "key-123")
        val http = FakeHttp(decision = NetworkDecision.Denied(DenialReason.INCOGNITO_CLOUD_DISABLED))
        val client = GiphyClient(http, repository, Dispatchers.Unconfined)

        val failure = failureOf { client.search(MediaKind.GIF, "cat", fieldIncognito = true, offset = 0) }

        assertEquals(MediaFailure.NETWORK_BLOCKED, failure.failure)
        assertEquals(DenialReason.INCOGNITO_CLOUD_DISABLED, failure.reason)
        assertNull(http.lastRequest)
    }

    @Test
    fun anAllowedSearchSendsTheKeyAndReturnsTheParsedPage() = runBlocking {
        val repository = repository()
        repository.setApiKey(ApiKeyKind.GIF, "key-123")
        val http = FakeHttp(
            body = """
                {"data":[{"id":"9","images":{"fixed_height":{"url":"https://media.example/a.gif",
                "width":"200","height":"200"}}}],"pagination":{"total_count":1,"offset":0}}
            """.trimIndent(),
        )
        val client = GiphyClient(http, repository, Dispatchers.Unconfined)

        val page = client.search(MediaKind.GIF, "cat", fieldIncognito = false, offset = 0)

        assertEquals(listOf("9"), page.items.map { it.id })
        assertEquals("key-123", http.lastRequest?.url?.queryParameter("api_key"))
        assertEquals("cat", http.lastRequest?.url?.queryParameter("q"))
        assertEquals(NetworkPurpose.GIF_SEARCH, http.purposeUsedFor)
    }

    @Test
    fun localOnlyModeIsReportedAsABlockEvenIfThePolicyWasBypassed() = runBlocking {
        val repository = repository()
        repository.setApiKey(ApiKeyKind.GIF, "key-123")
        // The policy says yes, but the client's own interceptor still refuses: the second line of defence.
        val http = FakeHttp(
            clientOverride = OkHttpClient.Builder()
                .addInterceptor(LocalOnlyInterceptor({ true }, NetworkPurpose.GIF_SEARCH))
                .build(),
        )
        val client = GiphyClient(http, repository, Dispatchers.Unconfined)

        val failure = failureOf { client.search(MediaKind.GIF, "cat", fieldIncognito = false, offset = 0) }

        assertEquals(MediaFailure.NETWORK_BLOCKED, failure.failure)
        assertEquals(DenialReason.LOCAL_ONLY_MODE, failure.reason)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emojiAreNeverSearchedOnline(): Unit = runBlocking {
        GiphyClient(FakeHttp(), repository(), Dispatchers.Unconfined)
            .search(MediaKind.EMOJI, "cat", fieldIncognito = false, offset = 0)
    }

    @Test
    fun emojiComeFromTheBundledCatalogAndCanBeFoundByTheirNames() {
        assertEquals(150, EmojiCatalog.all.size)
        assertEquals(8, EmojiCatalog.categories.size)
        assertEquals("\uD83D\uDE00", EmojiCatalog.all.first().title)
        assertTrue(EmojiCatalog.search("heart").all { NAMES.getValue(it.id).contains("heart") })
        assertEquals(EmojiCatalog.all, EmojiCatalog.search("   "))
        assertEquals("\uD83D\uDE00".codePointAt(0), EmojiCatalog.all.first().id.removePrefix("emoji-").toInt())
    }

    @Test
    fun iconPacksAreFoundByIdWithAStockFallback() {
        assertEquals(listOf("outline", "filled"), IconPacks.ALL.map { it.id })
        assertEquals(IconPacks.ALL[1], IconPacks.byId("filled"))
        assertEquals(IconPacks.ALL[0], IconPacks.byId("missing"))
    }

    private suspend fun failureOf(block: suspend () -> Unit): MediaException {
        try {
            block()
        } catch (expected: MediaException) {
            return expected
        }
        fail("expected the search to be refused")
        throw AssertionError("unreachable")
    }

    private fun repository(): SettingsRepository =
        SettingsRepository(MemoryStore(), SecretStore(PlainCipher, Dispatchers.Unconfined), Dispatchers.Unconfined)
}

/** Answers HTTP from memory and records what the client asked for. */
private class FakeHttp(
    private val decision: NetworkDecision = NetworkDecision.Allowed,
    private val body: String = "{}",
    private val clientOverride: OkHttpClient? = null,
) : HttpClientProvider {
    var lastRequest: Request? = null
    var purposeUsedFor: NetworkPurpose? = null

    override suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision = decision

    override suspend fun clientFor(purpose: NetworkPurpose): OkHttpClient {
        purposeUsedFor = purpose
        return clientOverride ?: OkHttpClient.Builder()
            .addInterceptor { chain ->
                lastRequest = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }
}

private class MemoryStore : DataStore<Preferences> {
    private val state = MutableStateFlow<Preferences>(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}

private object PlainCipher : SecretCipher {
    override fun encrypt(plain: ByteArray): ByteArray = plain
    override fun decrypt(cipherText: ByteArray): ByteArray = cipherText
}
