package app.zenithboard.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSuggesterTest {

    @Test
    fun aQuestionOffersThinkingFaces() {
        val suggested = EmojiSuggester.suggest("how does this work")
        assertTrue(suggested.contains("\uD83E\uDD14"))
    }

    @Test
    fun aTrailingQuestionMarkOffersTheRedQuestionMark() {
        assertTrue(EmojiSuggester.suggest("are you sure?").contains("\u2753"))
    }

    @Test
    fun thanksOffersFoldedHands() {
        assertTrue(EmojiSuggester.suggest("thank you for the report").contains("\uD83D\uDE4F"))
    }

    @Test
    fun bengaliTriggersWorkToo() {
        assertTrue(EmojiSuggester.suggest("\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6").contains("\uD83D\uDE4F"))
    }

    @Test
    fun plainTextOffersNothing() {
        assertEquals(emptyList<String>(), EmojiSuggester.suggest("the meeting is at ten"))
    }

    @Test
    fun theResultIsBoundedByTheLimit() {
        assertEquals(2, EmojiSuggester.suggest("why did it break", limit = 2).size)
    }
}
