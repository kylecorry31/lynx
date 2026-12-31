package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class GeneratorsTest {

    private data class Order(val id: Int, val items: List<String>, val tags: Set<Int>, val stock: Map<Int, Boolean>)

    @Test
    fun buildsObjects() {
        checkThat(anyValue {
            Order(
                id = anyInt(0, 1000).value,
                items = anyList(anyElement(setOf("a", "b")), 1..3).value,
                tags = anySet(anyInt(0, 5), 1..3).value,
                stock = anyMap(anyInt(0, 5), anyBoolean(), 1..3).value
            )
        }).satisfies { it.id in 0..1000 && it.items.size in 1..3 && it.tags.size in 1..3 && it.stock.size in 1..3 }
    }

    @Test
    fun customSamplesCombine() {
        val order = anyValue { anyInt(0, 5).value to anyChar('a', 'b').value }
        checkThat(anyList(anyPair(order, anyOrNull(order)), 1..3))
            .satisfies { list -> list.all { it.first.first in 0..5 && it.first.second in 'a'..'b' } }
    }

    @Test
    fun sequencesAcceptSamples() {
        checkThat(system { mutableListOf<Int>() })
            .behavesLike { mutableListOf<Int>() }
            .underRandomOperations(anyInt(0, 5))
            .whenApplying { model, list, value -> value in 0..5 && model.add(value) && list.add(value) }
        checkThat(system { mutableListOf<Int>() })
            .underRandomOperations(anyInt(0, 5))
            .satisfies { list, value -> value in 0..5 && list.add(value) }
    }

    @Test
    fun nestedChecksDoNotNeedAResult() {
        var checked = 0
        checkThat(everyValue(1..3)).passesChecks { size ->
            checkThat(anyList(anyInt(), size..size)).satisfies { it.size == size }
            checked++
        }
        checkThat(everyPair(1..2, 1..2)).passesChecks { _, _ -> checked++ }
        checkThat(anyTriple(anyInt(), anyInt(), anyInt(), iterations = 3)).passesChecks { _, _, _ -> checked++ }
        assertEquals(10, checked)
        assertThrows(AssertionError::class.java) {
            checkThat(everyValue(1..3)).passesChecks { checkThat(everyValue(0..it)).satisfies { n -> n < 2 } }
        }
    }

    private sealed interface Command {
        data object Stop : Command
        data class Move(val distance: Int) : Command
    }

    @Test
    fun weightedChoicesFollowTheirWeights() {
        val command = anyWeighted(
            1 to anyOf(Command.Stop),
            3 to anyValue { Command.Move(anyInt(1, 5).value) }
        )
        val commands = with(Random(1)) { List(4000) { command.value } }
        val moves = commands.filterIsInstance<Command.Move>()
        assertTrue(moves.size in 2800..3200)
        assertEquals((1..5).toSet(), moves.map { it.distance }.toSet())
        assertThrows(IllegalArgumentException::class.java) { anyWeighted<Int>() }
        assertThrows(IllegalArgumentException::class.java) { anyWeighted(0 to anyInt()) }
    }

    @Test
    fun weightedChoicesShrinkTowardTheFirst() {
        val error = assertThrows(AssertionError::class.java) {
            checkThat(anyList(anyWeighted(1 to anyOf(1), 1 to anyOf(2)), seed = 1)).satisfies { it.size < 2 }
        }
        assertEquals("input=[1, 1]", error.message!!.substringAfter("Simplest failure found: "))
    }

    @Test
    fun valuesUseTheGeneratorRandom() {
        fun generate(seed: Int) = with(Random(seed)) { List(20) { anyInt().value } }
        assertEquals(generate(1), generate(1))
    }

    @Test
    fun simplifiesValues() {
        val error = assertThrows(AssertionError::class.java) {
            checkThat(anyValue(seed = 1) { anyList(anyInt(0, 1000)).value })
                .satisfies { it.size < 3 }
        }
        assertEquals("input=[0, 0, 0]", error.message!!.substringAfter("Simplest failure found: "))
    }
}
