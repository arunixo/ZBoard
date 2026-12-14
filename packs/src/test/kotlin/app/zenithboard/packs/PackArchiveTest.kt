package app.zenithboard.packs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

class PackArchiveTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test
    fun aValidArchiveIsExtractedIntoThePackDirectory() {
        val target = folder.newFolder("pack")
        val extracted = PackArchive.extract(zip("dict.txt" to "hello 10\nworld\n", "layout.json" to "{}"), target)
        assertEquals("hello 10\nworld\n", extracted.dictionaryFile.readText())
        assertNotNull(extracted.layoutFile)
    }

    @Test
    fun anArchiveWithoutADictionaryIsRefused() {
        try {
            PackArchive.extract(zip("layout.json" to "{}"), folder.newFolder("pack"))
            fail("expected PackFormatException")
        } catch (expected: PackFormatException) {
            assertTrue(expected.message!!.contains("dict.txt"))
        }
    }

    @Test
    fun aZipSlipEntryIsRejected() {
        try {
            PackArchive.extract(zip("../../evil.txt" to "nope", "dict.txt" to "hello"), folder.newFolder("pack"))
            fail("expected PackSecurityException")
        } catch (expected: PackSecurityException) {
            assertTrue(!folder.root.resolve("evil.txt").exists())
        }
    }

    @Test
    fun unknownMembersAreIgnoredNotWritten() {
        val target = folder.newFolder("pack")
        val extracted = PackArchive.extract(zip("dict.txt" to "hello", "installer.exe" to "nope"), target)
        assertNull(extracted.layoutFile)
        assertTrue(!File(target, "installer.exe").exists())
    }

    @Test
    fun nestedPathsAreRejected() {
        try {
            PackArchive.extract(zip("sub/dir/dict.txt" to "hello"), folder.newFolder("pack"))
            fail("expected PackSecurityException")
        } catch (expected: PackSecurityException) {
            assertTrue(true)
        }
    }
}
