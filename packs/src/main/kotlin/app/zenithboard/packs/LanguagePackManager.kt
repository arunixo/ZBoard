package app.zenithboard.packs

import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.asObjectOrNull
import app.zenithboard.core.json.optArray
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * The Language Store's engine room: the manifest from the CDN, verified downloads,
 * extraction into the app's private storage, and the on-disk registry of what is
 * installed. Hot-loading the words into the prediction engine happens through the
 * caller, so this class never touches the engine and stays trivially testable.
 *
 * Privacy: pack downloads carry no user content, so they are the one request that works
 * in an incognito field; Local-Only mode still stops them like everything else.
 */
class LanguagePackManager(
    private val http: HttpClientProvider,
    private val settings: SettingsRepository,
    private val packsDir: File,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    /** The CDN to ask: the user's override wins over the built-in default. */
    suspend fun cdnUrl(): String = settings.current().languagePackCdnUrl?.trimEnd('/') ?: DEFAULT_CDN

    /** The manifest; an unreachable CDN is an empty list, not a crash. */
    suspend fun availablePacks(): List<PackEntry> =
        withContext(io) {
            runCatching {
                val request = Request.Builder().url(cdnUrl().trimEnd('/') + "/manifest.json").build()
                http.clientFor(NetworkPurpose.LANGUAGE_PACK_DOWNLOAD).newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    PackManifestParser.parse(response.body?.string().orEmpty())
                }
            }.getOrDefault(emptyList())
        }

    /** Packs already installed on this device, from the on-disk registry. */
    suspend fun installedPacks(): List<InstalledPack> = withContext(io) { readInstalled() }

    /**
     * Downloads [entry], verifies its SHA-256 against the manifest, extracts it into
     * app-private storage and records it. Throws [PackDownloadException] when the
     * network refuses or the download fails, and [PackIntegrityException] when the
     * digest does not match — an unverified pack is never written to disk.
     */
    suspend fun install(entry: PackEntry): InstalledPack =
        withContext(io) {
            if (http.decide(NetworkPurpose.LANGUAGE_PACK_DOWNLOAD, fieldIncognito = false) !is NetworkDecision.Allowed) {
                throw PackDownloadException("The network policy refused the download")
            }
            val bytes = download(entry.url) ?: throw PackDownloadException("The pack could not be downloaded")
            if (PackDigest.sha256Hex(bytes) != entry.sha256.lowercase()) throw PackIntegrityException(entry.id)
            recordInstalled(entry.id, entry.name, entry.nativeName, entry.version, bytes)
        }

    /** Installs a zip the user supplied locally: no CDN, no manifest — the archive itself is still validated. */
    suspend fun installLocal(
        bytes: ByteArray,
        id: String,
        name: String,
        nativeName: String,
    ): InstalledPack = withContext(io) { recordInstalled(id, name, nativeName, 0, bytes) }

    /** Removes a pack and forgets it; the active selection is the caller's to reset. */
    suspend fun uninstall(id: String) =
        withContext(io) {
            File(packsDir, id).deleteRecursively()
            writeInstalled(readInstalled().filterNot { it.id == id })
        }

    private suspend fun download(url: String): ByteArray? =
        runCatching {
            http.clientFor(NetworkPurpose.LANGUAGE_PACK_DOWNLOAD)
                .newCall(Request.Builder().url(url).build())
                .execute()
                .use { response ->
                    if (!response.isSuccessful) return@use null
                    response.body?.bytes()
                }
        }.getOrNull()

    private suspend fun recordInstalled(
        id: String,
        name: String,
        nativeName: String,
        version: Int,
        bytes: ByteArray,
    ): InstalledPack {
        val extracted = PackArchive.extract(bytes, File(packsDir, id))
        val installed = InstalledPack(id, name, nativeName, version, extracted.dictionaryFile.parent)
        writeInstalled(readInstalled().filterNot { it.id == id } + installed)
        return installed
    }

    private fun readInstalled(): List<InstalledPack> =
        runCatching {
            val file = registryFile()
            if (!file.exists()) return@runCatching emptyList()
            MiniJson
                .parse(file.readText())
                .optArray("packs")
                .mapNotNull { value ->
                    val fields = value.asObjectOrNull() ?: return@mapNotNull null
                    fun text(key: String) = (fields[key] as? JsonValue.Str)?.value
                    InstalledPack(
                        id = text("id") ?: return@mapNotNull null,
                        name = text("name").orEmpty(),
                        nativeName = text("nativeName").orEmpty(),
                        version = (fields["version"] as? JsonValue.Num)?.toLong()?.toInt() ?: 0,
                        directory = text("directory") ?: return@mapNotNull null,
                    )
                }
        }.getOrDefault(emptyList())

    private fun writeInstalled(packs: List<InstalledPack>) {
        packsDir.mkdirs()
        registryFile().writeText(
            MiniJson.write(
                JsonValue.Obj(
                    mapOf(
                        "packs" to
                            JsonValue.Arr(
                                packs.map { pack ->
                                    JsonValue.Obj(
                                        mapOf(
                                            "id" to JsonValue.Str(pack.id),
                                            "name" to JsonValue.Str(pack.name),
                                            "nativeName" to JsonValue.Str(pack.nativeName),
                                            "version" to JsonValue.Num(pack.version.toString()),
                                            "directory" to JsonValue.Str(pack.directory),
                                        ),
                                    )
                                },
                            ),
                    ),
                ),
            ),
        )
    }

    private fun registryFile(): File = File(packsDir, "installed.json")

    companion object {
        /** Where the Language Store looks by default: this repository's language-packs folder. */
        const val DEFAULT_CDN = "https://raw.githubusercontent.com/arunixo/ZenithBoard/main/language-packs"
    }
}
