package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class StatementsTest {
    @Test
    fun forAllChecksEveryValueAndPair() {
        val values = mutableListOf<Int>()
        forAll(1..3).holds { values.add(it) }
        assertEquals(listOf(1, 2, 3), values)

        val pairs = mutableListOf<Pair<Int, Char>>()
        forAll(1..2, 'a'..'b').holds { a, b -> pairs.add(a to b) }
        assertEquals(listOf(1 to 'a', 1 to 'b', 2 to 'a', 2 to 'b'), pairs)
    }

    @Test
    fun forAllReachableReportsPath() {
        val error = assertThrows<AssertionError> {
            forAllReachable(from = 0, via = { listOf(it + 1) }).holds { it < 2 }
        }
        assertTrue(error.message!!.contains("0 -> 1 -> 2"))
    }

    @Test
    fun forRandomPassesOptions() {
        var count = 0
        val error = assertThrows<AssertionError> {
            forRandom(iterations = 5, seed = 42, maxShrinks = 0) { 7 }.holds { ++count < 3 }
        }
        assertEquals(3, count)
        assertTrue(error.message!!.contains("seed=42, iteration=3, input=7"))
    }

    @Test
    fun behavesLikeChecksAllSequences() {
        val error = assertThrows<AssertionError> {
            system { }.behavesLike { mutableListOf<Int>() }
                .forAllSequences(upTo = 3, of = { listOf(1, 2) }) { model, _, operation ->
                    model.add(operation)
                    model.sum() < 4
                }
        }
        assertTrue(error.message!!.contains("operations=[2, 2]"))
    }

    @Test
    fun behavesLikeChecksRandomSequences() {
        val error = assertThrows<AssertionError> {
            system { }.behavesLike { mutableListOf<Int>() }
                .forRandomSequences(1, of = { it.size }, steps = 4, seed = 8, maxShrinks = 0) { model, _, operation ->
                    model.add(operation)
                    operation < 2
                }
        }
        assertTrue(error.message!!.contains("seed=8, iteration=1, step=3, operations=[0, 1, 2]"))
    }

    @Test
    fun checksAnInvariantAfterEverySequence() {
        val error = assertThrows<AssertionError> {
            system { mutableListOf<Int>() }
                .forAllSequences(upTo = 3, of = { listOf(1, 2) })
                .holds { list, operation ->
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
        system { mutableListOf<Int>().also { systems++ } }
            .forRandomSequences(3, of = { it.size }, steps = 4)
            .holds { list, operation ->
                operations++
                list.add(operation)
            }
        assertEquals(3, systems)
        assertEquals(12, operations)

        val error = assertThrows<AssertionError> {
            system { mutableListOf<Int>() }
                .forRandomSequences(of = { it.size }, seed = 8, maxShrinks = 0)
                .holds { list, operation -> list.add(operation) && operation < 2 }
        }
        assertTrue(error.message!!.contains("seed=8, iteration=1, step=3, operations=[0, 1, 2]"))
    }
}
