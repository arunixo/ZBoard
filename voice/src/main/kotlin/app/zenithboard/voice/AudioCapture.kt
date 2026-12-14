package app.zenithboard.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Records 16 kHz mono PCM into memory for as long as the caller wants.
 *
 * Nothing here touches disk: the samples live in a list of short arrays that is
 * concatenated into the result and handed to the engine, which wipes it afterwards.
 * The loop stops within one frame (64 ms) of [stop], so cancelling a session is immediate.
 */
class AudioCapture(private val context: Context) : VoiceRecorder {

    @Volatile
    private var stopRequested = false

    override suspend fun record(shouldStop: (Float) -> Boolean, onLevel: (Float) -> Unit): PcmAudio =
        withContext(Dispatchers.IO) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                throw SpeechException(VoiceFailure.NO_PERMISSION)
            }
            val minimumBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_MASK, ENCODING)
            if (minimumBuffer <= 0) throw SpeechException(VoiceFailure.AUDIO_CAPTURE)
            val recorder = openRecorder(minimumBuffer * 2)

            stopRequested = false
            val chunks = ArrayList<ShortArray>()
            var total = 0
            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw SpeechException(VoiceFailure.AUDIO_CAPTURE)
                }
                val frame = ShortArray(FRAME_SAMPLES)
                while (!stopRequested && total < MAX_SAMPLES) {
                    val read = recorder.read(frame, 0, frame.size)
                    if (read <= 0) break
                    val level = loudness(frame, read)
                    onLevel(level)
                    chunks += frame.copyOf(read)
                    total += read
                    if (shouldStop(level)) break
                }
            } finally {
                runCatching { if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() }
                recorder.release()
            }

            val samples = ShortArray(total)
            var offset = 0
            for (chunk in chunks) {
                chunk.copyInto(samples, offset)
                offset += chunk.size
            }
            PcmAudio(samples, SAMPLE_RATE)
        }

    override fun stop() {
        stopRequested = true
    }

    private fun openRecorder(bufferSize: Int): AudioRecord {
        val recorder = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_MASK, ENCODING, bufferSize)
        } catch (denied: SecurityException) {
            throw SpeechException(VoiceFailure.NO_PERMISSION, cause = denied)
        } catch (invalid: IllegalArgumentException) {
            throw SpeechException(VoiceFailure.AUDIO_CAPTURE, cause = invalid)
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw SpeechException(VoiceFailure.AUDIO_CAPTURE)
        }
        return recorder
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 1_024
        private const val CHANNEL_MASK = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        /** Hard ceiling of one recording (60 seconds) so a forgotten session cannot grow without bound. */
        const val MAX_SAMPLES = SAMPLE_RATE * 60
    }
}
