package app.zenithboard.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardHistoryTest {

    @Test
    fun newestCopyComesFirst() {
        val history = ClipboardHistory()
        history.record("first")
        history.record("second")
        history.record("third")
        assertEquals(listOf("third", "second", "first"), history.snapshot())
    }

    @Test
    fun reCopiedTextMovesToFrontInsteadOfDuplicating() {
        val history = ClipboardHistory()
        history.record("alpha")
        history.record("beta")
        history.record("alpha")
        assertEquals(listOf("alpha", "beta"), history.snapshot())
    }

    @Test
    fun oldestEntriesFallOffAtCapacity() {
        val history = ClipboardHistory(capacity = 3)
        for (i in 1..5) history.record("clip-$i")
        assertEquals(listOf("clip-5", "clip-4", "clip-3"), history.snapshot())
    }

    @Test
    fun blankTextIsIgnored() {
        val history = ClipboardHistory()
        history.record("   ")
        history.record("\n\t")
        assertTrue(history.snapshot().isEmpty())
    }

    @Test
    fun oversizedEntriesAreTruncatedToTheCap() {
        val history = ClipboardHistory(maxEntryChars = 10)
        history.record("x".repeat(1_000))
        assertEquals(listOf("x".repeat(10)), history.snapshot())
    }

    @Test
    fun clearDropsEverything() {
        val history = ClipboardHistory()
        history.record("one")
        history.record("two")
        history.clear()
        assertTrue(history.snapshot().isEmpty())
    }

    @Test
    fun snapshotIsIndependentOfTheStore() {
        val history = ClipboardHistory()
        history.record("kept")
        val copy = history.snapshot().toMutableList()
        copy.add("never stored")
        history.record("newer")
        assertEquals(listOf("newer", "kept"), history.snapshot())
        assertEquals(listOf("kept", "never stored"), copy)
    }
}
