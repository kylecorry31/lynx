package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.random.Random

class EdgeGeneratorsTest {
    private fun <T> sample(generate: Random.() -> T): Set<T> {
        val random = Random(1)
        return (0..<20000).map { random.generate() }.toSet()
    }

    @Test
    fun wholeNumbersStayInRangeAndIncludeEdges() {
        val ranges = listOf(
            Long.MIN_VALUE..Long.MAX_VALUE, 0..Long.MAX_VALUE, Long.MIN_VALUE..-1L, -3L..200L,
            5L..5L, Long.MIN_VALUE..Long.MIN_VALUE, Long.MAX_VALUE..Long.MAX_VALUE, 100L..300L
        )
        verifyForAll(ranges) { range ->
            val values = sample { edgeCaseLong(range) }
            values.all { it in range } && range.first in values && range.last in values &&
                listOf(-1L, 0L, 1L).all { it !in range || it in values }
        }
        val ints = sample { edgeCaseInt(-90..90) }
        assertTrue(ints.all { it in -90..90 } && ints.containsAll(listOf(-90, -89, -1, 0, 1, 89, 90)))
        assertTrue(sample { edgeCaseInt() }.containsAll(listOf(Int.MIN_VALUE, 0, Int.MAX_VALUE)))
    }

    @Test
    fun longsCoverEveryBitLength() {
        val lengths = sample { edgeCaseLong(0..Long.MAX_VALUE) }.map { 64 - it.countLeadingZeroBits() }.toSet()
        assertEquals((0..63).toSet(), lengths)
    }

    @Test
    fun realNumbersStayInRangeAndIncludeEdges() {
        val doubles = sample { edgeCaseDouble(-90.0, 90.0) }
        assertTrue(doubles.all { it in -90.0..90.0 })
        assertTrue(doubles.containsAll(listOf(-90.0, (-90.0).nextUp(), 0.0, 0.0.nextUp(), 45.0, 45.0.nextDown(), 90.0)))

        val floats = sample { edgeCaseFloat(-90f, 90f) }
        assertTrue(floats.all { it in -90f..90f })
        assertTrue(floats.containsAll(listOf(-90f, (-90f).nextUp(), 0f, 0f.nextUp(), 45f, 45f.nextDown(), 90f)))
    }

    @Test
    fun realNumbersSupportUnusualRanges() {
        val ranges = listOf(
            0.25 to 0.75, 2.0 to 2.0, 0.0 to Double.MIN_VALUE,
            -Double.MAX_VALUE to Double.MAX_VALUE, 1e300 to 2e300
        )
        verifyForAll(ranges) { (min, max) -> sample { edgeCaseDouble(min, max) }.all { it in min..max } }
        assertTrue(sample { edgeCaseFloat(-Float.MAX_VALUE, Float.MAX_VALUE) }.all { it.isFinite() })
        assertTrue(sample { edgeCaseFloat(16777217f, 16777220f) }.all { it in 16777217f..16777220f })
    }

    @Test
    fun stringsUseTheCharactersAndLengths() {
        val strings = sample { edgeCaseString(1..2, listOf("a", "🏕")) }
        assertEquals(setOf("a", "🏕", "aa", "a🏕", "🏕a", "🏕🏕"), strings)
        assertTrue("" in sample { edgeCaseString() })
        assertThrows<IllegalArgumentException> { Random.edgeCaseString(characters = emptyList()) }
        assertThrows<IllegalArgumentException> { Random.edgeCaseString(-1..1) }
    }

    @Test
    fun oneOfIncludesEveryValue() {
        assertEquals(setOf("a", "b", "c"), sample { oneOf("a", "b", "c") })
        assertThrows<IllegalArgumentException> { Random.oneOf<Int>() }
    }

    @Test
    fun orNullIncludesNullAndValues() {
        assertEquals(setOf(null, 7), sample { orNull { 7 } })
    }

    @Test
    fun rejectsInvalidRanges() {
        assertThrows<IllegalArgumentException> { Random.edgeCaseInt(1..0) }
        assertThrows<IllegalArgumentException> { Random.edgeCaseDouble(1.0, 0.0) }
        assertThrows<IllegalArgumentException> { Random.edgeCaseFloat(0f, Float.POSITIVE_INFINITY) }
        assertThrows<IllegalArgumentException> { Random.edgeCaseDouble(Double.NaN, 1.0) }
    }
}
