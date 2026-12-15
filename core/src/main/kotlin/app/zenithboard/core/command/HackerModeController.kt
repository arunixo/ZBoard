package app.zenithboard.core.command

import app.zenithboard.core.layout.OneHandedSide
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The keyboard's layout mode, as the Hacker Mode controller sees it.
 *
 * Hacker mode and the one-handed dock are orthogonal: a terminal user can dock the
 * keyboard to the right edge and still have the function row. [hacker] turns the
 * function row on, [oneHanded] selects the dock; [Standard] is both off.
 */
data class LayoutMode(
    val hacker: Boolean = false,
    val oneHanded: OneHandedSide = OneHandedSide.NONE,
) {
    companion object {
        val STANDARD = LayoutMode()
    }
}

/**
 * One parsed command line from the palette: the command's id and, when the command
 * takes one, the rest of the line as its argument ("/open org.mozilla.fennec").
 */
data class ParsedCommand(
    val id: String,
    val argument: String,
)

/**
 * The owner of Hacker Mode's two switches and the Command Palette's input grammar.
 *
 * The controller is pure Kotlin: no Android types, no Context. The service wires its
 * outputs to the live controller's UI configuration and to [CommandExecutor]; that keeps
 * every rule here testable on the JVM, and a mode change never restarts the service —
 * it is a state update the running composition reacts to, exactly like a key press.
 */
class HackerModeController(private val registry: CommandRegistry = CommandRegistry()) {

    private val _mode = MutableStateFlow(LayoutMode.STANDARD)

    /** The current layout mode; the UI configuration is derived from it. */
    val mode: StateFlow<LayoutMode> = _mode.asStateFlow()

    /** Turns the Hacker Mode function row (and its sticky modifiers) on or off. */
    fun setHacker(enabled: Boolean) {
        val current = _mode.value
        if (current.hacker == enabled) return
        _mode.value = current.copy(hacker = enabled)
    }

    /**
     * Docks the keyboard to one side, or undocks it. An unknown side from an old settings
     * document normalises to undocked instead of producing a dock with no edge.
     */
    fun setOneHanded(side: OneHandedSide) {
        val normalised = if (side == OneHandedSide.LEFT || side == OneHandedSide.RIGHT) side else OneHandedSide.NONE
        val current = _mode.value
        if (current.oneHanded == normalised) return
        _mode.value = current.copy(oneHanded = normalised)
    }

    /** Restores the mode from persisted settings (developer mode + one-handed side). */
    fun restore(hacker: Boolean, oneHanded: OneHandedSide) {
        _mode.value = LayoutMode(hacker = hacker, oneHanded = normalise(oneHanded))
    }

    private fun normalise(side: OneHandedSide): OneHandedSide =
        if (side == OneHandedSide.LEFT || side == OneHandedSide.RIGHT) side else OneHandedSide.NONE

    /**
     * Parses a line typed into the palette: "copy", "/copy", "open firefox" all resolve
     * against the registry; the leading slash is optional and case is ignored. An unknown
     * id returns null so the palette keeps its text instead of closing on a typo. The
     * argument is only captured for commands that take one, so "/date 2026" stays the
     * date command with the stray text rejected rather than silently swallowed.
     */
    fun parse(line: String): ParsedCommand? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val withoutSlash = trimmed.removePrefix("/")
        val parts = withoutSlash.split(WHITESPACE, limit = 2)
        val id = parts.first().lowercase()
        val command = registry.command(id) ?: return null
        val argument = if (command.takesArgument && parts.size > 1) parts[1].trim() else ""
        return ParsedCommand(id = id, argument = argument)
    }

    /**
     * The commands that make sense right now. The palette lists everything in Hacker
     * Mode; in Standard mode the terminal-only entries are hidden so a mainstream user
     * never meets a command row they did not ask for.
     */
    fun visibleCommands(hackerMode: Boolean, limit: Int = 6): List<KeyboardCommand> =
        registry
            .all()
            .filter { hackerMode || it.id !in HACKER_ONLY }
            .take(limit)

    private companion object {
        val WHITESPACE = Regex("\\s+")

        /** Commands that only mean something with the function row present. */
        val HACKER_ONLY = setOf("screenshot", "open")
    }
}
