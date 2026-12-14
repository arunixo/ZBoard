package app.zenithboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptDetectorTest {

    @Test
    fun aBengaliSentenceIsDetectedAsBengali() {
        assertEquals(ScriptDetector.BENGALI, ScriptDetector.detect("\u0986\u09AE\u09BF \u09AD\u09BE\u09B2\u09CB \u0986\u099B\u09BF"))
    }

    @Test
    fun aLatinSentenceIsDetectedAsLatin() {
        assertEquals(ScriptDetector.LATIN, ScriptDetector.detect("hello there friend"))
    }

    @Test
    fun digitsAndPunctuationDoNotVote() {
        assertEquals(ScriptDetector.LATIN, ScriptDetector.detect("12345!"))
    }

    @Test
    fun theMajorityScriptWinsForMixedText() {
        // Three Bengali marks against two Latin letters.
        assertEquals(ScriptDetector.BENGALI, ScriptDetector.detect("\u0986\u09AE\u09BF ok"))
    }

    @Test
    fun emptyTextCountsAsLatin() {
        assertEquals(ScriptDetector.LATIN, ScriptDetector.detect(""))
    }
}
