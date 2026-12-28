// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import local.calculator.core.Formula
import local.calculator.core.Key
import local.calculator.core.Notation
import local.calculator.core.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** The keys pressed one after the other, and what is still there when the app comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CalculatorTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val history = History(ApplicationProvider.getApplicationContext(), null)

    private fun calculator() = Calculator(context, history, CoroutineScope(Dispatchers.Main), Dispatchers.Main)

    private fun Calculator.keys(keys: String) = keys.forEach { c ->
        if (c == '=') {
            finish()
            settle(this) { done || outcome is Outcome.Failure }
        } else press(Key.entries.first { it.code == "$c" })
    }

    private fun Calculator.shown(): String {
        settle(this)
        return when (val it = outcome!!) {
            is Outcome.Result -> it.digits.short()
            is Outcome.Failure -> it.name
        }
    }

    @Test
    fun goesOnWithAResult() {
        val calculator = calculator()
        calculator.keys("1/3=")
        assertTrue(calculator.done)
        calculator.keys("*3")
        assertFalse(calculator.done)
        assertEquals("{d0.333333333…|1/3}*3", calculator.typing.formula.code)
        calculator.keys("=")
        assertEquals("1", calculator.shown())
        // A number begins anew.
        calculator.keys("7")
        assertEquals("7", calculator.typing.formula.code)
        assertNull(calculator.outcome)
        assertEquals(listOf("{d0.333333333…|1/3}*3", "1/3"), calculator.entries.map { it.formula })
        assertEquals("0.3333333333333333333…", calculator.entries.last().shown)
    }

    @Test
    fun editsAfterAResult() {
        val calculator = calculator()
        calculator.keys("12+3=")
        calculator.erase()
        assertEquals("12+3", calculator.typing.formula.code)
        assertFalse(calculator.done)
        calculator.erase()
        assertEquals("12+", calculator.typing.formula.code)
        // A lone number is not worth a calculation.
        calculator.finish()
        assertFalse(calculator.busy || calculator.done)
    }

    @Test
    fun failures() {
        val calculator = calculator()
        calculator.keys("1/0")
        assertNull(calculator.outcome)
        calculator.keys("=")
        assertEquals(Outcome.Failure.DivisionByZero, calculator.outcome)
        assertFalse(calculator.done)
        assertTrue(calculator.entries.isEmpty())
        calculator.keys("5")
        assertEquals("1/05", calculator.typing.formula.code)
        assertEquals("0.2", calculator.shown())
    }

    /** Changing the unit of angles works out again what is typed, but leaves a finished result alone. */
    @Test
    fun angles() {
        val calculator = calculator()
        calculator.open(Formula.of(Key.Sin, Key.D3, Key.D0))
        assertEquals("0.5", calculator.shown())
        calculator.changeAngles(false)
        settle(calculator) { (calculator.outcome as? Outcome.Result)?.digits?.short() == "−0.98803162…" }
        calculator.changeAngles(true)
        settle(calculator) { (calculator.outcome as? Outcome.Result)?.digits?.short() == "0.5" }
        calculator.keys("=")
        calculator.changeAngles(false)
        assertEquals("{d0.5|0.5}", calculator.typing.formula.code)
    }

    @Test
    fun memory() {
        val calculator = calculator()
        calculator.keys("6*7=")
        calculator.keepInMemory()
        calculator.addToMemory()
        settle(calculator) { calculator.memory?.shown == "84" }
        calculator.addToMemory(subtract = true)
        settle(calculator) { calculator.memory?.shown == "42" }
        calculator.clear()
        calculator.keys("2+")
        calculator.recallMemory()
        assertEquals("44", calculator.shown())
        calculator.forgetMemory()
        assertNull(calculator.memory)
        // Without anything in it, adding begins with nothing.
        calculator.addToMemory(subtract = true)
        settle(calculator) { calculator.memory?.shown == "−44" }
    }

    @Test
    fun comesBack() {
        val calculator = calculator()
        calculator.keys("√2*√8")
        calculator.moveTo(2)
        val again = calculator()
        assertEquals("√2*√8", again.typing.formula.code)
        assertEquals(2, again.typing.cursor)
        assertEquals("4", again.shown())
        again.keys("=")
        val third = calculator()
        settle(third) { third.done && third.entries.size == 1 }
        assertEquals("4", third.shown())
        third.keys("+1")
        assertEquals("5", third.shown())
    }

    @Test
    fun history() {
        val calculator = calculator()
        for (sum in listOf("1+1=", "2+2=", "3+3=")) calculator.keys(sum)
        settle(calculator) { calculator.entries.size == 3 }
        assertEquals(listOf("6", "4", "2"), calculator.entries.map { it.shown })
        val middle = calculator.entries[1]
        calculator.delete(middle)
        settle(calculator) { history.all().size == 2 }
        calculator.restore(middle)
        settle(calculator) { calculator.entries.size == 3 }
        assertEquals(listOf("6", "4", "2"), calculator.entries.map { it.shown })
        assertEquals(calculator.entries.toList(), history.all())
        calculator.keys("5*")
        calculator.useResult(calculator.entries.last())
        settle(calculator) { calculator.typing.formula.items.size == 3 }
        assertEquals("5*{d2|2}", calculator.typing.formula.code)
        calculator.useFormula(middle)
        assertEquals("2+2", calculator.typing.formula.code)
        calculator.keepsHistory = false
        calculator.keys("=")
        assertEquals(3, history.all().size)
        calculator.clearHistory()
        settle(calculator) { history.all().isEmpty() }
    }

    @Test
    fun pasting() {
        val calculator = calculator()
        assertTrue(calculator.paste("R$ 1.234,56".removePrefix("R$ "), Notation(',', '.')))
        assertEquals("1234.56", calculator.typing.formula.code)
        assertFalse(calculator.paste("good morning", Notation.Plain))
        assertEquals("1234.56", calculator.typing.formula.code)
    }

    @Test
    fun languages() {
        assertEquals(Notation(',', '.'), notation(Locale.forLanguageTag("pt-BR")))
        assertEquals(Notation('.', ','), notation(Locale.US))
        val formula = Formula.of(Key.Sin, Key.D1, Key.D2, Key.Point, Key.D5, Key.Close, Key.Subtract, Key.Pi)
        assertEquals("sine open parenthesis 12.5 close parenthesis minus pi", spoken(formula, Notation.Plain, context.resources))
    }
}
