package com.kylecorry.lynx

// For properties which make their own checks, so they don't have to end with true. The block passes
// unless it throws, so a Boolean result is ignored. Use satisfies for those.

/** States that [checks] passes for everything this check describes. */
@JvmName("passesChecksForValue")
fun <T> Check<(T) -> Boolean>.passesChecks(checks: (T) -> Unit) {
    satisfies { value ->
        checks(value)
        true
    }
}

/** [passesChecks] for checks over two values, such as [everyPair]. */
@JvmName("passesChecksForPair")
fun <A, B> Check<(A, B) -> Boolean>.passesChecks(checks: (A, B) -> Unit) {
    satisfies { first, second ->
        checks(first, second)
        true
    }
}

/** [passesChecks] for checks over three values, such as [anyTriple]. */
@JvmName("passesChecksForTriple")
fun <A, B, C> Check<(A, B, C) -> Boolean>.passesChecks(checks: (A, B, C) -> Unit) {
    satisfies { first, second, third ->
        checks(first, second, third)
        true
    }
}
