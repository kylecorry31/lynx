package com.kylecorry.lynx

import kotlin.random.Random

/** Every value in [domain]. */
fun <T> forAll(domain: Iterable<T>): ForAll<T> = ForAll(domain)

/** Every pair of values from [first] and [second]. */
fun <A, B> forAll(first: Iterable<A>, second: Iterable<B>): ForAllPairs<A, B> = ForAllPairs(first, second)

/** Every state reachable from [from] by following [via], including [from] itself. */
fun <S> forAllReachable(from: S, via: (S) -> Iterable<S>): ForAllReachable<S> = ForAllReachable(from, via)

/** Random values from [generate]. See [ForRandom.holds] for the options. */
fun <T> forRandom(
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS,
    generate: Random.() -> T
): ForRandom<T> = ForRandom(iterations, seed, maxShrinks, generate)

/** The system under test, to check after each operation or to compare with a model. */
fun <S> system(create: () -> S): SystemUnderTest<S> = SystemUnderTest(create)

class ForAll<T> internal constructor(private val domain: Iterable<T>) {
    /** Checks every value in a finite, nonempty domain, stopping at the first counterexample. */
    fun holds(property: (T) -> Boolean) = verifyForAll(domain, property)
}

class ForAllPairs<A, B> internal constructor(private val first: Iterable<A>, private val second: Iterable<B>) {
    /** Checks every pair of values from two finite, nonempty domains, stopping at the first counterexample. */
    fun holds(property: (A, B) -> Boolean) = verifyForAll(first, second, property)
}

class ForAllReachable<S> internal constructor(private val initial: S, private val successors: (S) -> Iterable<S>) {
    /**
     * Checks the invariant on every reachable state. The reachable graph must be finite. States must
     * have stable equality and hash codes, and equal states must have equivalent successors.
     * Failures include a shortest path.
     */
    fun holds(invariant: (S) -> Boolean) = verifyInvariant(initial, successors, invariant)
}

class ForRandom<T> internal constructor(
    private val iterations: Int,
    private val seed: Int,
    private val maxShrinks: Int,
    private val generate: Random.() -> T
) {
    /**
     * Samples the generator using a seeded random stream. Replay a failure with the reported seed.
     *
     * A failing input is simplified by rerunning the generator and property up to maxShrinks times,
     * so both should be deterministic. Use 0 to only report the original input.
     *
     * The lynx.seed and lynx.iterations.multiplier system properties override the seed and scale
     * the iterations.
     */
    fun holds(property: (T) -> Boolean) = checkProperty(iterations, seed, generate, maxShrinks, property)
}

class SystemUnderTest<S> internal constructor(private val system: () -> S) {
    /** The simpler implementation which the system must agree with. */
    fun <M> behavesLike(model: () -> M): Comparison<M, S> = Comparison(model, system)

    /**
     * Every sequence of up to [upTo] operations on a fresh system, without a model.
     * [of] returns the operations available for the current system. See [Comparison.forAllSequences].
     */
    fun <O> forAllSequences(upTo: Int, of: (S) -> Iterable<O>): ForSequences<S, O> {
        return ForSequences { step -> verifyStateMachine(upTo, system, {}, of) { state, _, operation -> step(state, operation) } }
    }

    /**
     * Random sequences of operations on a fresh system, without a model.
     * [of] generates an operation and may inspect the current system. See [Comparison.forRandomSequences].
     */
    fun <O> forRandomSequences(
        iterations: Int = 100,
        of: Random.(S) -> O,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS
    ): ForSequences<S, O> {
        return ForSequences { step ->
            checkStateMachine(iterations, steps, seed, system, {}, of, maxShrinks) { state, _, operation ->
                step(state, operation)
            }
        }
    }
}

class ForSequences<S, O> internal constructor(private val check: ((S, O) -> Boolean) -> Unit) {
    /**
     * [step] applies the operation to the system and returns whether the invariant still holds.
     * It must be deterministic. The initial system is not checked before the first operation.
     */
    fun holds(step: (S, O) -> Boolean) = check(step)
}

class Comparison<M, S> internal constructor(private val model: () -> M, private val system: () -> S) {
    /**
     * Checks every sequence of up to [upTo] operations against a fresh model and system. The number
     * of sequences grows exponentially with the length. Shorter sequences are checked first, so a
     * failure has as few operations as possible.
     *
     * [of] returns the finite operations available for the current model, and may return none to end
     * the sequence. Operations are reused with other instances of the model and system, so they must
     * not hold state from either. [step] applies the operation to both and returns whether they agree,
     * and must be deterministic.
     */
    fun <O> forAllSequences(
        upTo: Int,
        of: (M) -> Iterable<O>,
        step: (M, S, O) -> Boolean
    ) = verifyStateMachine(upTo, model, system, of, step)

    /**
     * Runs independent sequences of [steps] operations against a fresh model and system.
     * [of] generates an operation and may inspect the current model. [step] applies the operation to
     * both and returns whether they agree. Replay a failure with the same seed and sequence length.
     *
     * A failing sequence is simplified by running up to [maxShrinks] other sequences, so all of
     * the functions should be deterministic. Use 0 to only report the original sequence.
     *
     * The lynx.seed and lynx.iterations.multiplier system properties override [seed] and scale
     * [iterations].
     */
    fun <O> forRandomSequences(
        iterations: Int = 100,
        of: Random.(M) -> O,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS,
        step: (M, S, O) -> Boolean
    ) = checkStateMachine(iterations, steps, seed, model, system, of, maxShrinks, step)
}
