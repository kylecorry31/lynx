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

The helpers in `com.kylecorry.lynx` throw `AssertionError` on the first counterexample and work without a test framework.

```kotlin
// Check every input in a nonempty finite domain.
verifyForAll(-100..100) { x -> x * x >= 0 }

// Check every pair from two domains.
verifyForAll(0..20, 0..20) { x, y -> maxOf(x, y) == maxOf(y, x) }

// Check every reachable state of a three-position dial, including its initial state.
verifyInvariant(initial = 0, successors = { position ->
    listOf((position + 1) % 3, (position + 2) % 3)
}) { position -> position in 0..2 }

// Sample inputs. Pass the reported seed to replay a failure.
checkProperty(iterations = 1000, generate = { edgeInt() }) { x ->
    x.toString().toInt() == x
}
```

Exhaustive checks establish the property only for the supplied domain or model. State exploration stores each distinct reachable state and reports a shortest path to a violation. Use immutable states and a finite graph. Random sampling cannot prove a property for all inputs. For reproducible tests, use the generator's random receiver and keep the property deterministic.

Use `checkStateMachine` to compare a system with a reference model after each generated operation. Each iteration starts with fresh instances. A failure reports the seed, iteration, step, and operation history.

```kotlin
checkStateMachine(
    model = { mutableListOf<Int>() },
    system = { java.util.PriorityQueue<Int>() },
    generate = { model -> if (model.isEmpty() || nextBoolean()) nextInt() else null }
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

Use `verifyStateMachine` to check every sequence of operations up to a depth instead of sampling them. It reports a shortest failing sequence. The number of sequences grows exponentially, so use a small depth and few operations.

```kotlin
verifyStateMachine(
    depth = 5,
    model = { mutableListOf<Int>() },
    system = { java.util.ArrayDeque<Int>() },
    operations = { model -> if (model.isEmpty()) listOf(1, 2) else listOf(1, 2, null) }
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

### Generating edge cases
Uniform random values rarely include the values where bugs occur. `edgeInt`, `edgeLong`, `edgeDouble`, and `edgeFloat` extend `Random` to favor bounds, zero, and nearby values. The bounds are inclusive.

```kotlin
checkProperty(generate = { edgeDouble(-90.0, 90.0) }) { latitude -> latitude in -90.0..90.0 }
```

### Simplified failures
`checkProperty` and `checkStateMachine` simplify failures by rerunning the generator and property with fewer and smaller random choices. The error contains both the original failure and the simplest one found, which has the same exception type but may not be the smallest possible. Simplifying stops after `maxShrinks` attempts (1000 by default) or about 5 seconds. Set `maxShrinks` to 0 to disable it.

### Exploring new inputs
A fixed seed always checks the same inputs. These system properties change every `checkProperty` and `checkStateMachine` call, so a scheduled build can check more inputs than a normal build:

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
