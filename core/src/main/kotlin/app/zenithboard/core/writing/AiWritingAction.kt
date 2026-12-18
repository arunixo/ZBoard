package app.zenithboard.core.writing

/**
 * The writing tools the keyboard offers over a selected stretch of text. Each
 * action is one instruction to the user's own OpenAI-compatible key: the selected
 * text goes out, a rewritten version comes back, and nothing is stored either way.
 */
enum class AiWritingAction {
    /** Same meaning, clearer wording. */
    REWRITE,

    /** A formal tone. */
    FORMAL,

    /** A casual tone. */
    CASUAL,

    /** Grammar and spelling fixes only; wording stays as it is. */
    FIX,
}
