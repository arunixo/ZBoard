package app.zenithboard.core.gesture

import app.zenithboard.core.gesture.GestureZone.BACKSPACE
import app.zenithboard.core.gesture.GestureZone.LETTERS
import app.zenithboard.core.gesture.GestureZone.SPACE_BAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeGestureDetectorTest {

    private val detector = SwipeGestureDetector()

    private fun down(x: Float, y: Float, zone: GestureZone, time: Long = 0L) =
        detector.onDown(PointerSample(x, y, time), zone)

    private fun move(x: Float, y: Float, zone: GestureZone, time: Long): GestureEvent? =
        detector.onMove(PointerSample(x, y, time), zone)

    private fun up(x: Float, y: Float, zone: GestureZone, time: Long): List<GestureEvent> =
        detector.onUp(PointerSample(x, y, time), zone)

    @Test
    fun tapOnLetterIsATap() {
        down(100f, 100f, LETTERS)
        assertNull(move(103f, 101f, LETTERS, 40))
        assertEquals(listOf(GestureEvent.Tap(LETTERS)), up(103f, 101f, LETTERS, 60))
    }

    @Test
    fun slidingOntoAnotherKeySelectsThatKey() {
        down(100f, 100f, LETTERS)
        move(118f, 100f, LETTERS, 40)
        assertEquals(listOf(GestureEvent.Tap(LETTERS)), up(121f, 100f, LETTERS, 80))
    }

    @Test
    fun quickLeftFlickOnBackspaceDeletesTheWord() {
        down(500f, 100f, BACKSPACE)
        var x = 490f
        while (x >= 430f) {
            assertNull(move(x, 101f, BACKSPACE, (500f - x).toLong() * 3))
            x -= 10f
        }
        assertEquals(listOf(GestureEvent.SwipeToDelete), up(430f, 102f, BACKSPACE, 240))
    }

    @Test
    fun slowDragOnBackspaceIsAKeyPress() {
        down(500f, 100f, BACKSPACE)
        move(470f, 100f, BACKSPACE, 500)
        assertEquals(listOf(GestureEvent.Tap(BACKSPACE)), up(440f, 100f, BACKSPACE, 900))
    }

    @Test
    fun mostlyVerticalDragOnBackspaceIsAKeyPress() {
        down(500f, 100f, BACKSPACE)
        move(480f, 140f, BACKSPACE, 60)
        assertEquals(listOf(GestureEvent.Tap(BACKSPACE)), up(460f, 180f, BACKSPACE, 120))
    }

    @Test
    fun shortDragOnBackspaceIsAKeyPress() {
        down(500f, 100f, BACKSPACE)
        move(490f, 100f, BACKSPACE, 60)
        assertEquals(listOf(GestureEvent.Tap(BACKSPACE)), up(485f, 100f, BACKSPACE, 120))
    }

    @Test
    fun spaceBarPressWithoutMovementIsATap() {
        down(200f, 300f, SPACE_BAR)
        assertEquals(listOf(GestureEvent.Tap(SPACE_BAR)), up(203f, 300f, SPACE_BAR, 80))
    }

    @Test
    fun spaceBarDragReportsCumulativeOffsetAndNoTap() {
        down(200f, 300f, SPACE_BAR)
        assertEquals(GestureEvent.SpaceBarDrag(15f), move(215f, 300f, SPACE_BAR, 30))
        assertEquals(GestureEvent.SpaceBarDrag(-10f), move(190f, 300f, SPACE_BAR, 60))
        assertTrue(up(190f, 300f, SPACE_BAR, 90).isEmpty())
    }

    @Test
    fun glideThroughSpaceBarSplitsTheStrokeIntoTwoWords() {
        down(60f, 100f, LETTERS)
        var x = 70f
        while (x <= 160f) {
            assertNull(move(x, 100f, LETTERS, x.toLong()))
            x += 10f
        }

        val toSpace = move(170f, 300f, SPACE_BAR, 200)
        assertTrue(toSpace is GestureEvent.SwipeToSpace)
        val firstTrace = (toSpace as GestureEvent.SwipeToSpace).trace
        assertEquals(11, firstTrace.size)

        while (x <= 260f) {
            assertNull(move(x, 100f, LETTERS, x.toLong()))
            x += 10f
        }
        val events = up(260f, 100f, LETTERS, 300)
        assertEquals(1, events.size)
        val secondTrace = (events.single() as GestureEvent.GlideCompleted).trace
        assertTrue(secondTrace.size >= 6)
    }

    @Test
    fun liftingOnTheSpaceBarAfterASwipeToSpaceAddsNothing() {
        down(60f, 100f, LETTERS)
        var x = 70f
        while (x <= 160f) {
            move(x, 100f, LETTERS, x.toLong())
            x += 10f
        }
        assertTrue(move(170f, 300f, SPACE_BAR, 200) is GestureEvent.SwipeToSpace)
        assertTrue(up(175f, 300f, SPACE_BAR, 240).isEmpty())
    }

    @Test
    fun slidingFromALetterOntoTheSpaceBarTypesASpace() {
        down(60f, 100f, LETTERS)
        assertNull(move(70f, 100f, LETTERS, 30))
        assertNull(move(80f, 300f, SPACE_BAR, 60))
        assertEquals(listOf(GestureEvent.Tap(SPACE_BAR)), up(82f, 300f, SPACE_BAR, 90))
    }

    @Test
    fun eventsOutsideAGestureAreIgnored() {
        assertTrue(up(10f, 10f, LETTERS, 0).isEmpty())
        assertNull(move(10f, 10f, LETTERS, 10))
    }
}
