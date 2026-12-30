package com.kylecorry.lynx

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.CancellationException
import kotlin.math.nextDown
import kotlin.random.Random

private const val MAX_SHRINK_NANOS = 5_000_000_000L

/** A random choice and the simplest value which could have been chosen instead. */
internal class Draw(val value: Number, private val simplest: Number) {
    val decimal: BigDecimal by lazy { value.toDecimal() }
    val offset: BigDecimal by lazy { decimal - simplest.toDecimal() }

    private fun Number.toDecimal(): BigDecimal {
        return if (this is Double) BigDecimal.valueOf(this) else BigDecimal.valueOf(toLong())
    }
}

/** Random choices, grouped by the generator call which made them. */
internal typealias Draws = List<List<Draw>>

/** Records every choice made by a generator. The values are the same as using the source directly. */
internal abstract class DrawRandom : Random() {
    private val recorded = mutableListOf<Draw>()
    val draws: List<Draw> get() = recorded

    protected abstract fun whole(min: Long, max: Long, sample: Random.() -> Long): Long
    protected abstract fun real(min: Double, max: Double, sample: Random.() -> Double): Double

    private fun drawWhole(min: Long, max: Long, sample: Random.() -> Long): Long {
        val value = whole(min, max, sample)
        recorded.add(Draw(value, 0L.coerceIn(min, max)))
        return value
    }

    private fun drawReal(from: Double, until: Double, sample: Random.() -> Double): Double {
        val max = until.nextDown()
        val value = real(from, max, sample)
        recorded.add(Draw(value, 0.0.coerceIn(from, max)))
        return value
    }

    override fun nextBits(bitCount: Int): Int {
        if (bitCount == 32) return nextInt()
        return drawWhole(0, (1L shl bitCount) - 1) { nextBits(bitCount).toLong() }.toInt()
    }

    override fun nextBoolean(): Boolean = drawWhole(0, 1) { if (nextBoolean()) 1 else 0 } == 1L

    override fun nextInt(): Int {
        return drawWhole(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()) { nextInt().toLong() }.toInt()
    }

    override fun nextInt(until: Int): Int = nextInt(0, until)

    override fun nextInt(from: Int, until: Int): Int {
        requireRange(from, until)
        return drawWhole(from.toLong(), until - 1L) { nextInt(from, until).toLong() }.toInt()
    }

    override fun nextLong(): Long = drawWhole(Long.MIN_VALUE, Long.MAX_VALUE) { nextLong() }

    override fun nextLong(until: Long): Long = nextLong(0, until)

    override fun nextLong(from: Long, until: Long): Long {
        requireRange(from, until)
        return drawWhole(from, until - 1) { nextLong(from, until) }
    }

    override fun nextDouble(): Double = drawReal(0.0, 1.0) { nextDouble() }

    override fun nextDouble(until: Double): Double = nextDouble(0.0, until)

    override fun nextDouble(from: Double, until: Double): Double {
        requireRange(from, until)
        return drawReal(from, until) { nextDouble(from, until) }
    }

    private fun <T : Comparable<T>> requireRange(from: T, until: T) {
        require(from < until) { "Random range is empty: [$from, $until)." }
    }
}

internal class RecordingRandom(private val source: Random) : DrawRandom() {
    override fun whole(min: Long, max: Long, sample: Random.() -> Long) = source.sample()
    override fun real(min: Double, max: Double, sample: Random.() -> Double) = source.sample()
}

/** Repeats the given choices, adjusted to fit the requested ranges, and throws once they run out. */
internal class ReplayRandom(private val replay: List<Number>) : DrawRandom() {
    private fun next(): Number = replay.getOrNull(draws.size) ?: throw ReplayExhaustedException()
    override fun whole(min: Long, max: Long, sample: Random.() -> Long) = next().toLong().coerceIn(min, max)
    override fun real(min: Double, max: Double, sample: Random.() -> Double) = next().toDouble().coerceIn(min, max)
}

private class ReplayExhaustedException : RuntimeException(null, null, false, false)

/** A failed case. The [cause] is null when the property returned false. */
internal class Failure(val draws: Draws, val description: String, val cause: Throwable?)

/**
 * Searches for a simpler case with the same type of failure by removing choices and moving them
 * toward zero. [run] returns the failure caused by the choices, or null if there wasn't one.
 * Groups can only be removed if [canRemoveGroups] is true.
 */
internal fun shrink(
    original: Failure,
    maxShrinks: Int,
    canRemoveGroups: Boolean,
    run: (List<List<Number>>) -> Failure?
): Failure {
    return Shrinker(original, maxShrinks, canRemoveGroups, run).shrink()
}

private class Shrinker(
    private var best: Failure,
    private var remaining: Int,
    private val canRemoveGroups: Boolean,
    private val run: (List<List<Number>>) -> Failure?
) {
    private val causeType = best.cause?.javaClass
    private val start = System.nanoTime()

    private val canContinue: Boolean
        get() = remaining > 0 && System.nanoTime() - start < MAX_SHRINK_NANOS

    fun shrink(): Failure {
        do {
            val previous = best
            if (canRemoveGroups) removeGroups()
            forEachGroup(::removeDraws)
            forEachGroup(::reduceDraws)
            forEachGroup(::removeElements)
        } while (best !== previous && canContinue)
        return best
    }

    private fun removeGroups() {
        removeChunks({ best.draws.size }) { start, end -> tryDraws(values().without(start, end)) }
    }

    private fun removeDraws(group: Int) {
        removeChunks({ draws(group).size }) { start, end ->
            tryGroup(group, values(group).without(start, end))
        }
    }

    private fun reduceDraws(group: Int) {
        var index = 0
        while (index < draws(group).size && canContinue) {
            reduceDraw(group, index)
            index++
        }
    }

    private fun reduceDraw(group: Int, index: Int) {
        fun tryValue(getValue: (Draw) -> BigDecimal): Boolean {
            val draw = draws(group).getOrNull(index) ?: return false
            val value = getValue(draw)
            return value.compareTo(draw.decimal) != 0 && tryGroup(group, values(group).also { it[index] = value })
        }

        if (tryValue { it.decimal - it.offset }) return
        if (draws(group)[index].value is Double) {
            for (decimals in 0..3) {
                if (tryValue { it.decimal.setScale(decimals, RoundingMode.DOWN) }) break
            }
        }

        // Bisect toward the simplest value, using smaller steps as it gets closer to passing
        var step = draws(group).getOrNull(index)?.offset?.toBigInteger() ?: return
        while (step.signum() != 0 && canContinue) {
            step /= 2.toBigInteger()
            tryValue { it.decimal - step.toBigDecimal() }
        }
        do {
            val isReduced = tryValue {
                if (it.offset.abs() < BigDecimal.ONE) it.decimal else it.decimal - it.offset.signum().toBigDecimal()
            }
        } while (isReduced)
    }

    /** Lowers a choice, such as a list's size, while removing the choices for one of its elements. */
    private fun removeElements(group: Int) {
        var index = 0
        while (index < draws(group).size && canContinue) {
            if (!removeElement(group, index)) index++
        }
    }

    private fun removeElement(group: Int, sizeIndex: Int): Boolean {
        val size = draws(group)[sizeIndex]
        if (size.value !is Long || size.offset.signum() == 0) return false
        val smaller = size.value - size.offset.signum()
        for (length in 1..3) {
            for (start in sizeIndex + 1..draws(group).size - length) {
                if (!canContinue) return false
                val candidate = values(group).also { it[sizeIndex] = smaller }.without(start, start + length)
                if (tryGroup(group, candidate)) return true
            }
        }
        return false
    }

    private fun forEachGroup(action: (Int) -> Unit) {
        var group = 0
        while (group < best.draws.size && canContinue) {
            action(group)
            group++
        }
    }

    private fun removeChunks(size: () -> Int, remove: (start: Int, end: Int) -> Boolean) {
        var length = size()
        while (length > 0) {
            var start = 0
            while (start + length <= size() && canContinue) {
                if (!remove(start, start + length)) start += length
            }
            length /= 2
        }
    }

    private fun tryGroup(group: Int, values: List<Number>): Boolean {
        return tryDraws(values().also { it[group] = values })
    }

    private fun tryDraws(values: List<List<Number>>): Boolean {
        if (!canContinue) return false
        remaining--
        val failure = try {
            run(values)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            remaining = 0
            null
        } catch (_: Throwable) {
            // The choices don't make a valid case, or it failed in another way
            null
        }
        if (failure == null || failure.cause?.javaClass != causeType || !isSimpler(failure.draws, best.draws)) {
            return false
        }
        best = failure
        return true
    }

    private fun isSimpler(a: Draws, b: Draws): Boolean {
        if (a.size != b.size) return a.size < b.size
        val first = a.flatten()
        val second = b.flatten()
        if (first.size != second.size) return first.size < second.size
        return first.zip(second) { x, y -> x.offset.abs().compareTo(y.offset.abs()) }
            .firstOrNull { it != 0 }
            ?.let { it < 0 } ?: false
    }

    private fun draws(group: Int): List<Draw> = best.draws[group]
    private fun values(group: Int): MutableList<Number> = draws(group).mapTo(mutableListOf()) { it.value }
    private fun values(): MutableList<List<Number>> = best.draws.indices.mapTo(mutableListOf()) { values(it) }
    private fun <T> List<T>.without(start: Int, end: Int): List<T> = take(start) + drop(end)
}

internal fun isCancellation(e: Exception): Boolean = e is CancellationException || e is InterruptedException
