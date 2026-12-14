package app.zenithboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmAudioTest {

    @Test
    fun wavHeaderDescribesTheRecordingItPrecedes() {
        val audio = PcmAudio(ShortArray(16_000) { (it % 100).toShort() }, sampleRate = 16_000)

        val wav = audio.toWav()

        assertEquals(44 + 32_000, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        // Little-endian fields: audio format 1 (PCM), 1 channel, 16 000 Hz, 16 bits.
        assertEquals(1, littleEndian(wav, 20, 2))
        assertEquals(1, littleEndian(wav, 22, 2))
        assertEquals(16_000, littleEndian(wav, 24, 4))
        assertEquals(32_000, littleEndian(wav, 40, 4))
    }

    @Test
    fun durationFollowsSampleRateAndChannelCount() {
        assertEquals(1_000L, PcmAudio(ShortArray(16_000), 16_000).durationMillis)
        assertEquals(500L, PcmAudio(ShortArray(16_000), 16_000, channels = 2).durationMillis)
        assertEquals(0L, PcmAudio(ShortArray(16), 0).durationMillis)
    }

    @Test
    fun wipeOverwritesEverySample() {
        val audio = PcmAudio(shortArrayOf(1, 2, 3), 16_000)

        audio.wipe()

        assertTrue(audio.samples.all { it == 0.toShort() })
    }

    @Test
    fun loudnessIsZeroForSilenceAndGrowsWithVolume() {
        val silence = loudness(ShortArray(1_000))
        val quiet = loudness(ShortArray(1_000) { 1_000 })
        val loud = loudness(ShortArray(1_000) { 20_000 })

        assertEquals(0f, silence, 0.001f)
        assertTrue(quiet in 0.01f..0.6f)
        assertTrue(loud > quiet)
        assertTrue(loud <= 1f)
        assertFalse(loudness(ShortArray(0)) > 0f)
    }

    private fun littleEndian(bytes: ByteArray, offset: Int, length: Int): Long {
        var value = 0L
        for (i in 0 until length) value = value or ((bytes[offset + i].toLong() and 0xFF) shl (8 * i))
        return value
    }
}

class EndpointerTest {

    private val endpointer = Endpointer()

    @Test
    fun keepsListeningWhileSpeechIsLoud() {
        assertFalse(endpointer.shouldStop(0.6f, nowMillis = 0))
        assertFalse(endpointer.shouldStop(0.7f, nowMillis = 500))
        assertFalse(endpointer.shouldStop(0.5f, nowMillis = 5_000))
        assertTrue(endpointer.heardSpeech)
    }

    @Test
    fun stopsAfterSilenceFollowsSpeech() {
        endpointer.shouldStop(0.6f, nowMillis = 0)

        assertFalse(endpointer.shouldStop(0.02f, nowMillis = 1_000))
        assertFalse(endpointer.shouldStop(0.01f, nowMillis = 2_000))
        assertTrue(endpointer.shouldStop(0.01f, nowMillis = 2_401))
    }

    @Test
    fun aNewLoudFrameRestartsTheSilenceTimer() {
        endpointer.shouldStop(0.6f, nowMillis = 0)
        endpointer.shouldStop(0.02f, nowMillis = 1_000)

        assertFalse(endpointer.shouldStop(0.9f, nowMillis = 1_200))
        // The silence clock now starts at the first quiet frame after the loud one (1_200),
        // so the session survives well past the original silence point.
        assertFalse(endpointer.shouldStop(0.02f, nowMillis = 2_400))
        assertFalse(endpointer.shouldStop(0.02f, nowMillis = 2_601))
        assertFalse(endpointer.shouldStop(0.02f, nowMillis = 3_799))
        assertTrue(endpointer.shouldStop(0.02f, nowMillis = 3_800))
    }

    @Test
    fun givesUpWhenNothingWasHeard() {
        assertFalse(endpointer.shouldStop(0.01f, nowMillis = 0))
        assertFalse(endpointer.shouldStop(0.01f, nowMillis = 5_999))
        assertTrue(endpointer.shouldStop(0.01f, nowMillis = 6_000))
        assertFalse(endpointer.heardSpeech)
    }

    @Test
    fun resetForgetsThePreviousUtterance() {
        endpointer.shouldStop(0.6f, nowMillis = 0)
        endpointer.shouldStop(0.02f, nowMillis = 5_000)

        endpointer.reset()

        assertFalse(endpointer.heardSpeech)
        assertFalse(endpointer.shouldStop(0.02f, nowMillis = 5_001))
    }
}
