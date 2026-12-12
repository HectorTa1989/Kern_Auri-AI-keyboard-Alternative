package com.kern.core.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {
    private fun bad(s: String) { try { Json.parse(s); throw AssertionError("accepted: $s") } catch (e: JsonException) { } }

    @Test fun `parses every value type`() {
        assertEquals(mapOf("a" to 1L, "b" to listOf(true, false, null), "c" to "x", "d" to 2.5), Json.parse("""{"a":1,"b":[true,false,null],"c":"x","d":2.5}"""))
        assertEquals(-12L, Json.parse("-12")); assertEquals(1500.0, Json.parse("1.5e3")); assertEquals(0L, Json.parse("0")); assertEquals(0.5, Json.parse("0.5"))
    }
    @Test fun `big integers fall back to double and scientific stays a double`() {
        assertEquals(1.0E20, Json.parse("100000000000000000000")); assertEquals(1.0E-2, Json.parse("1e-2"))
    }
    @Test fun `handles whitespace and nesting`() {
        assertEquals(listOf(listOf(listOf<Any?>())), Json.parse(" [ [ [ ] ] ] \n"))
    }
    @Test fun `unescapes strings including surrogate pairs`() {
        assertEquals("a\"b\\c/d\n\t\u00e9", Json.parse("\"a\\\"b\\\\c\\/d\\n\\t\\u00e9\""))
        assertEquals("\uD83D\uDE00", Json.parse("\"\\uD83D\\uDE00\"")); assertEquals("\uD83D\uDE00", Json.parse("\"\uD83D\uDE00\""))
    }
    @Test fun `rejects what the standard rejects`() {
        for (s in listOf("", " ", "{", "[1,]", "{\"a\":1,}", "{'a':1}", "[1 2]", "01", "-", "1.", ".5", "1e", "+1", "NaN", "Infinity", "tru", "\"abc", "\"\\x\"", "\"\\u12G4\"", "\"a\nb\"", "[1]x", "{\"a\" 1}", "{1:2}", "[,1]", "nul", "--1"))
            bad(s)
    }
    @Test fun `limits nesting depth`() {
        bad("[".repeat(100) + "]".repeat(100)); Json.parse("[".repeat(60) + "]".repeat(60))
    }
    @Test fun `writes and round trips`() {
        val v = mapOf("t" to "line\nbreak \"q\" \\ \u0001 é 👋", "n" to listOf(1L, 2.5, -3L, null, true), "m" to mapOf("k" to listOf<Any?>()))
        assertEquals(v, Json.parse(Json.write(v)))
        assertEquals("""{"a":1,"b":[1.5,"x"]}""", Json.write(linkedMapOf("a" to 1, "b" to listOf(1.5, "x"))))
        assertEquals("3", Json.write(3.0))
    }
    @Test fun `refuses to write what it cannot represent`() {
        for (v in listOf(Double.NaN, Double.POSITIVE_INFINITY, mapOf(1 to 2), Object())) try { Json.write(v); throw AssertionError("wrote $v") } catch (e: JsonException) { }
    }
    @Test fun `duplicate keys keep the last value`() { assertEquals(mapOf("a" to 2L), Json.parse("""{"a":1,"a":2}""")) }
    @Test fun `is happy with the gateway's real payloads`() {
        val m = Json.parse("""{"type":"done","usage":{"in":41,"out":38},"fallback":false,"invalid":0}""") as Map<*, *>
        assertEquals("done", m["type"]); assertEquals(38L, (m["usage"] as Map<*, *>)["out"]); assertTrue(m["fallback"] == false)
    }
}
