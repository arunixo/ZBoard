package app.zenithboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptPolisherTest {

    @Test
    fun addsTerminalPunctuationWhenMissing() {
        assertEquals("Hello there.", TranscriptPolisher.polish("hello there"))
    }

    @Test
    fun keepsAnExistingQuestionMark() {
        assertEquals("How are you?", TranscriptPolisher.polish("how are you?"))
    }

    @Test
    fun doesNotDoubleTheTerminalPunctuation() {
        assertEquals("Done.", TranscriptPolisher.polish("done."))
    }

    @Test
    fun capitalisesStandaloneI() {
        assertEquals("I said so.", TranscriptPolisher.polish("i said so"))
    }

    @Test
    fun capitalisesAfterASentenceEnd() {
        assertEquals("Ok. Thanks!", TranscriptPolisher.polish("ok. thanks!"))
    }

    @Test
    fun collapsesRunsOfWhitespace() {
        assertEquals("Hello world.", TranscriptPolisher.polish("hello   \t world"))
    }

    @Test
    fun blankTextStaysBlank() {
        assertEquals("", TranscriptPolisher.polish("   "))
    }

    @Test
    fun wordsAreNeverRewritten() {
        assertEquals("Send the report today.", TranscriptPolisher.polish("send the report today"))
    }
}
