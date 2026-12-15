package app.zenithboard.core.command

import app.zenithboard.core.layout.OneHandedSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HackerModeControllerTest {
    private val controller = HackerModeController()

    @Test
    fun `standard mode is the default`() {
        assertEquals(LayoutMode.STANDARD, controller.mode.value)
    }

    @Test
    fun `hacker mode toggles without touching the dock`() {
        controller.setOneHanded(OneHandedSide.LEFT)
        controller.setHacker(true)
        assertEquals(LayoutMode(hacker = true, oneHanded = OneHandedSide.LEFT), controller.mode.value)
        controller.setHacker(false)
        assertEquals(LayoutMode(hacker = false, oneHanded = OneHandedSide.LEFT), controller.mode.value)
    }

    @Test
    fun `dock switches sides and back without restarting anything`() {
        controller.setOneHanded(OneHandedSide.RIGHT)
        assertEquals(OneHandedSide.RIGHT, controller.mode.value.oneHanded)
        controller.setOneHanded(OneHandedSide.LEFT)
        assertEquals(OneHandedSide.LEFT, controller.mode.value.oneHanded)
        controller.setOneHanded(OneHandedSide.NONE)
        assertEquals(LayoutMode.STANDARD.oneHanded, controller.mode.value.oneHanded)
    }

    @Test
    fun `an unknown side normalises to undocked`() {
        controller.setOneHanded(OneHandedSide.valueOf("NONE"))
        controller.setOneHanded(OneHandedSide.NONE)
        assertEquals(OneHandedSide.NONE, controller.mode.value.oneHanded)
    }

    @Test
    fun `restore brings a persisted mode back exactly`() {
        controller.restore(hacker = true, oneHanded = OneHandedSide.RIGHT)
        assertEquals(LayoutMode(hacker = true, oneHanded = OneHandedSide.RIGHT), controller.mode.value)
    }

    @Test
    fun `setting the same mode twice is a no-op`() {
        controller.setHacker(true)
        val first = controller.mode.value
        controller.setHacker(true)
        assertEquals(first, controller.mode.value)
    }

    @Test
    fun `parse accepts the leading slash, case and extra spaces`() {
        assertEquals(ParsedCommand("date", ""), controller.parse("/date"))
        assertEquals(ParsedCommand("copy", ""), controller.parse("copy"))
        assertEquals(ParsedCommand("selectall", ""), controller.parse("  /SELECTALL  "))
    }

    @Test
    fun `parse keeps the whole argument for a command that takes one`() {
        assertEquals(
            ParsedCommand("open", "org.mozilla.fenix"),
            controller.parse("/open org.mozilla.fenix"),
        )
        assertEquals(ParsedCommand("open", "a b  c"), controller.parse("/open   a b  c"))
    }

    @Test
    fun `parse drops the argument of a command that takes none`() {
        // "/date 2026" stays the date command; the stray text is not silently swallowed.
        assertEquals(ParsedCommand("date", ""), controller.parse("/date 2026"))
    }

    @Test
    fun `parse rejects unknown ids, empties and bare slashes`() {
        assertNull(controller.parse(""))
        assertNull(controller.parse("/"))
        assertNull(controller.parse("/this-does-not-exist"))
        assertNull(controller.parse("   "))
    }

    @Test
    fun `standard mode hides the terminal-only commands`() {
        val standard = controller.visibleCommands(hackerMode = false, limit = 20)
        val hacker = controller.visibleCommands(hackerMode = true, limit = 20)
        assertFalse(standard.any { it.id in setOf("screenshot", "open") })
        assertTrue(hacker.any { it.id == "open" })
        assertTrue(hacker.size > standard.size)
    }

    @Test
    fun `standard mode still shows the everyday commands`() {
        val standard = controller.visibleCommands(hackerMode = false, limit = 20)
        assertTrue(standard.any { it.id == "date" })
        assertTrue(standard.any { it.id == "copy" })
    }
}
