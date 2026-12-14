package app.zenithboard.packs

import org.junit.Assert.assertEquals
import org.junit.Test

class PackDigestTest {

    @Test
    fun sha256MatchesTheReferenceValue() {
        // The published digest of the three bytes "abc".
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PackDigest.sha256Hex("abc".toByteArray()))
    }

    @Test
    fun theDigestIsLowerCaseHexOfSixtyFourCharacters() {
        val digest = PackDigest.sha256Hex(ByteArray(1024))
        assertEquals(64, digest.length)
        assertEquals(digest.lowercase(), digest)
    }
}
