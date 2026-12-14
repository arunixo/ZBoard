package app.zenithboard.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Uncompressed 16-bit PCM audio held in memory only.
 *
 * The keyboard never writes a recording to disk: the buffer lives for the length of one
 * session and [wipe] zeroes it afterwards, which is what incognito fields require.
 */
class PcmAudio(val samples: ShortArray, val sampleRate: Int, val channels: Int = 1) {

    val durationMillis: Long
        get() = if (sampleRate <= 0 || channels <= 0) 0L else samples.size * 1000L / (sampleRate.toLong() * channels)

    /** Overwrites the samples so nothing of the recording stays in memory. */
    fun wipe() {
        samples.fill(0)
    }

    /** Wraps the samples in a canonical 44-byte RIFF/WAVE header (PCM, 16 bits per sample). */
    fun toWav(): ByteArray {
        val dataSize = samples.size * BYTES_PER_SAMPLE
        val byteRate = sampleRate * channels * BYTES_PER_SAMPLE
        val out = ByteBuffer.allocate(HEADER_SIZE + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(HEADER_SIZE - 8 + dataSize)
        out.put("WAVE".toByteArray(Charsets.US_ASCII))
        out.put("fmt ".toByteArray(Charsets.US_ASCII))
        out.putInt(FMT_CHUNK_SIZE)
        out.putShort(FORMAT_PCM.toShort())
        out.putShort(channels.toShort())
        out.putInt(sampleRate)
        out.putInt(byteRate)
        out.putShort((channels * BYTES_PER_SAMPLE).toShort())
        out.putShort(BITS_PER_SAMPLE.toShort())
        out.put("data".toByteArray(Charsets.US_ASCII))
        out.putInt(dataSize)
        for (sample in samples) out.putShort(sample)
        return out.array()
    }

    companion object {
        const val HEADER_SIZE = 44
        const val BITS_PER_SAMPLE = 16
        const val BYTES_PER_SAMPLE = 2
        private const val FORMAT_PCM: Short = 1
        private const val FMT_CHUNK_SIZE = 16
    }
}

/** Root-mean-square of the first [count] samples, mapped into 0..1. */
fun loudness(samples: ShortArray, count: Int = samples.size): Float {
    if (count <= 0) return 0f
    var sum = 0.0
    val limit = minOf(count, samples.size)
    for (i in 0 until limit) {
        val scaled = samples[i] / Short.MAX_VALUE.toDouble()
        sum += scaled * scaled
    }
    val rms = sqrt(sum / limit)
    // Speech is usually far quieter than full scale; sqrt lifts quiet talk into a visible range.
    return sqrt(rms).toFloat().coerceIn(0f, 1f)
}
