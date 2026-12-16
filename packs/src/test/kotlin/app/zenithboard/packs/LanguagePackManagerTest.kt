package app.zenithboard.packs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LanguagePackManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class CannedHttp(private val settings: SettingsRepository) : HttpClientProvider {
        var requests: List<Request> = emptyList()
        val byteResponses = mutableMapOf<String, ByteArray>()

        override suspend fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean): NetworkDecision =
            settings.current().toNetworkPolicy().decide(purpose, fieldIncognito, credentialPresent = true)

        override suspend fun clientFor(purpose: NetworkPurpose): OkHttpClient =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requests = requests + chain.request()
                    val body = byteResponses[chain.request().url.toString()]
                        ?: return@addInterceptor Response.Builder()
                            .request(chain.request()).protocol(Protocol.HTTP_1_1).code(404).message("missing")
                            .body("".toResponseBody("text/plain".toMediaType())).build()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("ok")
                        .body(body.toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                }
                .build()
    }

    private fun repository(directory: File): SettingsRepository {
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { File(directory, "test.preferences_pb") },
        )
        val cipher =
            object : SecretCipher {
                override fun encrypt(plain: ByteArray): ByteArray = plain
                override fun decrypt(cipherText: ByteArray): ByteArray = cipherText
            }
        return SettingsRepository(store, SecretStore(cipher, Dispatchers.IO), Dispatchers.IO)
    }

    private fun packZip(): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            // Entry times are pinned: tests build the zip twice (once for the expected
            // digest, once as the canned response) and the default wall-clock stamp has
            // a two-second DOS granularity — crossing that boundary between the two
            // calls used to make the digest check flake.
            zip.putNextEntry(ZipEntry("dict.txt").apply { time = PACK_ENTRY_TIME })
            zip.write("# pack\n\u09AC\u09BE\u0982\u09B2\u09BE 20\n".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("layout.json").apply { time = PACK_ENTRY_TIME })
            zip.write("{}\n".toByteArray())
            zip.closeEntry()
        }
        return bytes.toByteArray()
    }

    private companion object {
        /** A fixed entry timestamp so every packZip() call yields byte-identical output. */
        const val PACK_ENTRY_TIME = 1_700_000_000_000L
    }

    private fun manager(http: CannedHttp, repo: SettingsRepository, packsDir: File) =
        LanguagePackManager(http, repo, packsDir, Dispatchers.IO)

    @Test
    fun aVerifiedDownloadIsExtractedAndRecorded() = runTest {
        val packsDir = folder.newFolder("packs")
        val repo = repository(folder.newFolder("settings"))
        repo.setLanguagePackCdnUrl("https://cdn.example")
        val http = CannedHttp(repo)
        val zipUrl = "https://cdn.example/bn.zip"
        val manifest =
            """{"packs":[{"id":"bn_bd","name":"Bengali","nativeName":"bn","version":1,
                "sha256":"${PackDigest.sha256Hex(packZip())}","url":"$zipUrl"}]}""".toByteArray()
        http.byteResponses["https://cdn.example/manifest.json"] = manifest
        http.byteResponses[zipUrl] = packZip()
        val manager = manager(http, repo, packsDir)

        val available = manager.availablePacks()
        assertEquals(1, available.size)
        val installed = manager.install(available.first())

        assertEquals("bn_bd", installed.id)
        assertTrue(installed.dictionaryFile().readText().contains("\u09AC\u09BE\u0982\u09B2\u09BE"))
        assertEquals(1, manager.installedPacks().size)
    }

    @Test
    fun aDigestMismatchIsRefusedAndNothingIsWritten() = runTest {
        val packsDir = folder.newFolder("packs")
        val repo = repository(folder.newFolder("settings"))
        val http = CannedHttp(repo)
        val entry =
            PackEntry("bn_bd", "Bengali", "bn", 1, "deadbeef".repeat(8), "https://cdn.example/bn.zip")
        http.byteResponses["https://cdn.example/bn.zip"] = packZip()

        try {
            manager(http, repo, packsDir).install(entry)
            fail("expected PackIntegrityException")
        } catch (expected: PackIntegrityException) {
            assertEquals(0, manager(http, repo, packsDir).installedPacks().size)
            assertEquals(0, File(packsDir, "bn_bd").listFiles()?.size ?: 0)
        }
    }

    @Test
    fun anUnreachableCdnIsAnEmptyListNotACrash() = runTest {
        val repo = repository(folder.newFolder("settings"))
        val http = CannedHttp(repo) // nothing canned: every request 404s
        assertTrue(manager(http, repo, folder.newFolder("packs")).availablePacks().isEmpty())
    }

    @Test
    fun uninstallRemovesTheDirectoryAndTheRegistryEntry() = runTest {
        val packsDir = folder.newFolder("packs")
        val repo = repository(folder.newFolder("settings"))
        val http = CannedHttp(repo)
        val entry = PackEntry("bn_bd", "Bengali", "bn", 1, PackDigest.sha256Hex(packZip()), "https://cdn.example/bn.zip")
        http.byteResponses["https://cdn.example/bn.zip"] = packZip()
        val m = manager(http, repo, packsDir)
        m.install(entry)
        m.uninstall("bn_bd")
        assertNull(manager(http, repo, packsDir).installedPacks().firstOrNull { it.id == "bn_bd" })
        assertTrue(!File(packsDir, "bn_bd").exists())
    }
}
