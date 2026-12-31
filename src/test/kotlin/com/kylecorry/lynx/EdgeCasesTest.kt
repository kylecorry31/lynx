package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.abs
import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.random.Random

class EdgeCasesTest {
    private fun <T> sample(generate: Random.() -> T): List<T> {
        val random = Random(1)
        return (0..<20000).map { random.generate() }
    }

    @Test
    fun wholeNumbersStayInRangeAndIncludeEdges() {
        val ranges = listOf(
            Long.MIN_VALUE..Long.MAX_VALUE, 0..Long.MAX_VALUE, Long.MIN_VALUE..-1L, -3L..200L,
            5L..5L, Long.MIN_VALUE..Long.MIN_VALUE, Long.MAX_VALUE..Long.MAX_VALUE, 100L..300L
        )
        verifyForAll(ranges) { range ->
            val numbers = anyLong(range.first, range.last)
            val values = sample { numbers.value }.toSet()
            values.all { it in range } && range.first in values && range.last in values &&
                listOf(-1L, 0L, 1L).all { it !in range || it in values }
        }
        val ints = sample { anyInt().value }
        assertTrue(ints.containsAll(listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)))
    }

    @Test
    fun longsCoverEveryBitLength() {
        val lengths = sample { anyLong(min = 0).value }.map { 64 - it.countLeadingZeroBits() }.toSet()
        assertEquals((0..63).toSet(), lengths)
    }

    @Test
    fun decimalsStayInBoundsAndIncludeEdges() {
        val doubles = sample { anyDouble(-90.0, 90.0).value }.toSet()
        assertTrue(doubles.all { it in -90.0..90.0 })
        assertTrue(doubles.containsAll(listOf(-90.0, (-90.0).nextUp(), -0.0, 0.0, 0.0.nextUp(), 45.0, 45.0.nextDown(), 90.0)))

        val floats = sample { anyFloat(-90f, 90f).value }.toSet()
        assertTrue(floats.all { it in -90f..90f })
        assertTrue(floats.containsAll(listOf(-90f, (-90f).nextUp(), -0f, 0f, 0f.nextUp(), 45f, 45f.nextDown(), 90f)))
    }

    @Test
    fun unboundedDecimalsIncludeSpecialAndEverydayValues() {
        val doubles = sample { anyDouble().value }
        assertTrue(doubles.any { it.isNaN() })
        assertTrue(doubles.containsAll(listOf(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, -Double.MAX_VALUE)))
        assertTrue(doubles.count { abs(it) < 1000 } > doubles.size / 5)

        val floats = sample { anyFloat().value }
        assertTrue(floats.any { it.isNaN() })
        assertTrue(floats.containsAll(listOf(Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.MAX_VALUE)))
    }

    @Test
    fun aBoundExcludesTheOtherInfinityAndNaN() {
        val positive = sample { anyDouble(min = 0.0).value }
        assertTrue(positive.all { it >= 0 })
        assertTrue(Double.POSITIVE_INFINITY in positive)
        assertTrue(positive.none { it.equals(-0.0) })
        assertTrue(sample { anyDouble(max = 0.0).value }.all { it <= 0 })
    }

    @Test
    fun decimalsSupportUnusualBounds() {
        val bounds = listOf(
            0.25 to 0.75, 2.0 to 2.0, 0.0 to Double.MIN_VALUE, -Double.MAX_VALUE to Double.MAX_VALUE,
            1e300 to 2e300, Double.MAX_VALUE to Double.POSITIVE_INFINITY,
            Double.POSITIVE_INFINITY to Double.POSITIVE_INFINITY
        )
        verifyForAll(bounds) { (min, max) ->
            val numbers = anyDouble(min, max)
            sample { numbers.value }.all { it in min..max }
        }
        assertTrue(sample { anyFloat(16777217f, 16777220f).value }.all { it in 16777217f..16777220f })
    }

    @Test
    fun charsIncludeOrdinaryAndAwkwardCharacters() {
        val chars = sample { anyChar().value }.toSet()
        assertTrue(chars.containsAll(listOf('a', 'z', '"', '\n', Char.MIN_VALUE, Char.MAX_VALUE)))
        assertTrue(sample { anyChar('α', 'ω').value }.all { it in 'α'..'ω' })
    }

    @Test
    fun stringsUseTheCharactersAndLengths() {
        val strings = sample { anyString(1..2, listOf("a", "🏕")).value }.toSet()
        assertEquals(setOf("a", "🏕", "aa", "a🏕", "🏕a", "🏕🏕"), strings)
        val defaults = sample { anyString().value }.joinToString("")
        assertTrue(listOf("a", "z", "%", "\"", "\n", "🏕").all { it in defaults })
        assertTrue(listOf("\u200b", "\u0301", "İ").all { it in defaults })
        val codePoints = defaults.codePoints().toArray()
        assertTrue(codePoints.any { Character.isSupplementaryCodePoint(it) && it != "🏕".codePointAt(0) })
        assertTrue(codePoints.none { it in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code })
        assertThrows<IllegalArgumentException> { anyString(characters = emptyList()) }
        assertThrows<IllegalArgumentException> { anyString(-1..1) }
    }

    @Test
    fun edgeCasesCanBeTurnedOff() {
        // A uniform value over the whole range is practically never near a bound or zero
        val ints = sample { anyInt(favorEdgeCases = false).value }
        assertTrue(ints.none { it == 0 || it == Int.MIN_VALUE || it == Int.MAX_VALUE })
        assertTrue(sample { anyByte(favorEdgeCases = false).value }.toSet().size == 256)
        assertTrue(sample { anyShort(-3, 3, favorEdgeCases = false).value }.all { it in -3..3 })
        assertTrue(sample { anyLong(favorEdgeCases = false).value }.none { it == 0L })
        assertTrue(sample { anyDouble(favorEdgeCases = false).value }.all { it.isFinite() && it != 0.0 })
        assertTrue(sample { anyFloat(favorEdgeCases = false).value }.all { it.isFinite() })
        assertEquals(setOf('a', 'b'), sample { anyChar('a', 'b', favorEdgeCases = false).value }.toSet())
    }

    @Test
    fun specialDecimalsCanBeChosen() {
        val noNaN = sample { anyDouble(allowNaN = false).value }
        assertTrue(noNaN.none { it.isNaN() } && noNaN.any { it.isInfinite() })
        val noInfinity = sample { anyDouble(allowInfinity = false).value }
        assertTrue(noInfinity.none { it.isInfinite() } && noInfinity.any { it.isNaN() })
        assertTrue(sample { anyFloat(allowNaN = false, allowInfinity = false).value }.all { it.isFinite() })
        assertTrue(sample { anyDouble(0.0, 1.0, allowNaN = true).value }.any { it.isNaN() })
        assertThrows<IllegalArgumentException> { anyDouble(min = Double.POSITIVE_INFINITY, allowInfinity = false) }
    }

    @Test
    fun nullFrequencyCanBeChosen() {
        assertTrue(sample { anyOrNull(anyInt(), nullProbability = 0.0).value }.none { it == null })
        assertTrue(sample { anyOrNull(anyInt(), nullProbability = 1.0).value }.all { it == null })
        val half = sample { anyOrNull(anyInt(), nullProbability = 0.5).value }.count { it == null }
        assertTrue(half in 9000..11000)
        assertThrows<IllegalArgumentException> { anyOrNull(anyInt(), nullProbability = 1.5) }
    }

    @Test
    fun rejectsInvalidBounds() {
        assertThrows<IllegalArgumentException> { anyInt(1, 0) }
        assertThrows<IllegalArgumentException> { anyDouble(1.0, 0.0) }
        assertThrows<IllegalArgumentException> { anyDouble(Double.NaN, 1.0) }
        assertThrows<IllegalArgumentException> { anyDouble(max = Double.NaN) }
        assertThrows<IllegalArgumentException> { anyFloat(1f, Float.NaN) }
        assertThrows<IllegalArgumentException> { anyOf<Int>() }
    }
}
