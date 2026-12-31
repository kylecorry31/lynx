package com.kylecorry.lynx

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AssumptionsTest {

    @Test
    fun skipsInputsInTheProperty() {
        var checked = 0
        checkThat(anyInt(-3, 3)).satisfies {
            assume(it != 0)
            checked++
            it != 0
        }
        assertEquals(100, checked)
        checkThat(everyValue(-3..3)).satisfies {
            assume(it != 0)
            it != 0
        }
        checkThat(everyPair(0..3, 0..3)).satisfies { a, b ->
            assume(b != 0)
            (a / b) * b + a % b == a
        }
    }

    @Test
    fun skipsInputsInTheGenerator() {
        checkThat(anyValue {
            val number = anyInt(0, 10).value
            assume(number % 2 == 0)
            number
        }).satisfies { it % 2 == 0 }
    }

    @Test
    fun failsWhenTooMuchIsSkipped() {
        val sampled = assertThrows(AssertionError::class.java) {
            checkThat(anyInt()).satisfies {
                assume(false)
                true
            }
        }
        assertTrue(sampled.message!!.startsWith("assume skipped too many inputs"), sampled.message)
        assertThrows(AssertionError::class.java) {
            checkThat(everyValue(1..3)).satisfies {
                assume(false)
                true
            }
        }
    }

    @Test
    fun simplifiedFailuresRespectAssumptions() {
        val error = assertThrows(AssertionError::class.java) {
            checkThat(anyInt(0, 1000, seed = 1)).satisfies {
                assume(it >= 200)
                it < 100
            }
        }
        assertTrue(error.message!!.endsWith("input=200"), error.message)
    }
}
