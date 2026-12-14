package app.zenithboard.packs

import java.io.File
import java.io.IOException

/** A pack that is installed and recorded in the on-disk registry. */
data class InstalledPack(
    val id: String,
    val name: String,
    val nativeName: String,
    val version: Int,
    /** Absolute path of the pack's directory inside the app's private storage. */
    val directory: String,
) {
    /** The word list the engine hot-loads. */
    fun dictionaryFile(): File = File(directory, "dict.txt")

    /** The layout JSON, when the pack ships one. */
    fun layoutFile(): File? = File(directory, "layout.json").takeIf { it.exists() }
}

/** The download or the integrity check failed; messages are fixed, never the URL. */
class PackDownloadException(message: String) : IOException(message)

/** The downloaded bytes did not match the manifest's SHA-256. */
class PackIntegrityException(packId: String) : IOException("The downloaded pack \"$packId\" failed its checksum check")
