package app.zenithboard.packs

import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/** The files extracted from a pack archive, living in the app's private data directory. */
data class ExtractedPack(val dictionaryFile: File, val layoutFile: File?)

/** The archive was not a usable language pack. */
class PackFormatException(message: String) : IOException(message)

/** An archive entry tried to escape the pack directory (zip slip) or abused the archive. */
class PackSecurityException(message: String) : SecurityException(message)

/**
 * Unpacks a language pack zip: `dict.txt` (word-list format, see the engine's
 * WordListParser) plus an optional `layout.json`.
 *
 * Safety rules: only plain names at the archive root are accepted (a nested or
 * path-carrying entry is rejected, which closes the zip-slip hole), each entry is size
 * capped, the entry count is capped, and anything that is not one of the two known
 * files is ignored rather than written.
 */
object PackArchive {

    fun extract(
        zipBytes: ByteArray,
        targetDir: File,
    ): ExtractedPack {
        targetDir.mkdirs()
        var dictionary: File? = null
        var layout: File? = null
        var entries = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (++entries > MAX_ENTRIES) throw PackSecurityException("The archive holds too many entries")
                val name = entry.name
                if (name != File(name).name || name.contains('\\')) throw PackSecurityException(name)
                val target = File(targetDir, name)
                if (!target.canonicalPath.startsWith(targetDir.canonicalPath + File.separator)) {
                    throw PackSecurityException(name)
                }
                when (target.name) {
                    "dict.txt" -> {
                        write(zip, target)
                        dictionary = target
                    }

                    "layout.json" -> {
                        write(zip, target)
                        layout = target
                    }

                    else -> Unit // unknown members are ignored, never written
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val dict = dictionary ?: throw PackFormatException("The archive has no dict.txt")
        return ExtractedPack(dict, layout)
    }

    private fun write(
        zip: ZipInputStream,
        target: File,
    ) {
        val partial = File(target.parentFile, target.name + ".part")
        var total = 0
        FileOutputStream(partial).use { out ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = zip.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_ENTRY_BYTES) throw PackSecurityException(target.name)
                out.write(buffer, 0, read)
            }
        }
        if (!partial.renameTo(target)) throw PackFormatException("Could not write ${target.name}")
    }

    private const val MAX_ENTRIES = 64
    private const val MAX_ENTRY_BYTES = 32 * 1024 * 1024
    private const val BUFFER_SIZE = 8 * 1024
}
