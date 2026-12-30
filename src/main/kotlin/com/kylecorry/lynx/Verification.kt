package com.kylecorry.lynx

import kotlin.random.Random

/** Checks every value in a finite, nonempty domain, stopping at the first counterexample. */
fun <T> verifyForAll(domain: Iterable<T>, property: (T) -> Boolean) {
    val values = domain.iterator()
    require(values.hasNext()) { "The domain must not be empty" }
    while (values.hasNext()) {
        val value = values.next()
        verifyCase({ "input=$value" }) { property(value) }
    }
}

/** Checks every pair of values from two finite, nonempty domains, stopping at the first counterexample. */
fun <A, B> verifyForAll(first: Iterable<A>, second: Iterable<B>, property: (A, B) -> Boolean) {
    val secondValues = second.toList()
    verifyForAll(first.flatMap { a -> secondValues.map { b -> a to b } }) { (a, b) -> property(a, b) }
}

/**
 * Checks the invariant on every state reachable from [initial], including [initial] itself.
 * The reachable graph must be finite. States must have stable equality and hash codes,
 * and equal states must have equivalent successors. Failures include a shortest path.
 */
fun <S> verifyInvariant(initial: S, successors: (S) -> Iterable<S>, invariant: (S) -> Boolean) {
    val parents = mutableMapOf(initial to initial)
    val pending = ArrayDeque<S>()
    pending.addLast(initial)
    while (pending.isNotEmpty()) {
        val state = pending.removeFirst()
        val describePath = {
            val path = mutableListOf(state)
            while (path.last() != initial) {
                path.add(parents.getValue(path.last()))
            }
            "path=${path.asReversed().joinToString(" -> ")}"
        }
        verifyCase(describePath) { invariant(state) }

        withContextOnFailure({ "${describePath()}, generating successors" }) {
            for (next in successors(state)) {
                if (next !in parents) {
                    parents[next] = state
                    pending.addLast(next)
                }
            }
        }
    }
}

/**
 * Checks every sequence of up to [depth] operations against a fresh model and system. The number of
 * sequences grows exponentially with the depth. Shorter sequences are checked first, so a failure
 * has as few operations as possible.
 *
 * [operations] returns the finite operations available for the current model, and may return none to
 * end the sequence. Operations are reused with other instances of the model and system, so they must
 * not hold state from either. [step] applies the operation to both and returns whether they agree,
 * and must be deterministic.
 */
fun <M, S, O> verifyStateMachine(
    depth: Int,
    model: () -> M,
    system: () -> S,
    operations: (M) -> Iterable<O>,
    step: (M, S, O) -> Boolean
) {
    require(depth > 0) { "Depth must be positive" }

    fun operationsAfter(history: List<O>, expected: M): List<O> {
        return withContextOnFailure({ "operations=$history, generating operations" }) {
            operations(expected).toList()
        }
    }

    // Each entry is a sequence which passed and the operations which can follow it
    val pending = ArrayDeque<Pair<List<O>, List<O>>>()
    val initial = operationsAfter(emptyList(), withContextOnFailure({ "creating model" }, model))
    require(initial.isNotEmpty()) { "The initial model must have at least one operation" }
    pending.addLast(emptyList<O>() to initial)

    while (pending.isNotEmpty()) {
        val (prefix, nextOperations) = pending.removeFirst()
        for (next in nextOperations) {
            val history = prefix + next
            val expected = withContextOnFailure({ "creating model" }, model)
            val actual = withContextOnFailure({ "creating system" }, system)
            history.forEachIndexed { index, operation ->
                verifyCase({ "step=${index + 1}, operations=${history.take(index + 1)}" }) {
                    step(expected, actual, operation)
                }
            }
            if (history.size < depth) {
                pending.addLast(history to operationsAfter(history, expected))
            }
        }
    }
}

/**
 * Samples [generate] using a seeded random stream. Replay a failure with the reported seed.
 *
 * A failing input is simplified by rerunning [generate] and [property] up to [maxShrinks] times,
 * so both should be deterministic. Use 0 to only report the original input.
 *
 * The lynx.seed and lynx.iterations.multiplier system properties override [seed] and scale [iterations].
 */
fun <T> checkProperty(
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    generate: Random.() -> T,
    maxShrinks: Int = DEFAULT_MAX_SHRINKS,
    property: (T) -> Boolean
) {
    require(iterations > 0) { "Iterations must be positive" }
    require(maxShrinks >= 0) { "Max shrinks must not be negative" }
    val actualSeed = overrideSeed(seed)
    val random = Random(actualSeed)

    fun check(draws: DrawRandom, value: T): Failure? {
        return findFailure({ listOf(draws.draws) }, { "input=$value" }) { property(value) }
    }

    repeat(scaleIterations(iterations)) { index ->
        val context = "seed=$actualSeed, iteration=${index + 1}"
        val draws = RecordingRandom(random)
        val value = withContextOnFailure({ "$context, generating input" }) { draws.generate() }
        val failure = check(draws, value) ?: return@repeat
        val simplest = shrink(failure, maxShrinks, canRemoveGroups = false) { groups ->
            val replay = ReplayRandom(groups.single())
            check(replay, replay.generate())
        }
        throw createError(context, failure, simplest)
    }
}

/**
 * Runs independent sequences of [steps] operations against a fresh model and system.
 * [generate] may inspect the current model. [step] applies the operation to both and
 * returns whether they agree. Replay a failure with the same seed and sequence length.
 *
 * A failing sequence is simplified by running up to [maxShrinks] other sequences, so all of
 * the functions should be deterministic. Use 0 to only report the original sequence.
 *
 * The lynx.seed and lynx.iterations.multiplier system properties override [seed] and scale [iterations].
 */
fun <M, S, O> checkStateMachine(
    iterations: Int = 100,
    steps: Int = 50,
    seed: Int = Random.nextInt(),
    model: () -> M,
    system: () -> S,
    generate: Random.(M) -> O,
    maxShrinks: Int = DEFAULT_MAX_SHRINKS,
    step: (M, S, O) -> Boolean
) {
    require(iterations > 0) { "Iterations must be positive" }
    require(steps > 0) { "Steps must be positive" }
    require(maxShrinks >= 0) { "Max shrinks must not be negative" }
    val actualSeed = overrideSeed(seed)
    val random = Random(actualSeed)

    fun runSequence(context: String, length: Int, randomForStep: (Int) -> DrawRandom): Failure? {
        val expected = withContextOnFailure({ context }, model)
        val actual = withContextOnFailure({ context }, system)
        val history = mutableListOf<O>()
        val draws = mutableListOf<List<Draw>>()
        repeat(length) { index ->
            val stepRandom = randomForStep(index)
            val operation = withContextOnFailure({ "$context, step=${index + 1}, generating operation" }) {
                stepRandom.generate(expected)
            }
            history.add(operation)
            draws.add(stepRandom.draws)
            val failure = findFailure({ draws }, { "step=${index + 1}, operations=$history" }) {
                step(expected, actual, operation)
            }
            if (failure != null) return failure
        }
        return null
    }

    repeat(scaleIterations(iterations)) { iteration ->
        val context = "seed=$actualSeed, iteration=${iteration + 1}"
        val failure = runSequence(context, steps) { RecordingRandom(random) } ?: return@repeat
        val simplest = shrink(failure, maxShrinks, canRemoveGroups = true) { groups ->
            runSequence(context, groups.size) { ReplayRandom(groups[it]) }
        }
        throw createError(context, failure, simplest)
    }
}

private const val DEFAULT_MAX_SHRINKS = 1000

private fun overrideSeed(seed: Int): Int {
    return when (val override = System.getProperty("lynx.seed")) {
        null -> seed
        "random" -> Random.nextInt()
        else -> requireNotNull(override.toIntOrNull()) { "lynx.seed must be an integer or random" }
    }
}

private fun scaleIterations(iterations: Int): Int {
    val override = System.getProperty("lynx.iterations.multiplier") ?: return iterations
    val multiplier = override.toIntOrNull()
    require(multiplier != null && multiplier > 0) { "lynx.iterations.multiplier must be a positive integer" }
    return (iterations.toLong() * multiplier).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

private inline fun findFailure(draws: () -> Draws, description: () -> String, property: () -> Boolean): Failure? {
    val cause = try {
        if (property()) return null
        null
    } catch (e: AssertionError) {
        e
    } catch (e: Exception) {
        if (isCancellation(e)) throw e
        e
    }
    return Failure(draws(), description(), cause)
}

private fun createError(context: String, failure: Failure, simplest: Failure): AssertionError {
    val verb = if (failure.cause is Exception) "threw" else "failed"
    var message = "Property $verb for $context, ${failure.description}"
    if (simplest !== failure) {
        message += "\nSimplest failure found: ${simplest.description}"
        simplest.cause?.let { message += " ($it)" }
    }
    return AssertionError(message, failure.cause)
}

private inline fun verifyCase(context: () -> String, property: () -> Boolean) {
    if (!withContextOnFailure(context, property)) {
        throw AssertionError("Property failed for ${context()}")
    }
}

private inline fun <T> withContextOnFailure(context: () -> String, block: () -> T): T {
    return try {
        block()
    } catch (e: AssertionError) {
        throw AssertionError("Property failed for ${context()}", e)
    } catch (e: Exception) {
        if (isCancellation(e)) throw e
        throw AssertionError("Property threw for ${context()}", e)
    }
}
