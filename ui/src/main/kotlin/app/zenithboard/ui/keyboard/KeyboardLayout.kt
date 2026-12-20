package app.zenithboard.ui.keyboard

import app.zenithboard.core.gesture.GestureZone
import app.zenithboard.core.layout.BottomRowSpec
import app.zenithboard.core.layout.BuiltLayout
import app.zenithboard.core.layout.KeyCell
import app.zenithboard.core.layout.KeyDefinition
import app.zenithboard.core.layout.LanguagePack
import app.zenithboard.core.layout.RowDefinition

/**
 * Labels of the keys that do not type a character. Control characters are used so a
 * command can never collide with something a language pack wants to type.
 */
object CommandKeys {
    const val SHIFT = "\u0001shift"
    const val BACKSPACE = "\u0001backspace"
    const val SYMBOLS = "\u0001symbols"
    const val ENTER = "\u0001enter"
    const val SPACE = "\u0001space"
    const val ESC = "\u0001esc"
    const val TAB = "\u0001tab"
    const val CTRL = "\u0001ctrl"
    const val ALT = "\u0001alt"
    const val FN = "\u0001fn"
    const val PALETTE = "\u0001palette"
}

/** What a key does; derived from its label. */
enum class KeyKind { CHARACTER, SHIFT, BACKSPACE, SYMBOLS, ENTER, SPACE, ESC, TAB, CTRL, ALT, FN, PALETTE }

fun KeyDefinition.kind(): KeyKind = when (main) {
    CommandKeys.SHIFT -> KeyKind.SHIFT
    CommandKeys.BACKSPACE -> KeyKind.BACKSPACE
    CommandKeys.SYMBOLS -> KeyKind.SYMBOLS
    CommandKeys.ENTER -> KeyKind.ENTER
    CommandKeys.SPACE -> KeyKind.SPACE
    CommandKeys.ESC -> KeyKind.ESC
    CommandKeys.TAB -> KeyKind.TAB
    CommandKeys.CTRL -> KeyKind.CTRL
    CommandKeys.ALT -> KeyKind.ALT
    CommandKeys.FN -> KeyKind.FN
    CommandKeys.PALETTE -> KeyKind.PALETTE
    else -> KeyKind.CHARACTER
}

/** The keyboard shipped in this build. More packs arrive through [app.zenithboard.core.layout.LanguagePackParser]. */
object BuiltinLayouts {

    val english: LanguagePack by lazy {
        LanguagePack(
            id = "en_US",
            name = "English (US)",
            nativeName = "English",
            rightToLeft = false,
            digitRow = emptyList(),
            letterRows = listOf(
                RowDefinition(
                    listOf(
                        key("q", "1"), key("w", "2"), key("e", "é", "è", "ê", "ë", "3"), key("r", "4"),
                        key("t", "5"), key("y", "ý", "ÿ", "6"), key("u", "ú", "ù", "û", "ü", "7"),
                        key("i", "í", "ì", "î", "ï", "8"), key("o", "ó", "ò", "ô", "ö", "õ", "9"), key("p", "0"),
                    ),
                ),
                RowDefinition(
                    listOf(
                        key("a", "á", "à", "â", "ä", "å", "ã"), key("s", "ß", "ś", "š"), key("d"),
                        key("f"), key("g"), key("h"), key("j"), key("k"), key("l", "ł"),
                    ),
                ),
                RowDefinition(
                    listOf(key("z", "ž"), key("x"), key("c", "ç", "ć", "č"), key("v"), key("b"), key("n", "ñ", "ń"), key("m")),
                ),
            ),
            symbolRows = listOf(
                RowDefinition(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { key(it) }),
                RowDefinition(listOf("@", "#", "\$", "_", "&", "-", "+", "(", ")").map { key(it) }),
                RowDefinition(listOf("=", "*", "\"", "'", ":", ";", "!", "?", "<").map { key(it) }),
            ),
            bottomRow = BottomRowSpec(leadingKey = ",", spaceLabel = "English", trailingKey = "."),
        )
    }

    val all: List<LanguagePack> get() = listOf(english)

    private fun key(main: String, vararg longPress: String) =
        KeyDefinition(main = main, longPress = longPress.toList())
}

/**
 * Builds the rows of one page exactly as the view draws them: the letter rows get shift and
 * backspace on their last row, the symbol page keeps backspace only, and the bottom row
 * (`?123`, comma, space, period, enter) is appended in both cases.
 */
fun rowsForPage(pack: LanguagePack, symbolsPage: Boolean): List<RowDefinition> {
    val body = if (symbolsPage) pack.symbolRows else pack.letterRows
    val lastRow = body.last()
    val withBackspace = lastRow.copy(
        keys = (if (symbolsPage) emptyList() else listOf(KeyDefinition(CommandKeys.SHIFT, weight = FUNCTION_KEY_WEIGHT))) +
            lastRow.keys +
            listOf(KeyDefinition(CommandKeys.BACKSPACE, weight = FUNCTION_KEY_WEIGHT)),
    )
    return body.dropLast(1) + withBackspace + bottomRow(pack)
}

/** `,` and `.` come from the pack; the other three keys are owned by the keyboard itself. */
internal fun bottomRow(pack: LanguagePack): RowDefinition = RowDefinition(
    listOf(
        KeyDefinition(CommandKeys.SYMBOLS, weight = 1.3f),
        KeyDefinition(pack.bottomRow.leadingKey, weight = 1.0f),
        KeyDefinition(CommandKeys.SPACE, weight = 4.6f),
        KeyDefinition(pack.bottomRow.trailingKey, weight = 1.0f),
        KeyDefinition(CommandKeys.ENTER, weight = 1.5f),
    ),
)

/**
 * Prepends the number row when the setting is on. The pack's own [LanguagePack.digitRow]
 * wins (native digits for scripts that have them); packs without one get `1`-`0`. The
 * symbol page already leads with digits, so it never gets a second row.
 */
fun withDigitRow(rows: List<RowDefinition>, pack: LanguagePack, enabled: Boolean): List<RowDefinition> {
    if (!enabled) return rows
    val digits = pack.digitRow.ifEmpty { (0..9).map { it.toString() } }
    return listOf(RowDefinition(digits.map { KeyDefinition(main = it) })) + rows
}

private const val FUNCTION_KEY_WEIGHT = 1.4f

/** The key whose cell contains the point, or null in a gap. */
fun keyAt(layout: BuiltLayout, x: Float, y: Float): KeyCell? =
    layout.rows.firstNotNullOfOrNull { row -> row.firstOrNull { it.contains(x, y) } }

/**
 * The gesture zone of a point. Gaps between keys count as the area around them, so a glide
 * that slips between two letters is still a glide over the letters.
 */
fun zoneOf(layout: BuiltLayout, x: Float, y: Float): GestureZone {
    val bottomRowTop = layout.rows.last().first().top
    if (y >= bottomRowTop) {
        return if (keyAt(layout, x, y)?.definition?.kind() == KeyKind.SPACE) GestureZone.SPACE_BAR else GestureZone.OTHER
    }
    return if (keyAt(layout, x, y)?.definition?.kind() == KeyKind.BACKSPACE) GestureZone.BACKSPACE else GestureZone.LETTERS
}

/** Centre of every single-letter key, keyed by lowercase letter; what the glide decoder needs. */
fun letterCenters(layout: BuiltLayout): Map<Char, Pair<Float, Float>> {
    val centers = HashMap<Char, Pair<Float, Float>>()
    for (row in layout.rows) {
        for (cell in row) {
            val label = cell.definition.main
            if (label.length == 1 && label[0].isLetter()) centers[label[0].lowercaseChar()] = cell.centerX to cell.centerY
        }
    }
    return centers
}
