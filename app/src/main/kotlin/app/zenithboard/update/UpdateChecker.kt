package app.zenithboard.update

import android.content.Context
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.optString
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.update.SemVer
import app.zenithboard.settings.HttpClientProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Check for updates": asks GitHub's releases API for the newest release and compares
 * it with the running version. The check carries no user content, works in incognito
 * fields, and Local-Only mode stops it like every other request. No auto-download: the
 * result is a link the user opens themselves.
 */
@Singleton
class UpdateChecker
    @Inject
    constructor(
        private val http: HttpClientProvider,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {

        data class UpdateInfo(
            val currentVersion: String,
            val latestVersion: String?,
            val releaseUrl: String?,
            val isUpdateAvailable: Boolean,
        )

        suspend fun check(): UpdateInfo =
            withContext(io) {
                val current = currentVersion()
                if (http.decide(NetworkPurpose.UPDATE_CHECK, fieldIncognito = false) !is NetworkDecision.Allowed) {
                    return@withContext UpdateInfo(current, null, null, false)
                }
                val payload =
                    runCatching {
                        val request =
                            Request.Builder()
                                .url(RELEASES_URL)
                                .header("Accept", "application/vnd.github+json")
                                .build()
                        http.clientFor(NetworkPurpose.UPDATE_CHECK).newCall(request).execute().use { response ->
                            if (!response.isSuccessful) return@use null
                            response.body?.string()
                        }
                    }.getOrNull() ?: return@withContext UpdateInfo(current, null, null, false)
                val tag =
                    runCatching { MiniJson.parse(payload).optString("tag_name") }.getOrNull()
                        ?: return@withContext UpdateInfo(current, null, null, false)
                val latest = SemVer.parse(tag) ?: return@withContext UpdateInfo(current, null, null, false)
                val mine = SemVer.parse(current)
                UpdateInfo(
                    current,
                    latest.toString(),
                    runCatching {
                        MiniJson.parse(payload).optString("html_url")
                    }.getOrNull(),
                    mine != null && latest > mine,
                )
            }

        private fun currentVersion(): String =
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

        private companion object {
            const val RELEASES_URL = "https://api.github.com/repos/arunixo/ZenithBoard/releases/latest"
        }
    }
