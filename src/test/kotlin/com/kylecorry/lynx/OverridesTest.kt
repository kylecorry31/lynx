package com.kylecorry.lynx

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class OverridesTest {
    @AfterEach
    fun clear() {
        System.clearProperty("lynx.seed")
        System.clearProperty("lynx.iterations.multiplier")
    }

    private fun inputs(seed: Int): List<Int> {
        val inputs = mutableListOf<Int>()
        checkProperty(5, seed, { nextInt() }) { inputs.add(it) }
        return inputs
    }

    private fun operations(seed: Int): List<Int> {
        val operations = mutableListOf<Int>()
        checkStateMachine(5, 2, seed, { }, { }, { nextInt() }) { _, _, value -> operations.add(value) }
        return operations
    }

    @Test
    fun overridesTheSeed() {
        val inputs = inputs(9)
        val operations = operations(9)
        System.setProperty("lynx.seed", "9")
        assertEquals(inputs, inputs(1))
        assertEquals(operations, operations(1))
    }

    @Test
    fun randomizesTheSeed() {
        System.setProperty("lynx.seed", "random")
        assertNotEquals(inputs(1), inputs(1))
        assertNotEquals(operations(1), operations(1))
    }

    @Test
    fun multipliesIterations() {
        System.setProperty("lynx.iterations.multiplier", "3")
        assertEquals(15, inputs(1).size)
        assertEquals(30, operations(1).size)
    }

    @Test
    fun rejectsInvalidOverrides() {
        System.setProperty("lynx.seed", "abc")
        assertThrows<IllegalArgumentException> { inputs(1) }
        System.clearProperty("lynx.seed")
        for (multiplier in listOf("0", "-1", "abc")) {
            System.setProperty("lynx.iterations.multiplier", multiplier)
            assertThrows<IllegalArgumentException> { inputs(1) }
        }
    }
}
