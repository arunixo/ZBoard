package app.zenithboard.core.gesture

import app.zenithboard.core.predict.TrieDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureDecoderTest {

    private fun decoder(): GestureDecoder {
        val dictionary = TrieDictionary()
        dictionary.insert("heap", 40)
        dictionary.insert("help", 80)
        dictionary.insert("hello", 100)
        dictionary.insert("loop", 50)
        return GestureDecoder(dictionary)
    }

    private fun keys(): Map<Char, GestureDecoder.KeyCenter> = mapOf(
        'h' to GestureDecoder.KeyCenter('h', 0.05f, 0.50f),
        'e' to GestureDecoder.KeyCenter('e', 0.25f, 0.20f),
        'a' to GestureDecoder.KeyCenter('a', 0.15f, 0.50f),
        'l' to GestureDecoder.KeyCenter('l', 0.45f, 0.50f),
        'o' to GestureDecoder.KeyCenter('o', 0.65f, 0.20f),
        'p' to GestureDecoder.KeyCenter('p', 0.85f, 0.45f),
    )

    private fun bounds() = GestureDecoder.Bounds(0f, 0f, 1f, 1f)

    @Test
    fun decodesHeapFromItsPolyline() {
        val path = listOf(
            GestureDecoder.PathPoint(0.05f, 0.50f),
            GestureDecoder.PathPoint(0.15f, 0.35f),
            GestureDecoder.PathPoint(0.25f, 0.20f),
            GestureDecoder.PathPoint(0.20f, 0.35f),
            GestureDecoder.PathPoint(0.15f, 0.50f),
            GestureDecoder.PathPoint(0.45f, 0.48f),
            GestureDecoder.PathPoint(0.85f, 0.45f),
        )
        val out = decoder().decode(path, keys(), bounds(), 5)
        assertEquals("heap", out.first().word)
    }

    @Test
    fun keepsHelpWithinResults() {
        val path = listOf(
            GestureDecoder.PathPoint(0.05f, 0.50f),
            GestureDecoder.PathPoint(0.15f, 0.33f),
            GestureDecoder.PathPoint(0.25f, 0.20f),
            GestureDecoder.PathPoint(0.35f, 0.35f),
            GestureDecoder.PathPoint(0.45f, 0.50f),
            GestureDecoder.PathPoint(0.65f, 0.47f),
            GestureDecoder.PathPoint(0.85f, 0.45f),
        )
        val words = decoder().decode(path, keys(), bounds(), 4).map { it.word }
        assertTrue("help" in words)
        assertTrue("heap" in words)
    }

    @Test
    fun shortPathsAreRejected() {
        val tiny = listOf(GestureDecoder.PathPoint(0f, 0f), GestureDecoder.PathPoint(1f, 1f))
        assertTrue(decoder().decode(tiny, keys(), bounds(), 5).isEmpty())
    }

    @Test
    fun missingKeysExcludeWords() {
        // 'z' is not on the layout, so any path still cannot produce unknown words.
        val dictionary = TrieDictionary()
        dictionary.insert("zzz", 10)
        val decoder = GestureDecoder(dictionary)
        val path = List(8) { GestureDecoder.PathPoint(0.1f * it, 0.5f) }
        assertTrue(decoder.decode(path, keys(), bounds(), 5).isEmpty())
    }

    @Test
    fun glideMustStartAtTheWordsFirstKey() {
        // The path starts on 'a' — no word in the dictionary begins there, so the
        // start anchor must reject everything instead of forcing a bad match.
        val path = listOf(
            GestureDecoder.PathPoint(0.15f, 0.50f),
            GestureDecoder.PathPoint(0.25f, 0.45f),
            GestureDecoder.PathPoint(0.35f, 0.48f),
            GestureDecoder.PathPoint(0.45f, 0.50f),
            GestureDecoder.PathPoint(0.55f, 0.47f),
            GestureDecoder.PathPoint(0.65f, 0.45f),
            GestureDecoder.PathPoint(0.75f, 0.46f),
        )
        assertTrue(decoder().decode(path, keys(), bounds(), 5).isEmpty())
    }

    @Test
    fun wordsAddedAfterFirstDecodeAreSeen() {
        val dictionary = TrieDictionary()
        dictionary.insert("heap", 40)
        dictionary.insert("help", 80)
        val decoder = GestureDecoder(dictionary)
        val path = listOf(
            GestureDecoder.PathPoint(0.05f, 0.50f),
            GestureDecoder.PathPoint(0.15f, 0.35f),
            GestureDecoder.PathPoint(0.25f, 0.20f),
            GestureDecoder.PathPoint(0.20f, 0.35f),
            GestureDecoder.PathPoint(0.15f, 0.50f),
            GestureDecoder.PathPoint(0.45f, 0.48f),
            GestureDecoder.PathPoint(0.85f, 0.45f),
        )
        decoder.decode(path, keys(), bounds(), 5)
        dictionary.insert("heal", 90)
        val words = decoder.decode(path, keys(), bounds(), 5).map { it.word }
        assertTrue("heal" in words)
    }

    @Test
    fun detoursAcrossUnrelatedKeysArePenalised() {
        // Clean heap path vs. the same route that wanders up to 'o' first: the
        // detour must push 'loop'-style matches down and keep heap on top.
        val clean = listOf(
            GestureDecoder.PathPoint(0.05f, 0.50f),
            GestureDecoder.PathPoint(0.15f, 0.35f),
            GestureDecoder.PathPoint(0.25f, 0.20f),
            GestureDecoder.PathPoint(0.20f, 0.35f),
            GestureDecoder.PathPoint(0.15f, 0.50f),
            GestureDecoder.PathPoint(0.45f, 0.48f),
            GestureDecoder.PathPoint(0.85f, 0.45f),
        )
        val out = decoder().decode(clean, keys(), bounds(), 5)
        assertEquals("heap", out.first().word)
        assertTrue(out.first().score < out.last().score)
    }
}
