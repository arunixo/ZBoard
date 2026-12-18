package app.zenithboard.languages

import app.zenithboard.core.layout.LanguagePackParser
import app.zenithboard.engine.WordListParser
import app.zenithboard.packs.PackArchive
import app.zenithboard.packs.PackDigest
import app.zenithboard.packs.PackEntry
import app.zenithboard.packs.PackManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The Language Store's catalogue as the repository actually serves it: every
 * zip under `language-packs/` must match its manifest digest, extract cleanly
 * through the app's own safety rules, parse as a layout, and carry a word list
 * the engine's parser accepts — and the catalogue as a whole must offer the
 * twenty-plus languages the store promises. Data regressions (a rebuilt zip
 * whose digest drifted, a malformed layout, a dropped language) fail here
 * instead of on someone's phone.
 */
class LanguagePackRepoTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun repoDir(): File =
        listOf(File("../language-packs"), File("language-packs"))
            .firstOrNull { it.isDirectory }
            ?: error("language-packs/ not found from ${File(".").absolutePath}")

    private fun manifest(): List<PackEntry> {
        val text = File(repoDir(), "manifest.json").readText()
        val entries = PackManifestParser.parse(text)
        assertTrue("manifest parsed no packs", entries.isNotEmpty())
        return entries
    }

    private fun zipFor(entry: PackEntry): File =
        File(repoDir(), entry.url.substringAfterLast('/'))

    @Test
    fun everyPackInTheRepoMatchesItsManifestDigestAndExtracts() {
        val temporary = folder.newFolder("extract")
        for (entry in manifest()) {
            val zip = zipFor(entry)
            assertTrue("missing zip for ${entry.id}: ${zip.name}", zip.isFile)
            val bytes = zip.readBytes()
            assertEquals(
                "digest mismatch for ${entry.id}",
                entry.sha256,
                PackDigest.sha256Hex(bytes),
            )
            val extracted = PackArchive.extract(bytes, File(temporary, entry.id))
            assertTrue("${entry.id}: dict.txt missing", extracted.dictionaryFile.isFile)
            assertTrue(
                "${entry.id}: dict.txt is empty",
                extracted.dictionaryFile.readText().isNotBlank(),
            )
            assertNotNull("${entry.id}: layout.json missing", extracted.layoutFile)
        }
    }

    @Test
    fun everyLayoutAndWordListInTheRepoParsesForTheEngine() {
        val temporary = folder.newFolder("parse")
        for (entry in manifest()) {
            val bytes = zipFor(entry).readBytes()
            val extracted = PackArchive.extract(bytes, File(temporary, entry.id))
            val layout = LanguagePackParser.parse(extracted.layoutFile!!.readText())
            assertEquals("layout id drifted for ${entry.id}", entry.id, layout.id)
            assertTrue("${entry.id}: no letter rows", layout.letterRows.isNotEmpty())

            var words = 0
            for (line in extracted.dictionaryFile.readText().lines()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                assertNotNull(
                    "${entry.id}: unparseable word line: $trimmed",
                    WordListParser.parseLine(trimmed),
                )
                words++
            }
            assertTrue("${entry.id} has only $words words", words >= 50)
        }
    }

    @Test
    fun theCatalogueOffersTwentyPlusLanguages() {
        val entries = manifest()
        assertTrue(
            "the store offers only ${entries.size} packs — twenty-plus is the promise",
            entries.size >= 20,
        )
        assertEquals(
            "duplicate pack ids in the manifest",
            entries.size,
            entries.map { it.id }.toSet().size,
        )
    }
}
