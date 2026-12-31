package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DescriptionsTest {

    @Test
    fun quotesAndEscapesText() {
        assertEquals("\"a b\"", describe("a b"))
        assertEquals("\"\\\"\\\\\\n\\u0000\\u200b\\u202e\\u00a0\"", describe("\"\\\n\u0000\u200b\u202e\u00a0"))
        assertEquals("\"é中🏕\"", describe("é中🏕"))
        assertEquals("'\\''", describe('\''))
        assertEquals("\"\\ud800\"", describe("\ud800"))
    }

    @Test
    fun describesNestedValues() {
        assertEquals("[\"\", null, 1]", describe(listOf("", null, 1)))
        assertEquals("(\"a\", 'b')", describe("a" to 'b'))
        assertEquals("{\"a\"=[1]}", describe(mapOf("a" to arrayOf(1))))
    }

    @Test
    fun escapesInsideOtherValues() {
        data class Name(val value: String)
        assertEquals("Name(value=a\\u200b)", describe(Name("a\u200b")))
    }

    @Test
    fun handlesValuesWhichContainThemselves() {
        val list = mutableListOf<Any>()
        list.add(list)
        assertTrue(describe(list).contains("this Collection"))
    }

    @Test
    fun failuresUseDescriptions() {
        val error = assertThrows(AssertionError::class.java) {
            checkThat(everyValue(listOf("\u200b"))).satisfies { false }
        }
        assertEquals("Property failed for input=\"\\u200b\"", error.message)
    }
}
