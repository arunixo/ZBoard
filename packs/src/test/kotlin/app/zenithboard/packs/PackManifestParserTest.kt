package app.zenithboard.packs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackManifestParserTest {

    private val manifest =
        """{"packs":[
            {"id":"bn_bd","name":"Bengali","nativeName":"\u09AC\u09BE\u0982\u09B2\u09BE","version":1,
             "sha256":"ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789","url":"https://cdn.example/bn.zip"},
            {"id":"broken","name":"No digest","nativeName":"","version":1,"url":"https://cdn.example/x.zip"},
            {"id":"partial","name":"Short digest","nativeName":"","version":1,"sha256":"abc","url":"https://cdn.example/y.zip"}
        ]}"""

    @Test
    fun completeEntriesAreKeptAndTheDigestIsLowerCased() {
        val entries = PackManifestParser.parse(manifest)
        assertEquals(1, entries.size)
        assertEquals("bn_bd", entries.first().id)
        assertEquals(64, entries.first().sha256.length)
        assertTrue(entries.first().sha256 == entries.first().sha256.lowercase())
    }

    @Test
    fun entriesWithoutAUsableDigestOrUrlAreDropped() {
        assertTrue(PackManifestParser.parse("""{"packs":[{}]}""").isEmpty())
    }

    @Test
    fun brokenJsonIsAnEmptyListNotACrash() {
        assertTrue(PackManifestParser.parse("not json").isEmpty())
    }
}
