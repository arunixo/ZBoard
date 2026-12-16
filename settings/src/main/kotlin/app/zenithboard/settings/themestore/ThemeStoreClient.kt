package app.zenithboard.settings.themestore

import android.content.Context
import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.theme.ThemeDefinition
import app.zenithboard.settings.HttpClientProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches the online theme catalogue through the same policy-checked, proxy-aware
 * client every other cloud call uses. The request carries no user content and needs
 * no credential; Local-Only mode still refuses it, exactly like every other purpose.
 */
@Singleton
class ThemeStoreClient
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val http: HttpClientProvider,
    ) {

        /** A fetch outcome the UI can explain in one line. */
        sealed interface Result {
            val themes: List<ThemeDefinition>

            data class Online(override val themes: List<ThemeDefinition>) : Result

            data class Bundled(override val themes: List<ThemeDefinition>, val reason: String) : Result
        }

        /**
         * Loads the catalogue: the online copy when the network is allowed, the bundled
         * copy when it is not (Local-Only, offline, proxy failure), never a blank screen.
         */
        suspend fun load(): Result = withContext(Dispatchers.IO) {
            val decision = http.decide(NetworkPurpose.THEME_STORE, fieldIncognito = false)
            if (decision !is NetworkDecision.Allowed) {
                return@withContext Result.Bundled(bundled(), refusalText(decision))
            }
            val online = runCatching { fetchOnline() }.getOrNull()
            if (online.isNullOrEmpty()) {
                Result.Bundled(bundled(), "Couldn't reach the catalogue — showing the bundled themes.")
            } else {
                Result.Online(online)
            }
        }

        /** The catalogue shipped inside the APK; always present, always parseable. */
        fun bundled(): List<ThemeDefinition> =
            runCatching {
                context.assets.open(ThemeCatalog.BUNDLED_CATALOG).bufferedReader().use {
                    ThemeCatalog.parse(it.readText())
                }
            }.getOrDefault(emptyList())

        private suspend fun fetchOnline(): List<ThemeDefinition> {
            val request = Request.Builder().url(ThemeCatalog.CATALOG_URL).build()
            return http.clientFor(NetworkPurpose.THEME_STORE).newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emptyList()
                } else {
                    response.body?.string()?.let { ThemeCatalog.parse(it) }.orEmpty()
                }
            }
        }

        private fun refusalText(decision: NetworkDecision): String =
            when (decision) {
                is NetworkDecision.Denied ->
                    if (decision.reason == DenialReason.LOCAL_ONLY_MODE) {
                        "Local-Only mode is on — showing the bundled themes."
                    } else {
                        "The network is unavailable for this — showing the bundled themes."
                    }

                NetworkDecision.Allowed -> "Showing the bundled themes."
            }
    }
