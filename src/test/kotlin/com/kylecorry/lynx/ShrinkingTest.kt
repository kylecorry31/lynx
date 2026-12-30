package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.random.Random
import kotlin.random.nextUInt

class ShrinkingTest {
    private fun <T> simplest(generate: Random.() -> T, property: (T) -> Boolean): String {
        val results = (1..20).map { seed ->
            val error = assertThrows<AssertionError> {
                checkProperty(10000, seed, generate, property = property)
            }
            val message = error.message!!
            message.substringAfter("Simplest failure found: ", message.substringAfter("iteration=").substringAfter(", "))
        }
        assertEquals(1, results.distinct().size, results.toString())
        return results.first()
    }

    @Test
    fun shrinksNumbersToTheBoundary() {
        assertEquals("input=1000", simplest({ nextInt() }) { it < 1000 })
        assertEquals("input=-7", simplest({ nextInt(-100, 100) }) { it > -7 })
        assertEquals("input=15", simplest({ nextInt(10, 100) }) { it < 15 })
        assertEquals("input=${1L shl 56}", simplest({ nextLong() }) { it < 1L shl 56 })
        assertEquals("input=3.0", simplest({ nextDouble(-50.0, 50.0) }) { it < 3 })
    }

    @Test
    fun shrinksCollections() {
        assertEquals("input=[10]", simplest({ List(nextInt(30)) { nextInt(100) } }) { list -> list.all { it < 10 } })
        assertEquals(
            "input=[(0, 10)]",
            simplest({ List(nextInt(20)) { nextInt(100) to nextInt(100) } }) { list -> list.all { it.second < 10 } }
        )
    }

    @Test
    fun shrinksOperationsWhichDependOnTheModel() {
        // Removing the wrong operation would leave an index which is out of bounds
        repeat(20) { seed ->
            val error = assertThrows<AssertionError> {
                checkStateMachine(
                    seed = seed,
                    model = { mutableListOf<Int>() },
                    system = { mutableListOf<Int>() },
                    generate = { model -> if (model.isEmpty() || nextInt(3) > 0) null else nextInt(model.size) }
                ) { model, system, index ->
                    if (index == null) {
                        model.add(model.size)
                        system.add(system.size)
                    } else {
                        model.removeAt(index)
                        // Always removes the first item
                        system.removeAt(0)
                    }
                    model == system
                }
            }
            assertTrue(error.message!!.endsWith("step=3, operations=[null, null, 1]"), error.message)
        }
    }

    @Test
    fun keepsTheTypeOfFailure() {
        val error = assertThrows<AssertionError> {
            // Reducing the value to zero fails, but not for the original reason
            checkProperty(seed = 1, generate = { nextInt(0, 1000) }) {
                require(it < 50) { "too large" }
                check(it > 0) { "too small" }
                true
            }
        }
        assertTrue(error.message!!.endsWith("input=50 (java.lang.IllegalArgumentException: too large)"), error.message)
    }

    @Test
    fun canDisableShrinking() {
        var calls = 0
        val error = assertThrows<AssertionError> {
            checkProperty(seed = 1, generate = { nextInt() }, maxShrinks = 0) {
                calls++
                false
            }
        }
        assertEquals(1, calls)
        assertFalse(error.message!!.contains("Simplest"))
        assertThrows<IllegalArgumentException> {
            checkProperty(generate = { 1 }, maxShrinks = -1) { true }
        }
    }

    @Test
    fun limitsShrinks() {
        var calls = 0
        assertThrows<AssertionError> {
            checkProperty(seed = 1, generate = { nextLong() }, maxShrinks = 5) {
                calls++
                it in -1000..1000
            }
        }
        assertTrue(calls in 2..6)
    }

    @Test
    fun stopsGeneratorsWhichRejectSimpleValues() {
        val generate: Random.() -> Int = {
            var value = nextInt(100)
            while (value % 2 == 0) value = nextInt(100)
            value
        }
        repeat(20) { seed ->
            val error = assertThrows<AssertionError> { checkProperty(1000, seed, generate) { it < 20 } }
            val input = error.message!!.substringAfterLast("input=").toInt()
            assertTrue(input >= 20 && input % 2 == 1)
        }
    }

    @Test
    fun recordingDoesNotChangeTheRandomStream() {
        fun Random.sample(): List<Any> = List(200) {
            listOf(
                nextInt(), nextInt(7), nextInt(-5, 9), nextInt(0, 16), nextInt(Int.MIN_VALUE, Int.MAX_VALUE),
                nextLong(), nextLong(9), nextLong(-3, 1L shl 40), nextDouble(), nextDouble(4.0), nextDouble(-2.0, 3.0),
                nextFloat(), nextBoolean(), nextBits(5), nextBits(32), nextBits(0), nextUInt(),
                nextBytes(7).toList(), (1..9).shuffled(this)
            )
        }
        val recording = RecordingRandom(Random(5))
        val expected = Random(5).sample()
        assertEquals(expected, recording.sample())
        assertEquals(expected, ReplayRandom(recording.draws.map { it.value }).sample())
        assertArrayEquals(Random(1).nextBytes(33), RecordingRandom(Random(1)).nextBytes(33))
        assertThrows(IllegalArgumentException::class.java) { recording.nextInt(0).let { } }
        assertThrows(IllegalArgumentException::class.java) { recording.nextDouble(1.0, 1.0).let { } }
    }
}
