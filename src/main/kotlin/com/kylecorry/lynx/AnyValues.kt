package com.kylecorry.lynx

import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.random.Random
import kotlin.random.nextLong

// Shorthands for anyValue. They sample their inputs and favor edge cases, so they don't check every value.
// See anyValue for iterations, seed, and maxShrinks.
// Set favorEdgeCases to false to pick every number or char with equal likelihood instead.

/** Any boolean. */
fun anyBoolean(
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Boolean, (Boolean) -> Boolean> {
    return anyValue(iterations, seed, maxShrinks) { nextBoolean() }
}

/** Any byte from [min] to [max], inclusive. */
fun anyByte(
    min: Byte = Byte.MIN_VALUE,
    max: Byte = Byte.MAX_VALUE,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Byte, (Byte) -> Boolean> {
    requireBounds(min, max)
    return anyValue(iterations, seed, maxShrinks) {
        if (favorEdgeCases) edgeCaseInt(min..max).toByte() else nextLong(min.toLong()..max.toLong()).toByte()
    }
}

/** Any short from [min] to [max], inclusive. */
fun anyShort(
    min: Short = Short.MIN_VALUE,
    max: Short = Short.MAX_VALUE,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Short, (Short) -> Boolean> {
    requireBounds(min, max)
    return anyValue(iterations, seed, maxShrinks) {
        if (favorEdgeCases) edgeCaseInt(min..max).toShort() else nextLong(min.toLong()..max.toLong()).toShort()
    }
}

/** Any int from [min] to [max], inclusive. */
fun anyInt(
    min: Int = Int.MIN_VALUE,
    max: Int = Int.MAX_VALUE,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Int, (Int) -> Boolean> {
    requireBounds(min, max)
    return anyValue(iterations, seed, maxShrinks) {
        if (favorEdgeCases) edgeCaseInt(min..max) else nextLong(min.toLong()..max.toLong()).toInt()
    }
}

/** Any long from [min] to [max], inclusive. */
fun anyLong(
    min: Long = Long.MIN_VALUE,
    max: Long = Long.MAX_VALUE,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Long, (Long) -> Boolean> {
    requireBounds(min, max)
    return anyValue(iterations, seed, maxShrinks) {
        if (favorEdgeCases) edgeCaseLong(min..max) else nextLong(min..max)
    }
}

/**
 * Any float from [min] to [max], inclusive.
 *
 * [allowInfinity] permits an infinity which is a bound, as the default bounds are. [allowNaN] permits
 * NaN, and defaults to true only when neither side is bounded. If [favorEdgeCases] is false, only
 * finite values are picked, with equal likelihood over the range.
 */
fun anyFloat(
    min: Float = Float.NEGATIVE_INFINITY,
    max: Float = Float.POSITIVE_INFINITY,
    allowNaN: Boolean = min == Float.NEGATIVE_INFINITY && max == Float.POSITIVE_INFINITY,
    allowInfinity: Boolean = true,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Float, (Float) -> Boolean> {
    require(!min.isNaN() && !max.isNaN()) { "The bounds must not be NaN" }
    requireBounds(min, max)
    require(allowInfinity || (min != Float.POSITIVE_INFINITY && max != Float.NEGATIVE_INFINITY)) {
        "The bounds only allow infinity"
    }
    return anyValue(iterations, seed, maxShrinks) {
        edgeCaseReal(
            min.toDouble(),
            max.toDouble(),
            Float.MAX_VALUE.toDouble(),
            allowNaN,
            allowInfinity,
            favorEdgeCases,
            { it.toFloat().nextUp().toDouble() },
            { it.toFloat().nextDown().toDouble() }
        ).toFloat().coerceIn(min, max)
    }
}

/** Any double from [min] to [max], inclusive. The options are the same as for [anyFloat]. */
fun anyDouble(
    min: Double = Double.NEGATIVE_INFINITY,
    max: Double = Double.POSITIVE_INFINITY,
    allowNaN: Boolean = min == Double.NEGATIVE_INFINITY && max == Double.POSITIVE_INFINITY,
    allowInfinity: Boolean = true,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Double, (Double) -> Boolean> {
    require(!min.isNaN() && !max.isNaN()) { "The bounds must not be NaN" }
    requireBounds(min, max)
    require(allowInfinity || (min != Double.POSITIVE_INFINITY && max != Double.NEGATIVE_INFINITY)) {
        "The bounds only allow infinity"
    }
    return anyValue(iterations, seed, maxShrinks) {
        edgeCaseReal(
            min,
            max,
            Double.MAX_VALUE,
            allowNaN,
            allowInfinity,
            favorEdgeCases,
            { it.nextUp() },
            { it.nextDown() }
        )
    }
}

/**
 * Any char from [min] to [max], inclusive, favoring the bounds, printable ASCII, and characters which
 * tend to break parsers. Unpaired surrogates are included if they are in bounds.
 */
fun anyChar(
    min: Char = Char.MIN_VALUE,
    max: Char = Char.MAX_VALUE,
    favorEdgeCases: Boolean = true,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Char, (Char) -> Boolean> {
    requireBounds(min, max)
    val printable = PRINTABLE_CHARACTERS.filter { it in min..max }
    val special = EDGE_CHARACTERS.mapNotNull { it.singleOrNull() }.filter { it in min..max }
    return anyValue(iterations, seed, maxShrinks) {
        if (!favorEdgeCases) return@anyValue nextInt(min.code, max.code + 1).toChar()
        val preferred = when (nextInt(4)) {
            0 -> printable
            1 -> special
            else -> emptyList()
        }
        if (preferred.isEmpty()) edgeCaseInt(min.code..max.code).toChar() else preferred[nextInt(preferred.size)]
    }
}

/**
 * Any string made by joining a number of [characters] chosen from [length], favoring the bounds. Each
 * character is a string, so it can be an emoji or a sequence such as a delimiter.
 *
 * By default, they are mostly printable ASCII and characters which tend to break text handling, along
 * with other Unicode code points. Some take two chars, so the string's length can exceed [length].
 * Failures shrink toward the first of the [characters], or 'a' by default.
 */
fun anyString(
    length: IntRange = 0..8,
    characters: List<String>? = null,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<String, (String) -> Boolean> {
    require(length.first >= 0) { "The length must not be negative" }
    require(characters == null || characters.isNotEmpty()) { "The characters must not be empty" }
    return anyValue(iterations, seed, maxShrinks) {
        List(edgeCaseInt(length)) {
            if (characters == null) textCharacter() else characters[nextInt(characters.size)]
        }.joinToString("")
    }
}

/** Any one of the [values], such as anyOf("GET", "PUT"). */
fun <T> anyOf(
    vararg values: T,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<T, (T) -> Boolean> {
    require(values.isNotEmpty()) { "The values must not be empty" }
    return anyValue(iterations, seed, maxShrinks) { values[nextInt(values.size)] }
}

/** Any element of [elements], which must not be empty. */
fun <T> anyElement(
    elements: Iterable<T>,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<T, (T) -> Boolean> {
    val values = elements.toList()
    require(values.isNotEmpty()) { "The elements must not be empty" }
    return anyValue(iterations, seed, maxShrinks) { values[nextInt(values.size)] }
}

/**
 * Any value from one of the [choices], which are pairs of a weight and a sample. A choice with twice
 * the weight is picked twice as often. Failures shrink toward the first, so put the simplest one there.
 */
fun <T> anyWeighted(
    vararg choices: Pair<Int, Sample<out T, *>>,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<T, (T) -> Boolean> {
    require(choices.isNotEmpty()) { "The choices must not be empty" }
    require(choices.all { it.first > 0 }) { "The weights must be positive" }
    val total = choices.sumOf { it.first.toLong() }
    return anyValue(iterations, seed, maxShrinks) {
        var remaining = nextLong(total)
        val choice = choices.first { (weight, _) ->
            remaining -= weight
            remaining < 0
        }
        choice.second.value
    }
}

/** Any value from [sample], or null with a chance of [nullProbability], from 0 to 1. */
fun <T> anyOrNull(
    sample: Sample<T, *>,
    nullProbability: Double = 0.25,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<T?, (T?) -> Boolean> {
    require(nullProbability in 0.0..1.0) { "The null probability must be from 0 to 1" }
    return anyValue(iterations, seed, maxShrinks) {
        if (nextDouble() < nullProbability) null else sample.generate(this)
    }
}

/** Any list of values from [element], with a size in [size]. */
fun <T> anyList(
    element: Sample<T, *>,
    size: IntRange = 0..8,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<List<T>, (List<T>) -> Boolean> {
    require(size.first >= 0) { "The size must not be negative" }
    return anyValue(iterations, seed, maxShrinks) { List(edgeCaseInt(size)) { element.generate(this) } }
}

/**
 * Any set of values from [element], with a size in [size]. The set can be smaller than the size chosen
 * if [element] repeats itself, but not smaller than the minimum, which fails the check instead.
 */
fun <T> anySet(
    element: Sample<T, *>,
    size: IntRange = 0..8,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Set<T>, (Set<T>) -> Boolean> {
    require(size.first >= 0) { "The size must not be negative" }
    return anyValue(iterations, seed, maxShrinks) {
        val target = edgeCaseInt(size)
        val set = mutableSetOf<T>()
        var repeats = 0
        while (set.size < target && repeats < MAX_REPEATS) {
            if (!set.add(element.generate(this))) repeats++
        }
        check(set.size >= size.first) { "Could not generate ${size.first} distinct elements" }
        set
    }
}

/**
 * Any map of keys from [key] to values from [value], with a size in [size]. The size follows the same
 * rules as [anySet], applied to the keys.
 */
fun <K, V> anyMap(
    key: Sample<K, *>,
    value: Sample<V, *>,
    size: IntRange = 0..8,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Map<K, V>, (Map<K, V>) -> Boolean> {
    require(size.first >= 0) { "The size must not be negative" }
    return anyValue(iterations, seed, maxShrinks) {
        val target = edgeCaseInt(size)
        val map = mutableMapOf<K, V>()
        var repeats = 0
        while (map.size < target && repeats < MAX_REPEATS) {
            val nextKey = key.generate(this)
            if (nextKey in map) repeats++ else map[nextKey] = value.generate(this)
        }
        check(map.size >= size.first) { "Could not generate ${size.first} distinct keys" }
        map
    }
}

/** Any pair of a value from [first] and one from [second]. */
fun <A, B> anyPair(
    first: Sample<A, *>,
    second: Sample<B, *>,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Pair<A, B>, (A, B) -> Boolean> {
    val pairs = anyValue(iterations, seed, maxShrinks) { first.generate(this) to second.generate(this) }
    return Sample(pairs.generate) { property -> pairs.verify { (a, b) -> property(a, b) } }
}

/** Any triple of a value from each of [first], [second], and [third]. */
fun <A, B, C> anyTriple(
    first: Sample<A, *>,
    second: Sample<B, *>,
    third: Sample<C, *>,
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS
): Sample<Triple<A, B, C>, (A, B, C) -> Boolean> {
    val triples = anyValue(iterations, seed, maxShrinks) {
        Triple(first.generate(this), second.generate(this), third.generate(this))
    }
    return Sample(triples.generate) { property -> triples.verify { (a, b, c) -> property(a, b, c) } }
}

private const val MAX_REPEATS = 100

private fun <T : Comparable<T>> requireBounds(min: T, max: T) {
    require(min <= max) { "The minimum must not be greater than the maximum" }
}
