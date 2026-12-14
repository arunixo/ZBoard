package app.zenithboard.core.command

/**
 * A slash command the keyboard can execute on behalf of the user, shown in the Command
 * Palette. Commands are pure data here; what each one does on a given device is decided
 * by the [Runner] the host app supplies, which owns the Context and the editor.
 */
data class KeyboardCommand(
    /** Identifier without the leading slash, e.g. "date" for "/date". */
    val id: String,
    /** What the palette shows as the row title. */
    val label: String,
    /** One-line explanation shown under the label. */
    val hint: String,
    /** True when the command consumes the rest of the typed line as its argument. */
    val takesArgument: Boolean = false,
) {
    /** The way the user invokes the command, "/[id]". */
    val invocation: String get() = "/$id"
}

/** Executes a palette command; returns false when the device cannot honour it. */
fun interface CommandRunner {
    fun run(
        command: KeyboardCommand,
        argument: String,
    ): Boolean
}

/**
 * Searchable catalogue of the Command Palette. Ranking uses [app.zenithboard.core.text.FuzzyMatcher]
 * over the command id and its label, so "cpiy"-style typos still find "/copy".
 */
class CommandRegistry(commands: List<KeyboardCommand> = BuiltinCommands.ALL) {

    private val byId = commands.associateBy { it.id }

    /** Every known command, in display order. */
    fun all(): List<KeyboardCommand> = byId.values.toList()

    /** The command with this id, or null. */
    fun command(id: String): KeyboardCommand? = byId[id]

    /**
     * Commands matching [query]; an empty query (a bare "/" or nothing) lists the
     * catalogue from the top so the palette is browsable.
     */
    fun search(
        query: String,
        limit: Int = 6,
    ): List<KeyboardCommand> {
        val q = query.trim().removePrefix("/")
        if (q.isEmpty()) return byId.values.take(limit)
        return app.zenithboard.core.text.FuzzyMatcher
            .rank(q, byId.values.map { "${it.id} ${it.label}" }, limit)
            .mapNotNull { matched -> matched.substringBefore(' ').let(byId::get) }
    }
}

/** The built-in commands. Ids are stable across releases. */
object BuiltinCommands {
    val ALL: List<KeyboardCommand> =
        listOf(
            KeyboardCommand("date", "Insert date", "Types today's date at the cursor"),
            KeyboardCommand("time", "Insert time", "Types the current time at the cursor"),
            KeyboardCommand("copy", "Copy", "Copies the current selection"),
            KeyboardCommand("paste", "Paste", "Pastes the clipboard into the field"),
            KeyboardCommand("selectall", "Select all", "Selects everything in the field"),
            KeyboardCommand("translate", "Translate", "Dictate in either language; the overlay shows both texts"),
            KeyboardCommand("voice", "Voice typing", "Starts a dictation session"),
            KeyboardCommand("screenshot", "Screenshot", "Best-effort capture where the device supports it"),
            KeyboardCommand("open", "Open app", "Launches an installed app by package name", takesArgument = true),
        )
}
