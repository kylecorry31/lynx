# Lynx
A lightweight Kotlin library for property-based testing and finite-state verification.

## Installation (Gradle)
After the first release, add Lynx to your test dependencies through [JitPack](https://jitpack.io/#kylecorry31/lynx).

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
forAll(-100..100).holds { x -> x * x >= 0 }

// Every pair from two domains.
forAll(0..20, 0..20).holds { x, y -> maxOf(x, y) == maxOf(y, x) }

// Every reachable state of a three-position dial, including its initial state.
forAllReachable(from = 0, via = { position ->
    listOf((position + 1) % 3, (position + 2) % 3)
}).holds { position -> position in 0..2 }

// Sampled inputs. Pass the reported seed to replay a failure.
forRandom(1000) { edgeInt() }.holds { x ->
    x.toString().toInt() == x
}
```

Exhaustive checks establish the property only for the supplied domain or model. State exploration stores each distinct reachable state and reports a shortest path to a violation. Use immutable states and a finite graph. Random sampling cannot prove a property for all inputs. For reproducible tests, use the generator's random receiver and keep the property deterministic.

Use `forRandomSequences` to compare a system with a reference model after each generated operation. Each iteration starts with fresh instances. A failure reports the seed, iteration, step, and operation history.

```kotlin
system { java.util.PriorityQueue<Int>() }
    .behavesLike { mutableListOf<Int>() }
    .forRandomSequences(
        of = { model -> if (model.isEmpty() || nextBoolean()) nextInt() else null }
    ) { model, queue, value ->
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

Use `forAllSequences` to check every sequence of operations up to a length instead of sampling them. It reports a shortest failing sequence. The number of sequences grows exponentially, so use a small length and few operations.

```kotlin
system { java.util.ArrayDeque<Int>() }
    .behavesLike { mutableListOf<Int>() }
    .forAllSequences(
        upTo = 5,
        of = { model -> if (model.isEmpty()) listOf(1, 2) else listOf(1, 2, null) }
    ) { model, queue, value ->
        if (value == null) {
            model.removeAt(0) == queue.poll()
        } else {
            model.add(value)
            queue.add(value)
            model.size == queue.size
        }
    }
```

To check an invariant without a model, leave out `behavesLike`. The step applies the operation and returns whether the invariant still holds. This works with `forAllSequences` too.

```kotlin
system { java.util.ArrayDeque<Int>() }
    .forRandomSequences(of = { nextInt() })
    .holds { queue, value ->
        queue.add(value)
        queue.peekLast() == value
    }
```

### Generating edge cases
Uniform random values rarely include the values where bugs occur. `edgeInt`, `edgeLong`, `edgeDouble`, and `edgeFloat` extend `Random` to favor bounds, zero, and nearby values. The bounds are inclusive.

```kotlin
forRandom { edgeDouble(-90.0, 90.0) }.holds { latitude -> latitude in -90.0..90.0 }
```

`edgeString` joins characters which tend to break parsers, such as quotes, newlines, and emoji. Pass `characters` to choose your own. `orNull` returns null a quarter of the time, for optional values.

```kotlin
forRandom { orNull { edgeString(0..20) } }.holds { name -> name.orEmpty().trim().length <= name.orEmpty().length }
```

### Simplified failures
`forRandom` and `forRandomSequences` simplify failures by rerunning the generator and property with fewer and smaller random choices. The error contains both the original failure and the simplest one found, which has the same exception type but may not be the smallest possible. Simplifying stops after `maxShrinks` attempts (1000 by default) or about 5 seconds. Set `maxShrinks` to 0 to disable it.

### Exploring new inputs
A fixed seed always checks the same inputs. These system properties change every `forRandom` and `forRandomSequences` check, so a scheduled build can check more inputs than a normal build:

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
