package app.zenithboard.core.layout

/**
 * Language-independent keyboard layout model.
 *
 * A [LanguagePack] describes rows of weighted keys; [LayoutGeometry] turns them into
 * rectangular cells for the view layer. Both are pure data so packs can be parsed,
 * validated and unit tested without a device.
 */
data class KeyDefinition(
    /** The character(s) committed on a plain tap. Exactly one code point in practice. */
    val main: String,
    /** The character(s) committed when shift is active; defaults to uppercase of main. */
    val shift: String? = null,
    /** Candidates shown in the long-press popup, first entry is the default popup pick. */
    val longPress: List<String> = emptyList(),
    /** Relative width inside its row (1 = standard letter slot). */
    val weight: Float = 1f,
)

data class RowDefinition(
    val keys: List<KeyDefinition>,
    val weight: Float = 1f,
)

/**
 * The configurable part of the stock bottom row. `?123`, the enter key and the
 * system UI chrome are owned by the app; only `, space .` comes from the pack.
 */
data class BottomRowSpec(
    val leadingKey: String = ",",
    val spaceLabel: String = "",
    val trailingKey: String = ".",
)

data class LanguagePack(
    val id: String,
    val name: String,
    val nativeName: String,
    val rightToLeft: Boolean,
    /** Optional native digit row shown above the letters. */
    val digitRow: List<String>,
    val letterRows: List<RowDefinition>,
    /** The `?123` page; falls back to the built-in English symbols when empty. */
    val symbolRows: List<RowDefinition>,
    val bottomRow: BottomRowSpec,
)

data class KeyCell(
    val definition: KeyDefinition,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x < left + width && y >= top && y < top + height
}

data class BuiltLayout(
    val rows: List<List<KeyCell>>,
    val width: Float,
    val height: Float,
)

object LayoutGeometry {

    /**
     * Lays out weighted keys into cells. Gaps are subtracted first and the remaining
     * space is distributed proportionally to the row/key weights.
     *
     * When [splitFraction] is set, every row is cut into two halves with an empty
     * [splitGap] between them (the split keyboard): each half re-normalises its own
     * keys over the space that side has, so touch targets stay rectangular and the
     * gap sits at the same x on every row.
     */
    fun build(
        rows: List<RowDefinition>,
        width: Float,
        height: Float,
        keyGap: Float,
        rowGap: Float,
        splitFraction: Float? = null,
        splitGap: Float = 0f,
    ): BuiltLayout {
        require(width > 0f && height > 0f) { "Layout area must be positive" }
        val rowWeightSum = rows.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.001f)
        val usableHeight = (height - rowGap * (rows.size - 1)).coerceAtLeast(0f)
        val split = splitFraction?.takeIf { splitGap > 0f && it in 0.1f..0.9f }
        val splitX = split?.let { (width - splitGap) * it }

        var top = 0f
        val built = ArrayList<List<KeyCell>>(rows.size)
        for (row in rows) {
            val rowHeight = usableHeight * row.weight / rowWeightSum
            val cells: List<KeyCell> =
                if (split == null || splitX == null) {
                    layRow(row.keys, x0 = 0f, areaWidth = width, keyGap = keyGap, rowHeight = rowHeight, top = top)
                } else {
                    val cut = cutIndexFor(row.keys, split)
                    val leftCells =
                        if (cut > 0) layRow(row.keys.take(cut), 0f, splitX, keyGap, rowHeight, top) else emptyList()
                    val rightCells =
                        if (cut < row.keys.size) {
                            layRow(row.keys.drop(cut), splitX + splitGap, width - splitX - splitGap, keyGap, rowHeight, top)
                        } else {
                            emptyList()
                        }
                    leftCells + rightCells
                }
            built.add(cells)
            top += rowHeight + rowGap
        }
        return BuiltLayout(built, width, height)
    }

    /** Keys for the left half: the first index whose weight reaches the fraction. */
    private fun cutIndexFor(keys: List<KeyDefinition>, fraction: Float): Int {
        if (keys.size < 2) return keys.size
        val total = keys.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.001f)
        var cumulative = 0f
        for ((index, key) in keys.withIndex()) {
            cumulative += key.weight
            if (cumulative >= fraction * total) return (index + 1).coerceIn(1, keys.size - 1)
        }
        return keys.size - 1
    }

    /** One contiguous run of keys spread over [areaWidth] starting at [x0]. */
    private fun layRow(
        keys: List<KeyDefinition>,
        x0: Float,
        areaWidth: Float,
        keyGap: Float,
        rowHeight: Float,
        top: Float,
    ): List<KeyCell> {
        if (keys.isEmpty()) return emptyList()
        val keyWeightSum = keys.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.001f)
        val usableWidth = (areaWidth - keyGap * (keys.size - 1)).coerceAtLeast(0f)
        var left = x0
        val cells = ArrayList<KeyCell>(keys.size)
        for (key in keys) {
            val keyWidth = usableWidth * key.weight / keyWeightSum
            cells.add(KeyCell(key, left, top, keyWidth, rowHeight))
            left += keyWidth + keyGap
        }
        return cells
    }
}
