package app.zenithboard.ui.media

import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.opt
import app.zenithboard.core.json.optArray
import app.zenithboard.core.json.optNum
import app.zenithboard.core.json.optString
import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.NetworkBlockedException
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.ui.keyboard.MediaKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * GIF and sticker search against the Giphy API, using the user's own API key.
 *
 * Every request goes through [HttpClientProvider], so Local-Only mode, the incognito
 * rule and the optional proxy apply to media search exactly as they do to voice. The
 * search term is the only thing sent besides the key: no device identifiers and no
 * reference to the text field the result will be inserted into.
 */
class GiphyClient
    @Inject
    constructor(
        private val http: HttpClientProvider,
        private val settings: SettingsRepository,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : MediaRepository {

        override suspend fun search(
            kind: MediaKind,
            query: String,
            fieldIncognito: Boolean,
            offset: Int,
            limit: Int,
        ): MediaPage {
            require(kind != MediaKind.EMOJI) { "Emoji are bundled; they are never searched online" }
            val apiKey = settings.current().gifApiKey?.takeIf { it.isNotBlank() }
                ?: throw MediaException(MediaFailure.NO_CREDENTIAL, DenialReason.NO_CREDENTIAL)
            when (val decision = http.decide(NetworkPurpose.GIF_SEARCH, fieldIncognito)) {
                is NetworkDecision.Denied -> throw MediaException(MediaFailure.NETWORK_BLOCKED, decision.reason)
                is NetworkDecision.Allowed -> Unit
            }
            val request = Request.Builder().url(searchUrl(kind, query, apiKey, offset, limit)).get().build()
            return withContext(io) { fetch(request, offset) }
        }

        private suspend fun fetch(request: Request, offset: Int): MediaPage = try {
            http.clientFor(NetworkPurpose.GIF_SEARCH).newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw MediaException(MediaFailure.SERVICE_ERROR)
                parsePage(response.body?.string().orEmpty(), offset)
            }
        } catch (blocked: NetworkBlockedException) {
            throw MediaException(MediaFailure.NETWORK_BLOCKED, DenialReason.LOCAL_ONLY_MODE)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (offline: IOException) {
            throw MediaException(MediaFailure.NETWORK_ERROR)
        }

        companion object {
            const val HOST = "api.giphy.com"
            const val RATING = "g"

            /** The query string carries the key the way Giphy expects (`api_key`) plus the search term only. */
            internal fun searchUrl(kind: MediaKind, query: String, apiKey: String, offset: Int, limit: Int): HttpUrl =
                HttpUrl.Builder()
                    .scheme("https")
                    .host(HOST)
                    .addPathSegments("v1/${kind.path}/search")
                    .addQueryParameter("api_key", apiKey)
                    .addQueryParameter("q", query)
                    .addQueryParameter("limit", limit.toString())
                    .addQueryParameter("offset", offset.toString())
                    .addQueryParameter("rating", RATING)
                    .build()

            /**
             * Reads one page of a Giphy search response. Records without a usable image are
             * skipped instead of failing the whole page. The field names follow the documented
             * response shape (`data[].images.fixed_height`); they have not been exercised
             * against the live service from the sandbox this was built in.
             */
            internal fun parsePage(json: String, offset: Int): MediaPage {
                val root = MiniJson.parse(json)
                val items = root.optArray("data").mapNotNull { record ->
                    val images = record.opt("images") ?: return@mapNotNull null
                    val still = images.opt("fixed_height") ?: images.opt("original") ?: return@mapNotNull null
                    val fullUrl = still.optString("url") ?: return@mapNotNull null
                    MediaItem(
                        id = record.optString("id") ?: return@mapNotNull null,
                        title = record.optString("title").orEmpty(),
                        previewUrl = images.opt("preview_gif")?.optString("url") ?: fullUrl,
                        fullUrl = fullUrl,
                        width = still.optNum("width", 200).toInt(),
                        height = still.optNum("height", 200).toInt(),
                    )
                }
                val pagination = root.opt("pagination")
                return MediaPage(
                    items = items,
                    totalCount = pagination?.optNum("total_count", 0)?.toInt() ?: 0,
                    offset = pagination?.optNum("offset", offset.toLong())?.toInt() ?: offset,
                )
            }
        }
    }
