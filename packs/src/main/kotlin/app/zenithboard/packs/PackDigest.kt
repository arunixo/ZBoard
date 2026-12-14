package app.zenithboard.packs

import java.security.MessageDigest

/** SHA-256 of the pack bytes, hex-encoded in lower case, the format the manifest uses. */
object PackDigest {

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
