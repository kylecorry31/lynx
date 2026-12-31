# Lynx
A lightweight Kotlin library for property-based testing and finite-state verification.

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

## Verification and property testing

The helpers in `com.kylecorry.lynx` read as statements of what must hold. They throw `AssertionError` on the first counterexample and work without a test framework.

```kotlin
// Every input in a nonempty finite domain.
checkThat(everyValue(-100..100)).satisfies { it * it >= 0 }

// Every pair from two domains.
checkThat(everyPair(0..20, 0..20)).satisfies { x, y -> maxOf(x, y) == maxOf(y, x) }

// Every reachable state of a three-position dial, including its initial state.
checkThat(everyReachableState(from = 0) { listOf((it + 1) % 3, (it + 2) % 3) })
    .satisfies { it in 0..2 }

// Sampled inputs. Pass the reported seed to replay a failure.
checkThat(everySample(1000) { edgeCaseInt() }).satisfies { it.toString().toInt() == it }
```

Exhaustive checks establish the property only for the supplied domain or model. State exploration stores each distinct reachable state and reports a shortest path to a violation. Use immutable states and a finite graph. Random sampling cannot prove a property for all inputs. For reproducible tests, use the generator's random receiver and keep the property deterministic.

Use `underRandomOperations` with `behavesLike` to compare a system with a reference model after each generated operation. `whenApplying` applies the operation to both and returns whether they agree. Each iteration starts with fresh instances. A failure reports the seed, iteration, step, and operation history.

```kotlin
checkThat(system { java.util.PriorityQueue<Int>() })
    .behavesLike { mutableListOf<Int>() }
    .underRandomOperations { model -> if (model.isEmpty() || nextBoolean()) nextInt() else null }
    .whenApplying { model, queue, value ->
        if (value == null) {
            model.sort()
            model.removeAt(0) == queue.poll()
        } else {
            model.add(value)
            queue.add(value)
            model.size == queue.size
        }
    }
```

Use `underAllSequences` to check every sequence of operations up to a length instead of sampling them. It reports a shortest failing sequence. The number of sequences grows exponentially, so use a small length and few operations.

```kotlin
checkThat(system { java.util.ArrayDeque<Int>() })
    .behavesLike { mutableListOf<Int>() }
    .underAllSequences(upTo = 5) { model -> if (model.isEmpty()) listOf(1, 2) else listOf(1, 2, null) }
    .whenApplying { model, queue, value ->
        if (value == null) {
            model.removeAt(0) == queue.poll()
        } else {
            model.add(value)
            queue.add(value)
            model.size == queue.size
        }
    }
```

To check an invariant without a model, leave out `behavesLike`. `satisfies` then applies the operation and returns whether the invariant still holds. This works with `underAllSequences` too.

```kotlin
checkThat(system { java.util.ArrayDeque<Int>() })
    .underRandomOperations { nextInt() }
    .satisfies { queue, value ->
        queue.add(value)
        queue.peekLast() == value
    }
```

### Generating edge cases
Uniform random values rarely include the values where bugs occur. `edgeCaseInt`, `edgeCaseLong`, `edgeCaseDouble`, and `edgeCaseFloat` extend `Random` to favor bounds, zero, and nearby values. The bounds are inclusive.

```kotlin
checkThat(everySample { edgeCaseDouble(-90.0, 90.0) }).satisfies { it in -90.0..90.0 }
```

`edgeCaseString` joins characters which tend to break parsers, such as quotes, newlines, and emoji. Pass `characters` to choose your own. `orNull` returns null a quarter of the time, for optional values.

```kotlin
checkThat(everySample { orNull { edgeCaseString(0..20) } })
    .satisfies { name -> name.orEmpty().trim().length <= name.orEmpty().length }
```

`oneOf` picks one of the values given to it. Prefer it to `listOf(...).random()`, which ignores the seed unless you pass it the generator's random receiver.

```kotlin
checkThat(everySample { oneOf("GET", "PUT") }).satisfies { it.length == 3 }
```

### Simplified failures
`everySample` and `underRandomOperations` simplify failures by rerunning the generator and property with fewer and smaller random choices. The error contains both the original failure and the simplest one found, which has the same exception type but may not be the smallest possible. Simplifying stops after `maxShrinks` attempts (1000 by default) or about 5 seconds. Set `maxShrinks` to 0 to disable it.

### Exploring new inputs
A fixed seed always checks the same inputs. These system properties change every `everySample` and `underRandomOperations` check, so a scheduled build can check more inputs than a normal build:

- `lynx.seed`: `random`, or an integer to replay a failure. Overrides the seed in the test.
- `lynx.iterations.multiplier`: a positive integer to multiply the iterations by.

Gradle runs tests in a separate process, so forward the properties in `build.gradle.kts`:

```kotlin
tasks.withType<Test>().configureEach {
    listOf("lynx.seed", "lynx.iterations.multiplier").forEach { name ->
        providers.systemProperty(name).orNull?.let { systemProperty(name, it) }
    }
}
```

```shell
./gradlew test -Dlynx.seed=random -Dlynx.iterations.multiplier=20
```

To replay a failure, run the failing test with the reported seed and the same multiplier.
