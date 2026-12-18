package app.zenithboard.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import app.zenithboard.settings.IconPackIds

/** Glyphs drawn on keys and in the tool strip. */
enum class KeyboardIcon { SHIFT, SHIFT_ON, BACKSPACE, ENTER, MICROPHONE, EMOJI, GIF, CLIPBOARD, CAMERA, SETTINGS, LANGUAGE }

/**
 * A set of key glyphs. Everything is drawn with vector primitives inside a 24x24 box, so a
 * pack is a few hundred bytes, needs no assets and scales to any key size.
 */
interface IconPack {
    val id: String

    /** Draws [icon] with [tint], scaled so that the 24x24 design box fills the current size. */
    fun DrawScope.draw(icon: KeyboardIcon, tint: Color)
}

/** Thin rounded strokes: the default look. */
object OutlineIconPack : GeometricIconPack(IconPackIds.DEFAULT, filled = false)

/** Heavy strokes and filled shapes, for users who prefer bolder keys. */
object FilledIconPack : GeometricIconPack(IconPackIds.FILLED, filled = true)

object IconPacks {
    val ALL: List<IconPack> = listOf(OutlineIconPack, FilledIconPack)

    fun byId(id: String): IconPack = ALL.firstOrNull { it.id == id } ?: OutlineIconPack
}

/**
 * Both bundled packs share one set of shapes; they differ in stroke weight and in whether
 * closed shapes are filled. The shapes are drawn from scratch for this keyboard.
 */
abstract class GeometricIconPack(override val id: String, private val filled: Boolean) : IconPack {

    override fun DrawScope.draw(icon: KeyboardIcon, tint: Color) {
        val factor = size.minDimension / VIEWPORT
        scale(factor, factor, pivot = Offset.Zero) {
            when (icon) {
                KeyboardIcon.SHIFT -> shift(tint, fill = false)
                KeyboardIcon.SHIFT_ON -> {
                    shift(tint, fill = true)
                    drawLine(tint, Offset(7f, 21.6f), Offset(17f, 21.6f), strokeWidth = THICK)
                }

                KeyboardIcon.BACKSPACE -> backspace(tint)
                KeyboardIcon.ENTER -> enter(tint)
                KeyboardIcon.MICROPHONE -> microphone(tint)
                KeyboardIcon.EMOJI -> emoji(tint)
                KeyboardIcon.GIF -> gif(tint)
                KeyboardIcon.CLIPBOARD -> clipboard(tint)
                KeyboardIcon.CAMERA -> camera(tint)
                KeyboardIcon.SETTINGS -> settings(tint)
                KeyboardIcon.LANGUAGE -> language(tint)
            }
        }
    }

    private fun DrawScope.shift(tint: Color, fill: Boolean) {
        val arrow = Path().apply {
            moveTo(12f, 3.5f)
            lineTo(21f, 13f)
            lineTo(16.6f, 13f)
            lineTo(16.6f, 19.5f)
            lineTo(7.4f, 19.5f)
            lineTo(7.4f, 13f)
            lineTo(3f, 13f)
            close()
        }
        if (fill || filled) drawPath(arrow, tint, style = Fill)
        if (!fill) drawPath(arrow, tint, style = stroke())
    }

    private fun DrawScope.backspace(tint: Color) {
        val body = Path().apply {
            moveTo(9f, 4.5f)
            lineTo(21f, 4.5f)
            lineTo(21f, 19.5f)
            lineTo(9f, 19.5f)
            lineTo(2.5f, 12f)
            close()
        }
        drawPath(body, tint, style = stroke())
        drawLine(tint, Offset(12f, 9f), Offset(18f, 15f), strokeWidth = thin())
        drawLine(tint, Offset(18f, 9f), Offset(12f, 15f), strokeWidth = thin())
    }

    private fun DrawScope.enter(tint: Color) {
        val hook = Path().apply {
            moveTo(5f, 6f)
            lineTo(5f, 12f)
            lineTo(17f, 12f)
        }
        val head = Path().apply {
            moveTo(12.5f, 7.5f)
            lineTo(17f, 12f)
            lineTo(12.5f, 16.5f)
        }
        drawPath(hook, tint, style = stroke())
        drawPath(head, tint, style = stroke())
        drawLine(tint, Offset(19.5f, 5f), Offset(19.5f, 19f), strokeWidth = stroke().width)
    }

    private fun DrawScope.microphone(tint: Color) {
        val capsule = CornerRadius(2.6f, 2.6f)
        val capsuleStyle = if (filled) Fill else stroke()
        drawRoundRect(tint, topLeft = Offset(9.4f, 3f), size = Size(5.2f, 11.5f), cornerRadius = capsule, style = capsuleStyle)
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(5.8f, 8f),
            size = Size(12.4f, 11f),
            style = stroke(),
        )
        drawLine(tint, Offset(12f, 19f), Offset(12f, 21.3f), strokeWidth = thin())
        drawLine(tint, Offset(8.8f, 21.3f), Offset(15.2f, 21.3f), strokeWidth = thin())
    }

    private fun DrawScope.emoji(tint: Color) {
        // The face stays an outline in both packs; only the stroke weight changes.
        drawOval(tint, topLeft = Offset(3f, 3.5f), size = Size(18f, 18f), style = stroke())
        drawCircle(tint, radius = 1.2f, center = Offset(8.6f, 10f))
        drawCircle(tint, radius = 1.2f, center = Offset(15.4f, 10f))
        drawArc(
            color = tint,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(6.6f, 8.5f),
            size = Size(10.8f, 9f),
            style = stroke(),
        )
    }

    private fun DrawScope.gif(tint: Color) {
        drawRoundRect(tint, topLeft = Offset(3f, 5.5f), size = Size(18f, 13f), cornerRadius = CornerRadius(3f, 3f), style = stroke())
        // "G": a broken ring; "I": a stem; "F": a stem with two arms.
        drawArc(
            tint,
            startAngle = 40f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(5.2f, 9.2f),
            size = Size(5.6f, 5.6f),
            style = stroke(),
        )
        drawLine(tint, Offset(12.3f, 9.4f), Offset(12.3f, 14.6f), strokeWidth = thin())
        drawLine(tint, Offset(15.6f, 9.4f), Offset(15.6f, 14.6f), strokeWidth = thin())
        drawLine(tint, Offset(15.6f, 9.4f), Offset(18.8f, 9.4f), strokeWidth = thin())
        drawLine(tint, Offset(15.6f, 12f), Offset(18.2f, 12f), strokeWidth = thin())
    }

    private fun DrawScope.clipboard(tint: Color) {
        // The board, the spring clip on top of it, and two lines of the sheet inside.
        drawRoundRect(
            tint,
            topLeft = Offset(4f, 5f),
            size = Size(16f, 16f),
            cornerRadius = CornerRadius(2.5f, 2.5f),
            style = stroke(),
        )
        drawRoundRect(
            tint,
            topLeft = Offset(8.5f, 2.8f),
            size = Size(7f, 4.6f),
            cornerRadius = CornerRadius(1.6f, 1.6f),
            style = stroke(),
        )
        drawLine(tint, Offset(7.5f, 12f), Offset(16.5f, 12f), strokeWidth = thin())
        drawLine(tint, Offset(7.5f, 16f), Offset(13.5f, 16f), strokeWidth = thin())
    }

    private fun DrawScope.camera(tint: Color) {
        // The body, the viewfinder bump on top, and the lens in the middle.
        drawRoundRect(
            tint,
            topLeft = Offset(2.5f, 6.5f),
            size = Size(19f, 13.5f),
            cornerRadius = CornerRadius(2.5f, 2.5f),
            style = stroke(),
        )
        drawRoundRect(
            tint,
            topLeft = Offset(8f, 4f),
            size = Size(6.5f, 3f),
            cornerRadius = CornerRadius(1.2f, 1.2f),
            style = stroke(),
        )
        drawCircle(tint, radius = 3.4f, center = Offset(12f, 13.4f), style = stroke())
    }

    private fun DrawScope.settings(tint: Color) {
        for (y in floatArrayOf(7f, 12f, 17f)) drawLine(tint, Offset(4f, y), Offset(20f, y), strokeWidth = thin())
        val knobs = listOf(Offset(15f, 7f), Offset(9f, 12f), Offset(17f, 17f))
        for (knob in knobs) {
            if (filled) {
                drawCircle(tint, radius = 2.1f, center = knob)
            } else {
                drawCircle(tint, radius = 2.1f, center = knob, style = stroke())
            }
        }
    }

    private fun DrawScope.language(tint: Color) {
        drawOval(tint, topLeft = Offset(3f, 3f), size = Size(18f, 18f), style = stroke())
        drawOval(tint, topLeft = Offset(7.2f, 3f), size = Size(9.6f, 18f), style = stroke())
        drawLine(tint, Offset(3f, 12f), Offset(21f, 12f), strokeWidth = thin())
        drawLine(tint, Offset(4.6f, 7.5f), Offset(19.4f, 7.5f), strokeWidth = thin())
        drawLine(tint, Offset(4.6f, 16.5f), Offset(19.4f, 16f), strokeWidth = thin())
    }

    private fun stroke() = Stroke(width = if (filled) 2.6f else 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private fun thin() = if (filled) 2.4f else 1.5f

    companion object {
        const val VIEWPORT = 24f
        private const val THICK = 2.8f
    }
}

/** Draws [icon] from [iconPack] at the standard key glyph size. */
@Composable
fun KeyIcon(
    icon: KeyboardIcon,
    tint: Color,
    iconPack: IconPack,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(22.dp)) {
        with(iconPack) { draw(icon, tint) }
    }
}
