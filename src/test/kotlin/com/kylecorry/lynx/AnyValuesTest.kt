package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnyValuesTest {

    @Test
    fun primitivesStayInRange() {
        checkThat(anyByte(-3, 3)).satisfies { it in -3..3 }
        checkThat(anyShort(-3, 3)).satisfies { it in -3..3 }
        checkThat(anyInt(-3, 3)).satisfies { it in -3..3 }
        checkThat(anyLong(-3, 3)).satisfies { it in -3L..3L }
        checkThat(anyFloat(-90f, 90f)).satisfies { it in -90f..90f }
        checkThat(anyDouble(-90.0, 90.0)).satisfies { it in -90.0..90.0 }
        checkThat(anyChar('a', 'f')).satisfies { it in 'a'..'f' }
    }

    @Test
    fun eachBoundCanBeGivenAlone() {
        checkThat(anyInt(min = 0)).satisfies { it >= 0 }
        checkThat(anyInt(max = 0)).satisfies { it <= 0 }
        checkThat(anyDouble(min = 0.0)).satisfies { it >= 0.0 }
    }

    @Test
    fun choicesComeFromTheValues() {
        checkThat(anyBoolean()).satisfies { it || !it }
        checkThat(anyOf("GET", "PUT", seed = 1)).satisfies { it.length == 3 }
        checkThat(anyElement(setOf(1, 2, 3))).satisfies { it in 1..3 }
        checkThat(anyString(2..4, listOf("a"))).satisfies { it in listOf("aa", "aaa", "aaaa") }
    }

    @Test
    fun collectionsHaveTheRequestedSize() {
        val small = anyInt(0, 5)
        checkThat(anyList(small, 1..3)).satisfies { list -> list.size in 1..3 && list.all { it in 0..5 } }
        checkThat(anySet(small, 2..3)).satisfies { set -> set.size in 2..3 && set.all { it in 0..5 } }
        checkThat(anyMap(small, anyBoolean(), 2..3)).satisfies { map -> map.size in 2..3 && map.keys.all { it in 0..5 } }
    }

    @Test
    fun tuplesUseEachSample() {
        checkThat(anyPair(anyOf(1), anyOf("a"))).satisfies { a, b -> a == 1 && b == "a" }
        checkThat(anyTriple(anyOf(1), anyOf("a"), anyOf(true))).satisfies { a, b, c -> a == 1 && b == "a" && c }
    }

    @Test
    fun nullableSamplesProduceBothKinds() {
        val values = mutableListOf<Int?>()
        checkThat(anyOrNull(anyInt(1, 1), seed = 1)).satisfies { values.add(it) }
        assertEquals(setOf(null, 1), values.toSet())
    }

    @Test
    fun failsWhenThereAreNotEnoughDistinctElements() {
        assertThrows(AssertionError::class.java) {
            checkThat(anySet(anyOf(1), 2..3)).satisfies { true }
        }
        assertThrows(AssertionError::class.java) {
            checkThat(anyMap(anyOf(1), anyOf(1), 2..3)).satisfies { true }
        }
    }

    @Test
    fun rejectsInvalidArguments() {
        assertThrows(IllegalArgumentException::class.java) { anyInt(1, 0) }
        assertThrows(IllegalArgumentException::class.java) { anyDouble(1.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { anyElement(emptyList<Int>()) }
    }

    @Test
    fun simplifiesFailures() {
        val number = assertThrows(AssertionError::class.java) {
            checkThat(anyInt(seed = 1)).satisfies { it < 100 }
        }
        assertTrue(number.message!!.endsWith("input=100"), number.message)

        val list = assertThrows(AssertionError::class.java) {
            checkThat(anyList(anyInt(0, 1000), seed = 1)).satisfies { it.size < 3 }
        }
        assertEquals("input=[0, 0, 0]", list.message!!.substringAfter("Simplest failure found: "))
    }
}
