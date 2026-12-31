package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class StatementsTest {
    @Test
    fun checksEveryValueAndPair() {
        val values = mutableListOf<Int>()
        checkThat(everyValue(1..3)).satisfies { values.add(it) }
        assertEquals(listOf(1, 2, 3), values)

        val pairs = mutableListOf<Pair<Int, Char>>()
        checkThat(everyPair(1..2, 'a'..'b')).satisfies { a, b -> pairs.add(a to b) }
        assertEquals(listOf(1 to 'a', 1 to 'b', 2 to 'a', 2 to 'b'), pairs)
    }

    @Test
    fun everyReachableStateReportsPath() {
        val error = assertThrows<AssertionError> {
            checkThat(everyReachableState(from = 0) { listOf(it + 1) }).satisfies { it < 2 }
        }
        assertTrue(error.message!!.contains("0 -> 1 -> 2"))
    }

    @Test
    fun everySamplePassesOptions() {
        var count = 0
        val error = assertThrows<AssertionError> {
            checkThat(everySample(iterations = 5, seed = 42, maxShrinks = 0) { 7 }).satisfies { ++count < 3 }
        }
        assertEquals(3, count)
        assertTrue(error.message!!.contains("seed=42, iteration=3, input=7"))
    }

    @Test
    fun behavesLikeChecksAllSequences() {
        val error = assertThrows<AssertionError> {
            checkThat(system { })
                .behavesLike { mutableListOf<Int>() }
                .underAllSequences(upTo = 3) { listOf(1, 2) }
                .whenApplying { model, _, operation ->
                    model.add(operation)
                    model.sum() < 4
                }
        }
        assertTrue(error.message!!.contains("operations=[2, 2]"))
    }

    @Test
    fun behavesLikeChecksRandomSequences() {
        val error = assertThrows<AssertionError> {
            checkThat(system { })
                .behavesLike { mutableListOf<Int>() }
                .underRandomOperations(iterations = 1, steps = 4, seed = 8, maxShrinks = 0) { it.size }
                .whenApplying { model, _, operation ->
                    model.add(operation)
                    operation < 2
                }
        }
        assertTrue(error.message!!.contains("seed=8, iteration=1, step=3, operations=[0, 1, 2]"))
    }

    @Test
    fun checksAnInvariantAfterEverySequence() {
        val error = assertThrows<AssertionError> {
            checkThat(system { mutableListOf<Int>() })
                .underAllSequences(upTo = 3) { listOf(1, 2) }
                .satisfies { list, operation ->
                    list.add(operation)
                    list.sum() < 4
                }
        }
        assertTrue(error.message!!.contains("operations=[2, 2]"))
    }

    @Test
    fun checksAnInvariantAfterRandomOperations() {
        var systems = 0
        var operations = 0
        checkThat(system { mutableListOf<Int>().also { systems++ } })
            .underRandomOperations(3, steps = 4) { it.size }
            .satisfies { list, operation ->
                operations++
                list.add(operation)
            }
        assertEquals(3, systems)
        assertEquals(12, operations)

        val error = assertThrows<AssertionError> {
            checkThat(system { mutableListOf<Int>() })
                .underRandomOperations(seed = 8, maxShrinks = 0) { it.size }
                .satisfies { list, operation -> list.add(operation) && operation < 2 }
        }
        assertTrue(error.message!!.contains("seed=8, iteration=1, step=3, operations=[0, 1, 2]"))
    }
}
