package app.zenithboard.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSearchIndexTest {

    private val index = EmojiSearchIndex()

    @Test
    fun anEmptyQueryShowsTheWholeCatalogue() {
        assertEquals(EmojiCatalog.all.take(24), index.search(""))
    }

    @Test
    fun aPrefixFindsItsEmojiFirst() {
        val results = index.search("grin")
        assertTrue(results.isNotEmpty())
        assertTrue(EmojiCatalog.nameOf(results.first().id).contains("grin"))
    }

    @Test
    fun aTypoStillFindsTheEmojiThroughTheSubsequence() {
        val results = index.search("smling")
        assertTrue(results.any { EmojiCatalog.nameOf(it.id).contains("smiling") })
    }

    @Test
    fun multipleTokensMustAllMatch() {
        val results = index.search("grinning zebra")
        assertTrue(results.none { EmojiCatalog.nameOf(it.id).contains("grinning") })
    }

    @Test
    fun gibberishFindsNothing() {
        assertTrue(index.search("zzzqqq").isEmpty())
    }

    @Test
    fun theResultIsBoundedByTheLimit() {
        assertEquals(5, index.search("e", limit = 5).size)
    }
}
