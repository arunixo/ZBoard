package app.zenithboard.core.layout

import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.asArrayOrNull
import app.zenithboard.core.json.asStringOrNull
import app.zenithboard.core.json.opt
import app.zenithboard.core.json.optArray
import app.zenithboard.core.json.optBool
import app.zenithboard.core.json.optString

class LanguagePackParseException(message: String) : RuntimeException(message)

/**
 * Parses downloadable language pack JSON documents into [LanguagePack] values.
 *
 * Compact schema (keys may be plain strings when they need no extras):
 *
 * ```json
 * {
 *   "id": "bn", "name": "Bengali", "nativeName": "বাংলা", "rtl": false,
 *   "digitRow": ["১", "২"],
 *   "rows": [ [ "ক", {"k":"খ","lp":["া"]}, ... ] ],
 *   "symbolRows": [ ... ],
 *   "bottomRow": { "left": ",", "space": "", "right": "." }
 * }
 * ```
 */
object LanguagePackParser {

    fun parse(json: String): LanguagePack = parse(MiniJson.parse(json))

    fun parse(value: JsonValue): LanguagePack {
        if (value !is JsonValue.Obj) throw LanguagePackParseException("Pack root must be a JSON object")
        val id = value.optString("id") ?: throw LanguagePackParseException("Pack is missing 'id'")
        if (id.isBlank()) throw LanguagePackParseException("Pack id must not be blank")

        val name = value.optString("name") ?: id
        val nativeName = value.optString("nativeName") ?: name
        val rtl = value.optBool("rtl")

        val digitRow = value.optArray("digitRow").mapNotNull { it.asStringOrNull() }
        val letterRows = parseRows(value.optArray("rows"), "rows")
        if (letterRows.isEmpty()) throw LanguagePackParseException("Pack '$id' has no letter rows")

        val symbolRows = parseRows(value.optArray("symbolRows"), "symbolRows")

        val bottom = value.opt("bottomRow")
        val bottomSpec = BottomRowSpec(
            leadingKey = bottom?.optString("left") ?: ",",
            spaceLabel = bottom?.optString("space") ?: "",
            trailingKey = bottom?.optString("right") ?: ".",
        )

        return LanguagePack(
            id = id,
            name = name,
            nativeName = nativeName,
            rightToLeft = rtl,
            digitRow = digitRow,
            letterRows = letterRows,
            symbolRows = symbolRows,
            bottomRow = bottomSpec,
        )
    }

    private fun parseRows(items: List<JsonValue>, field: String): List<RowDefinition> =
        items.mapIndexed { rowIndex, row ->
            val keys = row.asArrayOrNull()
                ?: throw LanguagePackParseException("$field[$rowIndex] must be an array of keys")
            if (keys.isEmpty()) throw LanguagePackParseException("$field[$rowIndex] must not be empty")
            RowDefinition(keys.mapIndexed { keyIndex, key -> parseKey(key, "$field[$rowIndex][$keyIndex]") })
        }

    private fun parseKey(item: JsonValue, location: String): KeyDefinition = when (item) {
        is JsonValue.Str -> KeyDefinition(main = item.value)
        is JsonValue.Obj -> {
            val main = item.optString("k") ?: throw LanguagePackParseException("$location is missing 'k'")
            val shift = item.optString("shift")
            val longPress = item.optArray("lp").mapNotNull { it.asStringOrNull() }
            val weight = (item.opt("w") as? JsonValue.Num)?.toDouble()?.toFloat() ?: 1f
            KeyDefinition(main = main, shift = shift, longPress = longPress, weight = weight)
        }
        else -> throw LanguagePackParseException("$location must be a string or an object")
    }
}
