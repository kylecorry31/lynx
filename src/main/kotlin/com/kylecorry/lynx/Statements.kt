package com.kylecorry.lynx

import kotlin.random.Random

/** States that the property given to [Check.satisfies] holds for everything described by [spec]. */
fun <P> checkThat(spec: Spec<P>): Check<P> = Check(spec)

/** States how [system] behaves under sequences of operations. */
fun <S> checkThat(system: SystemUnderTest<S>): SystemCheck<S> = SystemCheck(system.create)

/** Every value in [domain], which must be finite and nonempty. */
fun <T> everyValue(domain: Iterable<T>): Spec<(T) -> Boolean> {
    return Spec { property -> verifyForAll(domain, property) }
}

/** Every pair of a value from [first] and one from [second], which must both be finite and nonempty. */
fun <A, B> everyPair(first: Iterable<A>, second: Iterable<B>): Spec<(A, B) -> Boolean> {
    return Spec { property -> verifyForAll(first, second, property) }
}

/**
 * Every state reachable from [from] by following [via], including [from] itself. The reachable graph
 * must be finite. States must have stable equality and hash codes, and equal states must have
 * equivalent successors. Failures include a shortest path.
 */
fun <S> everyReachableState(from: S, via: (S) -> Iterable<S>): Spec<(S) -> Boolean> {
    return Spec { invariant -> verifyInvariant(from, via, invariant) }
}

/**
 * Random values from [generate], using a seeded random stream. Replay a failure with the reported seed.
 *
 * A failing input is simplified by rerunning the generator and property up to [maxShrinks] times,
 * so both should be deterministic. Use 0 to only report the original input.
 *
 * The lynx.seed and lynx.iterations.multiplier system properties override [seed] and scale
 * [iterations].
 *
 * Inside another generator, use [value] to take one value instead.
 */
fun <T> anyValue(
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    maxShrinks: Int = DEFAULT_MAX_SHRINKS,
    generate: Random.() -> T
): Sample<T, (T) -> Boolean> {
    return Sample(generate) { property -> checkProperty(iterations, seed, generate, maxShrinks, property) }
}

/** The system to check, made fresh by [create] for each sequence of operations. */
fun <S> system(create: () -> S): SystemUnderTest<S> = SystemUnderTest(create)

/** What to check, where [P] is the type of property it takes. */
open class Spec<P> internal constructor(internal val verify: (P) -> Unit)

/** A [Spec] of sampled inputs of type [T], which can also be used to generate one. */
class Sample<T, P> internal constructor(
    internal val generate: Random.() -> T,
    verify: (P) -> Unit
) : Spec<P>(verify)

/**
 * One value from this sample, for use inside a generator, as in anyInt(0, 10).value. It uses the
 * generator's random, so the sample's iterations, seed, and maxShrinks are ignored.
 */
context(random: Random)
val <T> Sample<T, *>.value: T
    get() = generate(random)

class Check<P> internal constructor(private val spec: Spec<P>) {
    /**
     * Throws an [AssertionError] on the first case where [property] returns false or throws.
     *
     * For a system without a model, [property] applies the operation and returns whether the
     * invariant still holds.
     */
    fun satisfies(property: P) = spec.verify(property)
}

class SystemUnderTest<S> internal constructor(internal val create: () -> S)

class SystemCheck<S> internal constructor(private val system: () -> S) {
    /** The simpler implementation which the system must agree with. */
    fun <M> behavesLike(model: () -> M): ComparisonCheck<M, S> = ComparisonCheck(model, system)

    /**
     * Every sequence of up to [upTo] operations on a fresh system, without a model.
     * [operations] returns those available for the current system. See [ComparisonCheck.underAllSequences].
     *
     * The property is given the system and operation. The initial system is not checked before the
     * first operation.
     */
    fun <O> underAllSequences(upTo: Int, operations: (S) -> Iterable<O>): Check<(S, O) -> Boolean> {
        return Check(Spec { property ->
            verifyStateMachine(upTo, system, {}, operations) { state, _, operation -> property(state, operation) }
        })
    }

    /** [underRandomOperations] with operations from a sample, as in underRandomOperations(anyInt()). */
    fun <O> underRandomOperations(
        operation: Sample<O, *>,
        iterations: Int = 100,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS
    ): Check<(S, O) -> Boolean> {
        return underRandomOperations(iterations, steps, seed, maxShrinks) { operation.generate(this) }
    }

    /**
     * Random sequences of operations on a fresh system, without a model.
     * [operation] generates one and may inspect the current system. See [ComparisonCheck.underRandomOperations].
     *
     * The property is given the system and operation. The initial system is not checked before the
     * first operation.
     */
    fun <O> underRandomOperations(
        iterations: Int = 100,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS,
        operation: Random.(S) -> O
    ): Check<(S, O) -> Boolean> {
        return Check(Spec { property ->
            checkStateMachine(iterations, steps, seed, system, {}, operation, maxShrinks) { state, _, next ->
                property(state, next)
            }
        })
    }
}

class ComparisonCheck<M, S> internal constructor(private val model: () -> M, private val system: () -> S) {
    /**
     * Every sequence of up to [upTo] operations against a fresh model and system. The number of
     * sequences grows exponentially with the length. Shorter sequences are checked first, so a
     * failure has as few operations as possible.
     *
     * [operations] returns the finite operations available for the current model, and may return none
     * to end the sequence. Operations are reused with other instances of the model and system, so they
     * must not hold state from either.
     */
    fun <O> underAllSequences(upTo: Int, operations: (M) -> Iterable<O>): OperationCheck<M, S, O> {
        return OperationCheck { step -> verifyStateMachine(upTo, model, system, operations, step) }
    }

    /** [underRandomOperations] with operations from a sample, as in underRandomOperations(anyInt()). */
    fun <O> underRandomOperations(
        operation: Sample<O, *>,
        iterations: Int = 100,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS
    ): OperationCheck<M, S, O> {
        return underRandomOperations(iterations, steps, seed, maxShrinks) { operation.generate(this) }
    }

    /**
     * Independent random sequences of [steps] operations against a fresh model and system.
     * [operation] generates one and may inspect the current model. Replay a failure with the same
     * seed and sequence length.
     *
     * A failing sequence is simplified by running up to [maxShrinks] other sequences, so all of
     * the functions should be deterministic. Use 0 to only report the original sequence.
     *
     * The lynx.seed and lynx.iterations.multiplier system properties override [seed] and scale
     * [iterations].
     */
    fun <O> underRandomOperations(
        iterations: Int = 100,
        steps: Int = 50,
        seed: Int = Random.nextInt(),
        maxShrinks: Int = DEFAULT_MAX_SHRINKS,
        operation: Random.(M) -> O
    ): OperationCheck<M, S, O> {
        return OperationCheck { step ->
            checkStateMachine(iterations, steps, seed, model, system, operation, maxShrinks, step)
        }
    }
}

class OperationCheck<M, S, O> internal constructor(private val verify: ((M, S, O) -> Boolean) -> Unit) {
    /**
     * [step] applies the operation to both the model and system and returns whether they agree.
     * It must be deterministic. Throws an [AssertionError] on the first sequence where it returns
     * false or throws.
     */
    fun whenApplying(step: (M, S, O) -> Boolean) = verify(step)
}
