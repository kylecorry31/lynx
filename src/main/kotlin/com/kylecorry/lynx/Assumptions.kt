package com.kylecorry.lynx

/**
 * Skips the current input when [condition] is false. Use it in the property or generator of a check
 * over values, pairs, or samples. It is not supported for states or sequences of operations.
 *
 * Sampled checks replace skipped inputs, and fail if they can't reach the number of iterations within
 * [MAX_ATTEMPTS_PER_ITERATION] times as many attempts. Other checks fail if every input is skipped.
 */
fun assume(condition: Boolean) {
    if (!condition) throw AssumptionFailed()
}

internal const val MAX_ATTEMPTS_PER_ITERATION = 10

// Not an Exception, so that it isn't reported as a failure of the property
internal class AssumptionFailed : Throwable(
    "assume is only supported in checks over values, pairs, and samples",
    null,
    false,
    false
)
