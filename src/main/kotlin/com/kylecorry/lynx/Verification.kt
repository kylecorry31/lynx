package com.kylecorry.lynx

import kotlin.random.Random

internal fun <T> verifyForAll(domain: Iterable<T>, property: (T) -> Boolean) {
    val values = domain.iterator()
    require(values.hasNext()) { "The domain must not be empty" }
    var checked = false
    while (values.hasNext()) {
        val value = values.next()
        try {
            verifyCase({ "input=${describe(value)}" }) { property(value) }
            checked = true
        } catch (_: AssumptionFailed) {
            // The input doesn't apply
        }
    }
    if (!checked) throw AssertionError("Property was not checked because assume skipped every input")
}

internal fun <A, B> verifyForAll(first: Iterable<A>, second: Iterable<B>, property: (A, B) -> Boolean) {
    val secondValues = second.toList()
    // A sequence, so that the pairs are made as they are checked
    val pairs = first.asSequence().flatMap { a -> secondValues.asSequence().map { b -> a to b } }
    verifyForAll(pairs.asIterable()) { (a, b) -> property(a, b) }
}

internal fun <S> verifyInvariant(initial: S, successors: (S) -> Iterable<S>, invariant: (S) -> Boolean) {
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
            "path=${path.asReversed().joinToString(" -> ") { describe(it) }}"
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

internal fun <M, S, O> verifyStateMachine(
    depth: Int,
    model: () -> M,
    system: () -> S,
    operations: (M) -> Iterable<O>,
    step: (M, S, O) -> Boolean
) {
    require(depth > 0) { "Depth must be positive" }

    fun operationsAfter(history: List<O>, expected: M): List<O> {
        return withContextOnFailure({ "operations=${describe(history)}, generating operations" }) {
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
                verifyCase({ "step=${index + 1}, operations=${describe(history.take(index + 1))}" }) {
                    step(expected, actual, operation)
                }
            }
            if (history.size < depth) {
                pending.addLast(history to operationsAfter(history, expected))
            }
        }
    }
}

internal fun <T> checkProperty(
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
        return findFailure({ listOf(draws.draws) }, { "input=${describe(value)}" }) { property(value) }
    }

    val required = scaleIterations(iterations)
    val maxAttempts = required.toLong() * MAX_ATTEMPTS_PER_ITERATION
    var checked = 0
    var attempt = 0L
    while (checked < required) {
        if (attempt == maxAttempts) {
            throw AssertionError(
                "assume skipped too many inputs for seed=$actualSeed, " +
                        "only $checked of $required were checked in $maxAttempts attempts"
            )
        }
        attempt++
        val context = "seed=$actualSeed, iteration=$attempt"
        val draws = RecordingRandom(random)
        val failure: Failure?
        try {
            val value = withContextOnFailure({ "$context, generating input" }) { draws.generate() }
            failure = check(draws, value)
        } catch (_: AssumptionFailed) {
            continue
        }
        checked++
        if (failure == null) continue
        val simplest = shrink(failure, maxShrinks, canRemoveGroups = false) { groups ->
            val replay = ReplayRandom(groups.single())
            check(replay, replay.generate())
        }
        throw createError(context, failure, simplest)
    }
}

internal fun <M, S, O> checkStateMachine(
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
            val failure = findFailure({ draws }, { "step=${index + 1}, operations=${describe(history)}" }) {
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

internal const val DEFAULT_MAX_SHRINKS = 1000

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
