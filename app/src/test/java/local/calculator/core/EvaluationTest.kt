// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluationTest {
    private fun formula(text: String) = Reading.formula(text) ?: error("cannot read $text")

    private fun outcome(text: String, degrees: Boolean = false) = Calculation.evaluate(formula(text), degrees)

    /** What a line of [room] characters shows. */
    private fun show(text: String, room: Int = 16, degrees: Boolean = false): String =
        when (val outcome = outcome(text, degrees)) {
            is Outcome.Result -> outcome.digits.line(room, Notation.Plain).window(0, room).text
            is Outcome.Failure -> outcome.name
        }

    @Test
    fun arithmetic() {
        assertEquals("7", show("1+2*3"))
        assertEquals("0.3", show("0.1+0.2"))
        assertEquals("0", show("1/3+1/3+1/3-1"))
        assertEquals("−4", show("-2^2"))
        assertEquals("512", show("2^3^2"))
        assertEquals("0.125", show("2^-3"))
        assertEquals("8", show("5--3"))
        assertEquals("−15", show("5*-3"))
        assertEquals("1", show("10^50+1-10^50"))
        assertEquals("120", show("5!"))
        assertEquals("49", show("7²"))
        // Too long to show, but not to go on with.
        assertEquals("100", show("10^1000000/10^999998"))
        assertEquals("1", show("1^10^30"))
        assertEquals("0", show("0^10^30"))
        assertEquals("1", show("(-1)^10^30"))
        assertEquals("1,234,567", show("1234567"))
    }

    /** What is not written is understood as Android's calculator does. */
    @Test
    fun whatIsLeftOut() {
        assertEquals("12", show("2(6)"))
        assertEquals("6.2831853071795…", show("2π"))
        assertEquals("9", show("(1+2)(3"))
        assertEquals("5", show("5+"))
        assertEquals("5", show("5*-"))
        assertEquals("4", show("√16"))
        assertEquals("6", show("√9!"))
        assertEquals("6", show("2√9"))
        assertEquals("0.5", show(".5"))
        assertEquals("5", show("5."))
    }

    @Test
    fun percent() {
        assertEquals("220", show("200+10%"))
        assertEquals("180", show("200-10%"))
        assertEquals("20", show("200*10%"))
        assertEquals("0.05", show("5%"))
        assertEquals("200.1", show("200+(10)%"))
        assertEquals("221", show("200+10%+1"))
        assertEquals("440", show("(200+10%)*2"))
        // Here the percent sign belongs to a product.
        assertEquals("200.2", show("200+10%*2"))
    }

    @Test
    fun functions() {
        assertEquals("0.5", show("sin(30)", degrees = true))
        assertEquals("0.5", show("sin(π/6)"))
        assertEquals("0", show("sin(180)", degrees = true))
        assertEquals("45", show("atan(1)", degrees = true))
        assertEquals("60", show("acos(0.5)", degrees = true))
        assertEquals("1", show("tan(45)", degrees = true))
        assertEquals("3", show("log(1000)"))
        assertEquals("1", show("ln(e)"))
        assertEquals("5", show("ln(e^2)+log(1000)").replace("5.0000000000000…", "5"))
        assertEquals("−0.988031624092…", show("sin(30)"))
        assertEquals("1.7320508075688…", show("tan(60)", degrees = true))
        assertEquals("3", show("√3^2"))
        assertEquals("100000000000000000000", show("tan(atan(10^20))", room = 32).replace(",", "").substringBefore("."))
    }

    @Test
    fun failures() {
        assertEquals("DivisionByZero", show("1/0"))
        assertEquals("DivisionByZero", show("1/(1/3*3-1)"))
        assertEquals("DivisionByZero", show("tan(90)", degrees = true))
        assertEquals("Undefined", show("√-1"))
        assertEquals("Undefined", show("ln(0)"))
        assertEquals("Undefined", show("asin(2)"))
        assertEquals("Undefined", show("0.5!"))
        assertEquals("Undefined", show("(-1)!"))
        assertEquals("Syntax", show("(2+3))"))
        assertEquals("Syntax", show("()"))
        assertEquals("Syntax", show("2*/3"))
        assertEquals("Syntax", show("1..2".replace("..", ".") + "%π)"))
        for (large in listOf("10^10^7", "10^10^9", "(-7)^10^30", "(-2)^10^30", "9^1000000²²²²²", "10^6!^2", "300000!", "9^9^9^9")) assertEquals("TooLarge", show(large))
        assertEquals("OutOfRange", show("e^10^12"))
    }

    /** A computation without an end is stopped, and does not go on behind the back of the app. */
    @Test
    fun timeouts() = runBlocking {
        // Equal, but nothing here knows it: comparing them with zero takes long and leads to nothing.
        val endless = formula("1/(√11*√13-√143)")
        assertEquals(Outcome.Failure.OutOfRange, Calculation.run(endless, false, Calculation.LONG))
        val before = System.nanoTime()
        val outcome = Calculation.run(endless, false, 300)
        assertTrue("$outcome", outcome == Outcome.Failure.TooLong || outcome == Outcome.Failure.OutOfRange)
        assertTrue(System.nanoTime() - before < 3_000_000_000)
        Thread.sleep(1500)
        assertEquals(0, Thread.getAllStackTraces().keys.count { it.name == "calculation" && it.isAlive })
        assertEquals("6", ((Calculation.run(formula("3!"), false, Calculation.QUICK) as Outcome.Result).digits.short()))
    }

    /** An earlier result goes on with all its digits, and with the angles it was worked out with. */
    @Test
    fun answers() {
        val third = Answer(formula("1/3"), false, "0.333333333…")
        assertEquals("1", ((Calculation.evaluate(Formula.of(third, Key.Multiply, Key.D3), false) as Outcome.Result).digits.short()))
        val half = Answer(formula("sin(30)"), true, "0.5")
        assertEquals("1", ((Calculation.evaluate(Formula.of(half, Key.Multiply, Key.D2), false) as Outcome.Result).digits.short()))
        // A long day of adding to the last result.
        var chain = formula("1/3")
        repeat(300) { chain = Formula.of(Answer(chain, false, "x"), Key.Add, Key.D1) }
        val outcome = runBlocking { Calculation.run(chain, false, Calculation.NORMAL) } as Outcome.Result
        assertEquals("901/3", outcome.digits.fraction()!!.text)
    }

    @Test
    fun interesting() {
        assertEquals(listOf(false, false, false, true, true, true), listOf("5", "-5", "5+", "5+1", "π", "5!").map { formula(it).isInteresting })
        assertTrue(formula("sin(1)").turns)
        assertTrue(!formula("ln(1)").turns)
    }
}
