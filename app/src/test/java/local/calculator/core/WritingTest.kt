// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingTest {
    private val pt = Notation(',', '.')

    private fun formula(text: String) = Reading.formula(text)!!
    private fun write(formula: Formula, notation: Notation = Notation.Plain) = Writing.write(formula, notation).text

    @Test
    fun symbols() {
        assertEquals("2×3÷4−5", write(formula("2*3/4-5")))
        assertEquals("sin⁻¹(1)+√2²", write(formula("asin(1)+√2²")))
        assertEquals("1.234.567,8901+1.000", write(formula("1234567.8901+1000"), pt))
        assertEquals("100,000×12", write(formula("100000*12")))
    }

    @Test
    fun answers() {
        fun answer(text: String): Answer {
            val source = formula(text)
            return Answer.of(source, false, (Calculation.evaluate(source, false) as Outcome.Result).digits)
        }
        assertEquals("0,333333333…+1", write(Formula.of(answer("1/3"), Key.Add, Key.D1), pt))
        assertEquals("(−5)²", write(Formula.of(answer("2-7"), Key.Square)))
        assertEquals("−5+1", write(Formula.of(answer("2-7"), Key.Add, Key.D1)))
        assertEquals("1+(−5)", write(Formula.of(Key.D1, Key.Add, answer("2-7"))))
        // Kept as a value where there is an exact one, and else as the formula.
        assertEquals("-5", answer("2-7").formula.code)
        assertEquals("1/3", answer("(2-1)/3+0*4").formula.code)
        assertEquals("√2+1", answer("√2+1").formula.code)
        var total = answer("√2")
        repeat(3000) { total = Answer(Formula.of(total, Key.Add, Key.D1), false, "x") }
        val long = Answer.of(total.formula, false, (Calculation.evaluate(formula("√2+3000"), false) as Outcome.Result).digits)
        assertTrue(long.formula.code.startsWith("3001.41421356") && long.formula.code.length == 1005)
    }

    @Test
    fun cursor() {
        val written = Writing.write(formula("1234+sin(5)"), Notation.Plain)
        assertEquals("1,234+sin(5)", written.text)
        assertEquals(listOf(0, 2, 3, 4, 5, 6, 10, 11, 12), (0..8).map(written::offsetOf))
        assertEquals(listOf(0, 1, 1, 2, 3, 4, 5, 5, 6, 6, 6, 7, 8), (0..12).map(written::indexAt))
        assertEquals(0, Writing.write(Formula.Empty, Notation.Plain).indexAt(0))
    }
}
