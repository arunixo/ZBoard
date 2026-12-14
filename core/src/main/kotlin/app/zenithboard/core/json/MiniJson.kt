package app.zenithboard.core.json

/**
 * Minimal, dependency-free JSON value tree.
 *
 * The keyboard must stay small and license-clean (Apache-2.0 only), so instead of
 * pulling a third-party JSON artifact the parser is hand-rolled here and unit tested
 * against the exact shapes used by language packs, themes and cloud API responses.
 */
sealed interface JsonValue {

    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue

    data class Num(val raw: String) : JsonValue {
        fun toDouble(): Double = raw.toDouble()
        fun toLong(): Long = raw.toLongOrNull() ?: raw.toDouble().toLong()
    }

    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

class JsonParseException(message: String, val position: Int) :
    RuntimeException("$message (at character $position)")

object MiniJson {

    /** Parses a complete JSON document. Throws [JsonParseException] on malformed input. */
    fun parse(text: String): JsonValue {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.atEnd()) throw parser.fail("Trailing content after JSON value")
        return value
    }

    /** Serializes a value tree back to compact JSON. */
    fun write(value: JsonValue): String {
        val sb = StringBuilder()
        writeValue(value, sb)
        return sb.toString()
    }

    private fun writeValue(value: JsonValue, sb: StringBuilder) {
        when (value) {
            is JsonValue.Null -> sb.append("null")
            is JsonValue.Bool -> sb.append(if (value.value) "true" else "false")
            is JsonValue.Num -> sb.append(value.raw)
            is JsonValue.Str -> writeString(value.value, sb)
            is JsonValue.Arr -> {
                sb.append('[')
                value.items.forEachIndexed { index, item ->
                    if (index > 0) sb.append(',')
                    writeValue(item, sb)
                }
                sb.append(']')
            }
            is JsonValue.Obj -> {
                sb.append('{')
                value.fields.entries.forEachIndexed { index, entry ->
                    if (index > 0) sb.append(',')
                    writeString(entry.key, sb)
                    sb.append(':')
                    writeValue(entry.value, sb)
                }
                sb.append('}')
            }
        }
    }

    private fun writeString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {

        var pos = 0

        fun atEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos] in " \t\n\r") pos++
        }

        fun fail(message: String) = JsonParseException(message, pos)

        fun parseValue(): JsonValue {
            skipWhitespace()
            if (atEnd()) throw fail("Unexpected end of input")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                else ->
                    if (c == '-' || c.isDigit())
                        parseNumber()
                    else
                        throw fail("Unexpected character '$c'")
            }
        }

        private fun expect(c: Char) {
            if (atEnd() || src[pos] != c) throw fail("Expected '$c'")
            pos++
        }

        private fun peek(): Char {
            if (atEnd()) throw fail("Unexpected end of input")
            return src[pos]
        }

        private fun parseObject(): JsonValue {
            expect('{')
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return JsonValue.Obj(fields)
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw fail("Expected string key in object")
                val key = parseString()
                skipWhitespace()
                expect(':')
                fields[key] = parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(fields)
                    }
                    else -> throw fail("Expected ',' or '}' in object")
                }
            }
        }

        private fun parseArray(): JsonValue {
            expect('[')
            val items = ArrayList<JsonValue>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return JsonValue.Arr(items)
            }
            while (true) {
                items.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(items)
                    }
                    else -> throw fail("Expected ',' or ']' in array")
                }
            }
        }

        // The escape-sequence state machine nests four loops deep by nature; splitting it
        // across functions would hide the single grammar it implements.
        @Suppress("NestedBlockDepth")
        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw fail("Unterminated string")
                when (val c = src[pos]) {
                    '"' -> {
                        pos++
                        return sb.toString()
                    }
                    '\\' -> {
                        pos++
                        if (atEnd()) throw fail("Unterminated escape sequence")
                        when (val e = src[pos]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 >= src.length) throw fail("Incomplete unicode escape")
                                val hex = src.substring(pos + 1, pos + 5)
                                val code = hex.toIntOrNull(16) ?: throw fail("Invalid unicode escape \\u$hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw fail("Invalid escape '\\$e'")
                        }
                        pos++
                    }
                    else -> {
                        if (c.code < 0x20) throw fail("Unescaped control character in string")
                        sb.append(c)
                        pos++
                    }
                }
            }
        }

        private fun parseNumber(): JsonValue {
            val start = pos
            if (peek() == '-') pos++
            if (atEnd() || !src[pos].isDigit()) throw fail("Invalid number")
            while (!atEnd() && src[pos].isDigit()) pos++
            if (!atEnd() && src[pos] == '.') {
                pos++
                if (atEnd() || !src[pos].isDigit()) throw fail("Invalid number fraction")
                while (!atEnd() && src[pos].isDigit()) pos++
            }
            if (!atEnd() && (src[pos] == 'e' || src[pos] == 'E')) {
                pos++
                if (!atEnd() && (src[pos] == '+' || src[pos] == '-')) pos++
                if (atEnd() || !src[pos].isDigit()) throw fail("Invalid number exponent")
                while (!atEnd() && src[pos].isDigit()) pos++
            }
            return JsonValue.Num(src.substring(start, pos))
        }

        private fun parseLiteral(literal: String, value: JsonValue): JsonValue {
            if (pos + literal.length > src.length || src.substring(pos, pos + literal.length) != literal) {
                throw fail("Invalid literal, expected '$literal'")
            }
            pos += literal.length
            return value
        }
    }
}

// ---------------------------------------------------------------------------
// Convenience accessors used by the pack / theme / API response parsers.
// ---------------------------------------------------------------------------

fun JsonValue.opt(key: String): JsonValue? = (this as? JsonValue.Obj)?.fields?.get(key)

fun JsonValue.optString(key: String): String? = (opt(key) as? JsonValue.Str)?.value

fun JsonValue.optStringOr(key: String, default: String): String = optString(key) ?: default

fun JsonValue.optBool(key: String, default: Boolean = false): Boolean =
    (opt(key) as? JsonValue.Bool)?.value ?: default

/** Reads a number, also when an API sent it in quotes ("200"); [default] covers everything else. */
fun JsonValue.optNum(key: String, default: Long = 0): Long = when (val value = opt(key)) {
    is JsonValue.Num -> value.toLong()
    is JsonValue.Str -> value.value.trim().toLongOrNull() ?: default
    else -> default
}

fun JsonValue.optArray(key: String): List<JsonValue> = (opt(key) as? JsonValue.Arr)?.items ?: emptyList()

fun JsonValue.asStringOrNull(): String? = (this as? JsonValue.Str)?.value

fun JsonValue.asObjectOrNull(): Map<String, JsonValue>? = (this as? JsonValue.Obj)?.fields

fun JsonValue.asArrayOrNull(): List<JsonValue>? = (this as? JsonValue.Arr)?.items
