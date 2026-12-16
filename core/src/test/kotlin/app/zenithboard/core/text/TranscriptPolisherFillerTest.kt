package app.zenithboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** Spoken filler sounds ("um", "uh") are dropped; every other word survives untouched. */
class TranscriptPolisherFillerTest {

    @Test
    fun dropsAFillerAtTheStart() {
        assertEquals("Hello there.", TranscriptPolisher.polish("um hello there"))
    }

    @Test
    fun dropsFillersInTheMiddleOfASentence() {
        assertEquals("I want the report.", TranscriptPolisher.polish("i um want uh the report"))
    }

    @Test
    fun dropsEveryFillerInOneTranscript() {
        assertEquals("Send it now.", TranscriptPolisher.polish("um send uh it um now"))
    }

    @Test
    fun aFillerOnlyTranscriptStaysBlank() {
        assertEquals("", TranscriptPolisher.polish("um"))
        assertEquals("", TranscriptPolisher.polish("um, um"))
        assertEquals("", TranscriptPolisher.polish("  uh  "))
    }

    @Test
    fun aFillerFollowedByCommaLeavesNoStrayPunctuation() {
        assertEquals("Actually send it.", TranscriptPolisher.polish("um, actually send it"))
    }

    @Test
    fun aFillerBeforeTheFinalPeriodKeepsThePeriod() {
        assertEquals("Hello.", TranscriptPolisher.polish("hello um."))
    }

    @Test
    fun fillerLikeWordsAreNotTouched() {
        assertEquals("Uh-huh okay.", TranscriptPolisher.polish("uh-huh okay"))
        assertEquals("Ahoy there.", TranscriptPolisher.polish("ahoy there"))
    }

    @Test
    fun aTranscriptWithoutFillersIsUnchanged() {
        // The repair path only runs when a filler was actually removed.
        assertEquals("Hello , world.", TranscriptPolisher.polish("hello , world"))
        assertEquals("Hello there.", TranscriptPolisher.polish("hello there"))
    }
}
