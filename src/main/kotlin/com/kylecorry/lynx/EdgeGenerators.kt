package com.kylecorry.lynx

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.random.Random
import kotlin.random.nextLong

/** Generates an int in [range], favoring the bounds, values near zero, and small magnitudes. */
fun Random.edgeCaseInt(range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE): Int {
    return edgeCaseLong(range.first.toLong()..range.last.toLong()).toInt()
}

/** Generates a long in [range], favoring the bounds, values near zero, and small magnitudes. */
fun Random.edgeCaseLong(range: LongRange = Long.MIN_VALUE..Long.MAX_VALUE): Long {
    require(!range.isEmpty()) { "The range must not be empty" }
    // The plain choice is first because failures shrink toward it
    return when (nextInt(4)) {
        0, 1 -> nextLong(range)
        2 -> {
            // Every bit length is equally likely, unlike a uniform value, which is nearly always large
            val bits = nextInt(maxOf(bitLength(range.first), bitLength(range.last)) + 1)
            val magnitude = if (bits == 0) 0 else nextLong(0..(Long.MAX_VALUE ushr (63 - bits)))
            val value = if (range.first < 0 && nextBoolean()) magnitude.inv() else magnitude
            if (value in range) value else nextLong(range)
        }
        else -> {
            // Wrapping past the limits of a long is harmless because the results are filtered
            listOf(range.first, range.last, range.first + 1, range.last - 1, 0, 1, -1)
                .filter { it in range }
                .random(this)
        }
    }
}

/**
 * Generates a finite double from [min] to [max], inclusive, favoring the bounds, zero,
 * whole numbers, and the closest representable values to them.
 */
fun Random.edgeCaseDouble(min: Double, max: Double): Double {
    return edgeReal(min, max, { it.nextUp() }, { it.nextDown() })
}

/**
 * Generates a finite float from [min] to [max], inclusive, favoring the bounds, zero,
 * whole numbers, and the closest representable values to them.
 */
fun Random.edgeCaseFloat(min: Float, max: Float): Float {
    return edgeReal(
        min.toDouble(),
        max.toDouble(),
        { it.toFloat().nextUp().toDouble() },
        { it.toFloat().nextDown().toDouble() }
    ).toFloat().coerceIn(min, max)
}

/**
 * Generates a string by joining a number of [characters] chosen from [length], favoring the bounds.
 * Each character is a string, so it can be an emoji or a sequence such as a delimiter. The defaults
 * include those which tend to break parsers. Failures shrink toward the first character.
 */
fun Random.edgeCaseString(length: IntRange = 0..8, characters: List<String> = EDGE_CHARACTERS): String {
    require(length.first >= 0) { "The length must not be negative" }
    require(characters.isNotEmpty()) { "The characters must not be empty" }
    return List(edgeCaseInt(length)) { characters.random(this) }.joinToString("")
}

/** Generates one of the [values], each equally likely. Failures shrink toward the first. */
fun <T> Random.oneOf(vararg values: T): T {
    require(values.isNotEmpty()) { "The values must not be empty" }
    return values[nextInt(values.size)]
}

/** Generates null a quarter of the time, and otherwise a value from [generate]. */
fun <T> Random.orNull(generate: Random.() -> T): T? {
    return if (nextInt(4) == 0) null else generate()
}

private val EDGE_CHARACTERS = listOf(
    "a", "B", "1", " ", ",", ";", "\"", "'", "\\", "-", "\n", "\r", "\t", "\u0000", "é", "中", "🏕"
)

private fun Random.edgeReal(
    min: Double,
    max: Double,
    nextUp: (Double) -> Double,
    nextDown: (Double) -> Double
): Double {
    require(min.isFinite() && max.isFinite()) { "The bounds must be finite" }
    require(min <= max) { "The minimum must not be greater than the maximum" }
    if (min == max) return min
    val base = when (nextInt(4)) {
        0, 1 -> return nextDouble(min, max)
        2 -> {
            val wholeNumbers = ceil(min).toLong()..floor(max).toLong()
            if (wholeNumbers.isEmpty()) min else nextLong(wholeNumbers).toDouble().coerceIn(min, max)
        }
        else -> listOf(min, max, 0.0).filter { it in min..max }.random(this)
    }
    return listOf(base, nextUp(base), nextDown(base)).filter { it in min..max }.random(this)
}

private fun bitLength(value: Long): Int {
    return Long.SIZE_BITS - (if (value < 0) value.inv() else value).countLeadingZeroBits()
}
