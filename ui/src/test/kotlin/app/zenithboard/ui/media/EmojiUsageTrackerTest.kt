package app.zenithboard.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** In-memory usage counts: most-used first, ties towards the recent end, capped. */
class EmojiUsageTrackerTest {

    @Before
    fun clearTheTracker() = EmojiUsageTracker.clear()

    @Test
    fun moreUseComesFirst() {
        EmojiUsageTracker.record("\uD83D\uDE00")
        EmojiUsageTracker.record("\uD83C\uDF89")
        EmojiUsageTracker.record("\uD83D\uDE00")

        assertEquals(listOf("\uD83D\uDE00", "\uD83C\uDF89"), EmojiUsageTracker.recent())
    }

    @Test
    fun aTieBreaksTowardsTheMostRecentlyUsed() {
        EmojiUsageTracker.record("\uD83D\uDE00")
        EmojiUsageTracker.record("\uD83C\uDF89")

        assertEquals(listOf("\uD83C\uDF89", "\uD83D\uDE00"), EmojiUsageTracker.recent())
    }

    @Test
    fun reRecordingKeepsTheEmojiAliveAtTheCap() {
        for (index in 0 until EmojiUsageTracker.MAX_TRACKED) EmojiUsageTracker.record("e$index")
        // The oldest entry must fall off, but a re-record of a tracked emoji must not.
        EmojiUsageTracker.record("fresh")
        EmojiUsageTracker.record("e1")

        val recent = EmojiUsageTracker.recent()
        assertEquals(EmojiUsageTracker.MAX_TRACKED, recent.size)
        assertTrue(recent.contains("fresh"))
        assertTrue(recent.contains("e1"))
        assertFalse(recent.contains("e0"))
    }

    @Test
    fun emptyRecordingsAreIgnored() {
        EmojiUsageTracker.record("")

        assertTrue(EmojiUsageTracker.recent().isEmpty())
    }

    @Test
    fun clearForgetsEverything() {
        EmojiUsageTracker.record("\uD83D\uDE00")
        EmojiUsageTracker.clear()

        assertTrue(EmojiUsageTracker.recent().isEmpty())
    }
}
