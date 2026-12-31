package com.kylecorry.lynx

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.random.Random
import kotlin.random.nextLong

// How values are chosen by the any functions. Failures shrink toward the first branch of each choice.

/** An int in [range], favoring the bounds, values near zero, and small magnitudes. */
internal fun Random.edgeCaseInt(range: IntRange): Int {
    return edgeCaseLong(range.first.toLong()..range.last.toLong()).toInt()
}

/** A long in [range], favoring the bounds, values near zero, and small magnitudes. */
internal fun Random.edgeCaseLong(range: LongRange): Long {
    require(!range.isEmpty()) { "The range must not be empty" }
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
            val edges = listOf(range.first, range.last, range.first + 1, range.last - 1, 0, 1, -1)
                .filter { it in range }
            edges[nextInt(edges.size)]
        }
    }
}

/**
 * A number from [min] to [max], inclusive, favoring the bounds, zero, whole numbers, their closest
 * representable values, and everyday magnitudes. See anyFloat for the options.
 *
 * [largest] is the largest finite value of the type, and [nextUp] and [nextDown] step through its values.
 */
internal fun Random.edgeCaseReal(
    min: Double,
    max: Double,
    largest: Double,
    allowNaN: Boolean,
    allowInfinity: Boolean,
    favorEdgeCases: Boolean,
    nextUp: (Double) -> Double,
    nextDown: (Double) -> Double
): Double {
    if (favorEdgeCases) {
        val special = buildList {
            if (allowInfinity && max == Double.POSITIVE_INFINITY) add(Double.POSITIVE_INFINITY)
            if (allowInfinity && min == Double.NEGATIVE_INFINITY) add(Double.NEGATIVE_INFINITY)
            if (allowNaN) add(Double.NaN)
        }
        // The last choice, so that failures shrink toward finite numbers
        if (special.isNotEmpty() && nextInt(10) == 9) return special[nextInt(special.size)]
    }
    if (min == max) return min

    val low = min.coerceIn(-largest, largest)
    val high = max.coerceIn(-largest, largest)
    if (low == high) return low
    if (!favorEdgeCases) return nextDouble(low, high)
    val base = when (nextInt(4)) {
        0 -> return nextDouble(low, high)
        1 -> {
            // Every binary exponent is equally likely, unlike a uniform value over a wide range
            val magnitude = nextDouble(1.0, 2.0) * 2.0.pow(nextInt(-16, 64))
            val value = if (low < 0 && nextBoolean()) -magnitude else magnitude
            return if (value in low..high) value else nextDouble(low, high)
        }
        2 -> {
            val wholeNumbers = ceil(low).toLong()..floor(high).toLong()
            if (wholeNumbers.isEmpty()) low else edgeCaseLong(wholeNumbers).toDouble().coerceIn(low, high)
        }
        else -> {
            val zeros = if (low < 0) listOf(0.0, -0.0) else listOf(0.0)
            val edges = (listOf(low, high) + zeros).filter { it in low..high }
            edges[nextInt(edges.size)]
        }
    }
    val neighbors = listOf(base, nextUp(base), nextDown(base)).filter { it in low..high }
    return neighbors[nextInt(neighbors.size)]
}

/** Letters first, so that failures shrink toward 'a'. */
internal val PRINTABLE_CHARACTERS: List<Char> =
    (('a'..'z') + ('A'..'Z') + ('0'..'9') + (' '..'~')).distinct()

/** Characters which tend to break text handling, along with a few ordinary ones. */
internal val EDGE_CHARACTERS = listOf(
    "a", "B", "1", " ", ",", ";", "\"", "'", "\\", "-", "\n", "\r", "\t", "\u0000", "é", "中", "🏕",
    // Non-breaking space, line separator, zero width space, byte order mark
    "\u00a0", "\u2028", "\u200b", "\ufeff",
    // Combining accent, right-to-left override, right-to-left letter
    "\u0301", "\u202e", "א",
    // Characters with unusual casing, and a digit outside ASCII
    "ß", "İ", "ı", "٣"
)

/**
 * One character of a string: usually printable ASCII, often from [EDGE_CHARACTERS], and sometimes another
 * code point from the first two planes, which hold nearly all text and emoji. Higher planes are mostly
 * unassigned. It is never an unpaired surrogate.
 */
internal fun Random.textCharacter(): String {
    return when (nextInt(8)) {
        in 0..4 -> PRINTABLE_CHARACTERS[nextInt(PRINTABLE_CHARACTERS.size)].toString()
        5, 6 -> EDGE_CHARACTERS[nextInt(EDGE_CHARACTERS.size)]
        else -> {
            val index = nextInt(TEXT_CODE_POINTS - SURROGATE_COUNT)
            val codePoint = if (index < Char.MIN_SURROGATE.code) index else index + SURROGATE_COUNT
            String(Character.toChars(codePoint))
        }
    }
}

private const val TEXT_CODE_POINTS = 0x20000
private val SURROGATE_COUNT = Char.MAX_SURROGATE - Char.MIN_SURROGATE + 1

private fun bitLength(value: Long): Int {
    return Long.SIZE_BITS - (if (value < 0) value.inv() else value).countLeadingZeroBits()
}
