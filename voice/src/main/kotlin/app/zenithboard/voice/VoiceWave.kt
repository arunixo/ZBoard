package app.zenithboard.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * The animated loudness bar shown while the keyboard listens.
 *
 * Each bar follows the microphone level through a short tween, and a sine wave running
 * across the bars keeps them moving while speech is steady; in silence the wave collapses
 * to a flat line. The drawing is a single Canvas pass with no per-frame allocations.
 */
@Composable
fun VoiceWave(level: Float, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val smooth by animateFloatAsState(targetValue = level.coerceIn(0f, 1f), animationSpec = tween(LEVEL_TWEEN_MS), label = "level")
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(WAVE_PERIOD_MS, easing = LinearEasing)),
        label = "phase",
    )
    val barColor = if (color == Color.Unspecified) Color(0xFF1A73E8) else color

    Canvas(modifier = modifier.fillMaxWidth().height(WAVE_HEIGHT)) {
        val slot = size.width / BAR_COUNT
        val barWidth = slot * 0.5f
        for (i in 0 until BAR_COUNT) {
            val envelope = sin(i * PI / (BAR_COUNT - 1)).toFloat()
            val oscillation = 0.55f + 0.45f * sin(phase * 2f * PI.toFloat() + i * 0.6f)
            val barHeight = (size.height * (REST_FRACTION + (1f - REST_FRACTION) * smooth) * oscillation * envelope)
                .coerceAtLeast(barWidth)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(i * slot + (slot - barWidth) / 2f, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/**
 * Everything the keyboard shows on top of its keys during a voice session: the wave while
 * listening, a progress bar while transcribing, and a short notice for a failure.
 */
@Composable
fun VoiceOverlay(
    state: VoiceState,
    level: Float,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Color(0xFF1F1F24),
    content: Color = Color.White,
    accent: Color = Color(0xFF8AB4F8),
) {
    when (state) {
        VoiceState.Idle -> Unit
        VoiceState.Listening -> Sheet(modifier, container) {
            Text(text = "Listening", color = content, modifier = Modifier.padding(bottom = 8.dp))
            VoiceWave(level = level, color = accent)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = content) }
                TextButton(onClick = onStop) { Text("Done", color = accent) }
            }
        }

        VoiceState.Processing -> Sheet(modifier, container) {
            Text(text = "Transcribing", color = content, modifier = Modifier.padding(bottom = 8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent, trackColor = content.copy(alpha = 0.2f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = content) }
            }
        }

        is VoiceState.Finished -> Unit
        is VoiceState.Failed -> Sheet(modifier, container) {
            Text(text = failureMessage(state.failure), color = content, textAlign = TextAlign.Center)
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Dismiss", color = accent) }
        }
    }
}

/** One short sentence per failure; never contains anything that was said. */
fun failureMessage(failure: VoiceFailure): String = when (failure) {
    VoiceFailure.NO_PERMISSION -> "Microphone access is off. Allow it for ZenithBoard to use voice typing."
    VoiceFailure.UNAVAILABLE -> "This device has no speech recognizer available."
    VoiceFailure.NETWORK_BLOCKED -> "Cloud voice is off here. Use on-device mode or allow cloud voice for this field."
    VoiceFailure.AUDIO_CAPTURE -> "The microphone could not be opened."
    VoiceFailure.SERVICE_ERROR -> "Speech could not be transcribed. Try again."
    VoiceFailure.NO_SPEECH -> "Nothing was heard."
}

@Composable
private fun Sheet(
    modifier: Modifier,
    container: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(container, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

private const val BAR_COUNT = 24
private val WAVE_HEIGHT = 56.dp
private const val WAVE_PERIOD_MS = 1_200
private const val LEVEL_TWEEN_MS = 90
private const val REST_FRACTION = 0.14f
