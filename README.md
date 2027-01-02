# Lynx
A lightweight Kotlin library for property-based testing and finite-state verification.

This is intended for my use only at this point and is used in [Trail Sense](https://github.com/kylecorry31/Trail-Sense). I am not accepting contributions outside of supporting fixes for "help wanted" Trail Sense issues.

## Installation (Gradle)
Add Lynx to your test dependencies through [JitPack](https://jitpack.io/#kylecorry31/lynx).

```gradle
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    testImplementation 'com.github.kylecorry31:lynx:<version>'
}
```

## Quick start

State what must always be true, and Lynx looks for an input where it isn't.

```kotlin
checkThat(anyInt()).satisfies { number ->
    number.toString().toInt() == number
}
```

A check throws `AssertionError` with the failing input. It works with any test framework, or none.

## Writing property tests

Name each test after the invariant it checks, and give the generated inputs their own `any` function.

```kotlin
// The class under test
data class Bill(val cents: Int, val people: Int) {
    // The leftover cents go to the first people
    fun split(): List<Int> {
        return List(people) { cents / people + if (it < cents % people) 1 else 0 }
    }
}

/**
 * Splitting a bill between people.
 * Generated: bills of up to 100,000 cents, split between 1 and 10 people.
 */
class BillPropertyTest {

    private fun anyBill() = anyValue {
        Bill(
            cents = anyInt(0, 100_000).value,
            people = anyInt(1, 10).value
        )
    }

    @Test
    fun `the shares add up to the bill`() {
        checkThat(anyBill()).satisfies { bill ->
            bill.split().sum() == bill.cents
        }
    }

    @Test
    fun `no share is more than a cent above another`() {
        checkThat(anyBill()).satisfies { bill ->
            val shares = bill.split()
            shares.max() - shares.min() <= 1
        }
    }
}
```

- Test one invariant per test.
- Comment the class with what is under test and what is generated.
- Comment a generator when it favors or leaves out some inputs, and say why.
- Use the default iterations and seed. Override them only for a clear reason.

## Inputs

| Input | Functions |
|---|---|
| Booleans and numbers | `anyBoolean`, `anyByte`, `anyShort`, `anyInt`, `anyLong`, `anyFloat`, `anyDouble` |
| Text | `anyChar`, `anyString` |
| Choices | `anyOf`, `anyElement`, `anyWeighted` |
| Optional values | `anyOrNull` |
| Collections | `anyList`, `anySet`, `anyMap` |
| Tuples | `anyPair`, `anyTriple` |
| Your own types | `anyValue` |

The `any` functions sample their inputs, favoring edge cases such as bounds and zero. Passing does not prove the invariant for every input.

```kotlin
checkThat(anyDouble(-90.0, 90.0)).satisfies { latitude ->
    abs(latitude) <= 90
}

checkThat(anyInt(min = 0)).satisfies { count ->
    count >= 0
}

checkThat(anyOf("GET", "PUT")).satisfies { method ->
    method.length == 3
}

checkThat(anyList(anyInt())).satisfies { numbers ->
    numbers.sorted().size == numbers.size
}

checkThat(anyPair(anyString(), anyString())).satisfies { first, second ->
    (first + second).startsWith(first)
}
```

- Numbers and chars take an inclusive `min` and `max`.
- Unbounded decimals include NaN and the infinities.
- Collections take what to fill them with, then an optional size, as in `anyList(anyInt(), 1..5)`.
- `anyString` mixes printable ASCII, characters which tend to break text handling (such as quotes, newlines, and emoji), and other Unicode. Its `length` is the number of characters joined, some of which take two chars, and `characters` replaces the choices.
- A set or map may be smaller than the size chosen if its values repeat. The check fails if it can't reach the minimum size.

### Options

Change the defaults only when the invariant calls for it.

| Option | Functions | Default |
|---|---|---|
| `min`, `max` | Numbers and `anyChar` | The whole type |
| `favorEdgeCases` | Numbers and `anyChar` | `true`. Use `false` to pick every value with equal likelihood, which leaves out NaN and the infinities. |
| `allowNaN` | `anyFloat`, `anyDouble` | `true` when neither side is bounded |
| `allowInfinity` | `anyFloat`, `anyDouble` | `true`, for a side which isn't bounded |
| `nullProbability` | `anyOrNull` | `0.25` |
| `size` | Collections | `0..8` |
| `length`, `characters` | `anyString` | `0..8`, and a mix of ASCII and other Unicode |
| `iterations`, `seed`, `maxShrinks` | All, on the outermost call | 100, random, and 1000 |

```kotlin
checkThat(anyDouble(allowNaN = false, allowInfinity = false)).satisfies { number ->
    number - number == 0.0
}
```

### Custom inputs

Use `anyValue` to write an `any` function for your own type. Inside it, `.value` takes one value from any `any` function.

```kotlin
data class Request(val method: String, val ids: List<Int>, val note: String?)

fun anyRequest() = anyValue {
    Request(
        method = anyOf("GET", "PUT").value,
        ids = anyList(anyInt(min = 0), 1..5).value,
        note = anyOrNull(anyString()).value
    )
}

checkThat(anyRequest()).satisfies { request ->
    request.ids.isNotEmpty()
}
```

It works like any other `any` function, so it can build larger inputs.

```kotlin
checkThat(anyList(anyRequest())).satisfies { requests ->
    requests.all { it.ids.isNotEmpty() }
}
```

Take every random value from an `any` function, so that a failure can be replayed and simplified.

### Skipping inputs

Use `assume` to skip inputs which the invariant doesn't apply to.

```kotlin
checkThat(anyPair(anyInt(), anyInt())).satisfies { dividend, divisor ->
    assume(divisor != 0)
    (dividend / divisor) * divisor + dividend % divisor == dividend
}
```

Sampled checks replace skipped inputs, and fail if too many are skipped. `assume` works with values, pairs, and samples, but not with states or sequences of operations.

## Every input

Use the `every` functions when the inputs are few enough to check them all.

```kotlin
checkThat(everyValue(-100..100)).satisfies { number ->
    number * number >= 0
}

checkThat(everyPair(0..20, 0..20)).satisfies { first, second ->
    maxOf(first, second) == maxOf(second, first)
}

// A dial with three positions, which turns one step either way
checkThat(everyReachableState(from = 0) { listOf((it + 1) % 3, (it + 2) % 3) })
    .satisfies { position -> position in 0..2 }
```

When each value needs its own check, use `passesChecks` instead of `satisfies`. The block passes unless it throws.

```kotlin
checkThat(everyValue(1..5)).passesChecks { size ->
    checkThat(anyList(anyInt(), size..size)).satisfies { numbers ->
        numbers.size == size
    }
}
```

`everyReachableState` needs a finite set of immutable states, and reports a shortest path to a failure.

## Sequences of operations

To test something stateful, compare it to a simpler model after every operation.

```kotlin
/**
 * A priority queue of numbers.
 * Generated: random sequences of adding and removing. The queue is compared to a list.
 */
class PriorityQueuePropertyTest {

    private sealed interface Operation {
        data class Add(val value: Int) : Operation
        data object Remove : Operation
    }

    // Mostly adds, so that there is usually something to remove
    private fun anyOperation() = anyWeighted(
        2 to anyValue { Operation.Add(anyInt().value) },
        1 to anyOf(Operation.Remove)
    )

    // Applies the operation to both, and returns whether they still agree
    private fun apply(model: MutableList<Int>, queue: PriorityQueue<Int>, operation: Operation): Boolean {
        return when (operation) {
            is Operation.Add -> {
                model.add(operation.value)
                queue.add(operation.value)
                model.size == queue.size
            }

            Operation.Remove -> {
                val smallest = model.minOrNull()
                model.remove(smallest)
                queue.poll() == smallest
            }
        }
    }

    @Test
    fun `the queue always removes the smallest value`() {
        checkThat(system { PriorityQueue<Int>() })
            .behavesLike { mutableListOf<Int>() }
            .underRandomOperations(anyOperation())
            .whenApplying(::apply)
    }
}
```

To choose operations based on the model, pass a block instead, such as `underRandomOperations { model -> ... }`.

Use `underAllSequences` to check every short sequence instead. The number of sequences grows quickly, so use a small length and few operations.

```kotlin
// A null value removes the first item
checkThat(system { ArrayDeque<Int>() })
    .behavesLike { mutableListOf<Int>() }
    .underAllSequences(upTo = 5) { listOf(1, 2, null) }
    .whenApplying { model, deque, value ->
        if (value == null) {
            model.removeFirstOrNull() == deque.removeFirstOrNull()
        } else {
            model.add(value)
            deque.add(value)
            model.size == deque.size
        }
    }
```

Without a model, leave out `behavesLike`. `satisfies` then applies the operation and returns whether the invariant still holds.

```kotlin
checkThat(system { ArrayDeque<Int>() })
    .underRandomOperations(anyInt())
    .satisfies { deque, value ->
        deque.addLast(value)
        deque.last() == value
    }
```

## Failures

A failure reports the input or operations. Random checks also report the seed which produced them.

Sampled checks and random sequences also report the simplest failure they can find. It may not be the smallest possible. Simplifying stops after `maxShrinks` attempts (1000 by default) or about 5 seconds, and `maxShrinks = 0` turns it off.

## Seeds and iterations

A check uses a new random seed on each run unless one is set. Two system properties apply to every sampled check and random sequence:

- `lynx.seed`: an integer, or `random`. It overrides the seed in the test.
- `lynx.iterations.multiplier`: a positive integer to multiply the iterations by.

Set a seed in `gradle.properties`, so that every run checks the same inputs:

```properties
systemProp.lynx.seed=1
```

Gradle runs tests in a separate process, so forward the properties in `build.gradle.kts`:

```kotlin
tasks.withType<Test>().configureEach {
    listOf("lynx.seed", "lynx.iterations.multiplier").forEach { name ->
        providers.systemProperty(name).orNull?.let { systemProperty(name, it) }
    }
}
```

A scheduled build can then check many more inputs:

```shell
./gradlew test -Dlynx.seed=random -Dlynx.iterations.multiplier=100
```

To replay a failure, run the failing test with the reported seed and the same multiplier.
