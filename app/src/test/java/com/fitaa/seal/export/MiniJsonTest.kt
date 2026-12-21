package com.fitaa.seal.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MiniJsonTest {
    @Test fun nestedValuesRoundTrip() {
        val tree = linkedMapOf<String, Any?>(
            "a" to 1L,
            "b" to 2.5,
            "c" to listOf("x", null, true, false),
            "d" to linkedMapOf<String, Any?>("e" to "f"),
            "g" to emptyList<Any?>(),
            "h" to emptyMap<String, Any?>()
        )
        assertEquals(tree, MiniJson.parse(MiniJson.write(tree)))
    }

    @Test fun specialCharactersAreEscapedAndRestored() {
        val s = "quote \" back \\ line\nbreak\ttab \u0001 end \u00e9"
        assertEquals(s, MiniJson.parse(MiniJson.write(s)))
        assertTrue(MiniJson.write("a\nb").contains("\\n"))
    }

    @Test fun integersStayLongAndDecimalsStayDouble() {
        assertEquals(20L, MiniJson.parse("20"))
        assertEquals(20.0, MiniJson.parse("20.0"))
        assertEquals(-5L, MiniJson.parse("-5"))
        assertEquals(1.0E10, MiniJson.parse(MiniJson.write(1.0E10)))
        assertEquals(1250.5, MiniJson.parse(MiniJson.write(1250.5)))
    }

    @Test fun intIsWrittenAsANumber() {
        assertEquals("3", MiniJson.write(3))
        assertEquals("null", MiniJson.write(Double.NaN))
    }

    @Test fun unicodeEscapeIsRead() {
        assertEquals("A", MiniJson.parse("\"\\u0041\""))
    }

    @Test fun whitespaceIsIgnored() {
        assertEquals(listOf(1L, 2L), MiniJson.parse(" [ 1 , 2 ] "))
        assertNull(MiniJson.parse(" null "))
    }

    private fun assertBad(text: String) {
        try {
            MiniJson.parse(text)
            fail("should have rejected: $text")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun badInputIsRejected() {
        assertBad("")
        assertBad("{")
        assertBad("[1,")
        assertBad("{\"a\" 1}")
        assertBad("\"unterminated")
        assertBad("[1] extra")
        assertBad("tru")
        assertBad("{\"a\":1,}")
        assertBad("-")
        assertBad("\"bad \\q escape\"")
    }

    @Test fun veryDeepNestingIsRejected() {
        assertBad("[".repeat(200) + "]".repeat(200))
    }
}
