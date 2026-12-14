package app.zenithboard.core.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MiniJsonTest {

    @Test
    fun parsesNestedObjectWithAllValueKinds() {
        val json = """
            {"id":"bn","name":"Bengali","nativeName":"বাংলা","rtl":false,
             "digitRow":["১","২"],
             "rows":[["ক",{"k":"খ","lp":["া"]}]],
             "weight":1.5,"missing":null}
        """.trimIndent()
        val value = MiniJson.parse(json)

        assertTrue(value is JsonValue.Obj)
        assertEquals("bn", value.optString("id"))
        assertEquals("Bengali", value.optString("name"))
        assertEquals("বাংলা", value.optString("nativeName"))
        assertEquals(false, value.optBool("rtl"))
        assertEquals(listOf("১", "২"), value.optArray("digitRow").mapNotNull { it.asStringOrNull() })
        assertEquals(1.5, (value.opt("weight") as JsonValue.Num).toDouble(), 1e-9)
        // An explicit JSON null is a present field holding JsonValue.Null.
        assertTrue(value.opt("missing") is JsonValue.Null)
        assertNull(value.opt("neverDeclared"))
        assertNull(value.optString("neverDeclared"))
        assertEquals(0, value.optArray("doesNotExist").size)

        val key = value.optArray("rows")[0].asArrayOrNull()!![1]
        assertEquals("খ", key.optString("k"))
        assertEquals(listOf("া"), key.optArray("lp").mapNotNull { it.asStringOrNull() })
    }

    @Test
    fun handlesEscapesAndUnicode() {
        val parsed = MiniJson.parse("""{"s":"a\"b\\c\n\u0995"}""")
        assertEquals("a\"b\\c\nক", parsed.optString("s"))
    }

    @Test
    fun roundTripsThroughWrite() {
        val value = MiniJson.parse("""{"a":[1,2,3],"b":{"c":"x"},"d":true,"e":null}""")
        val written = MiniJson.write(value)
        val reparsed = MiniJson.parse(written)
        assertEquals(written, MiniJson.write(reparsed))
    }

    @Test
    fun parsesNegativeAndExponentNumbers() {
        val value = MiniJson.parse("""{"a":-12,"b":1.5e3,"c":-2.5E-2}""")
        assertEquals(-12L, (value.opt("a") as JsonValue.Num).toLong())
        assertEquals(1500.0, (value.opt("b") as JsonValue.Num).toDouble(), 1e-9)
        assertEquals(-0.025, (value.opt("c") as JsonValue.Num).toDouble(), 1e-9)
    }

    @Test
    fun numbersMayArriveInQuotes() {
        val value = MiniJson.parse("""{"width":"200","height":" 100 ","label":"wide","blank":"","count":3}""")

        // Several web APIs quote their numbers; the accessors should not care.
        assertEquals(200L, value.optNum("width"))
        assertEquals(100L, value.optNum("height"))
        assertEquals(3L, value.optNum("count"))
        assertEquals(-1L, value.optNum("label", -1L))
        assertEquals(-1L, value.optNum("blank", -1L))
        assertEquals(-1L, value.optNum("absent", -1L))
    }

    @Test
    fun rejectsBrokenDocuments() {
        val broken = listOf(
            "{} trailing",
            "{\"n\":1.}",
            "{\"a\":}",
            "[1,2",
            "\"unterminated",
            "{\"a\":1,}",
        )
        for (text in broken) {
            try {
                MiniJson.parse(text)
                fail("Expected JsonParseException for: $text")
            } catch (expected: JsonParseException) {
                assertTrue(expected.position >= 0)
            }
        }
    }
}
