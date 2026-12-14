package app.zenithboard.core.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRegistryTest {

    private val registry = CommandRegistry()

    @Test
    fun anEmptyQueryListsTheCatalogueFromTheTop() {
        val results = registry.search("")
        assertEquals(BuiltinCommands.ALL.take(6), results)
    }

    @Test
    fun aLeadingSlashIsStrippedBeforeMatching() {
        assertTrue(registry.search("/date").contains(registry.command("date")))
    }

    @Test
    fun aTypoStillFindsTheCommandThroughTheSubsequence() {
        assertTrue(registry.search("coy").contains(registry.command("copy")))
    }

    @Test
    fun searchMatchesLabelsToo() {
        assertTrue(registry.search("screenshot").contains(registry.command("screenshot")))
    }

    @Test
    fun gibberishFindsNothing() {
        assertEquals(emptyList<KeyboardCommand>(), registry.search("zzzzqq"))
    }

    @Test
    fun onlyTheOpenCommandTakesAnArgument() {
        assertEquals(false, registry.command("copy")!!.takesArgument)
        assertTrue(registry.command("open")!!.takesArgument)
    }

    @Test
    fun unknownIdsReturnNull() {
        assertNull(registry.command("reboot"))
    }
}
