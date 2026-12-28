// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypingTest {
    /** Types [keys] one after the other; "p" is the key for both parentheses, "<" deletes, "L" goes left. */
    private fun type(keys: String, start: Typing = Typing()): Typing {
        var typing = start
        for (c in keys) typing = when (c) {
            'p' -> typing.parenthesis()
            '<' -> typing.erase()
            'L' -> typing.moveTo(typing.cursor - 1)
            else -> typing.type(Key.entries.first { it.code == c.toString() })
        }
        return typing
    }

    private fun typed(keys: String) = type(keys).formula.code

    @Test
    fun operators() {
        assertEquals("1+2", typed("1+2"))
        assertEquals("1*2", typed("1+*2"))
        assertEquals("1*-2", typed("1*-2"))
        assertEquals("1+2", typed("1*-+2"))
        assertEquals("1-2", typed("1+-2"))
        assertEquals("1-2", typed("1--2"))
        assertEquals("-2", typed("-2"))
        assertEquals("-2", typed("+*/-2"))
        assertEquals("(-2", typed("(+-2"))
        assertEquals("-2", typed("-+2"))
        assertEquals("5%", typed("%!5%"))
        assertEquals("5%*2", typed("5%*2"))
    }

    @Test
    fun points() {
        assertEquals("1.23", typed("1.2.3"))
        assertEquals("1.2+3.4", typed("1.2+3.4"))
        assertEquals("12.3", typed("12.3LLLL.".dropLast(1)))
        assertEquals("12.3", typed("12.3LLLL."))
    }

    @Test
    fun parentheses() {
        assertEquals("(1+2)", typed("p1+2p"))
        assertEquals("2(3)(", typed("2p3pp"))
        assertEquals("((1))", typed("pp1pp"))
        assertEquals("1+(", typed("1+p"))
        assertEquals("1", typed(")1)"))
    }

    @Test
    fun cursor() {
        assertEquals("1423", typed("123LL4"))
        assertEquals("13", typed("123L<"))
        assertEquals("2*3", typed("2+3LL*"))
        assertEquals("2*3", typed("2+3L*"))
        assertEquals("2*-3", typed("2-3LL*"))
        assertEquals("2-3", typed("2+3LL-"))
        val typing = type("12L3")
        assertEquals("132", typing.formula.code)
        assertEquals(2, typing.cursor)
        assertEquals("", typed("<<"))
    }

    @Test
    fun answers() {
        val answer = Formula.of(Answer(Formula.of(Key.D1, Key.Divide, Key.D3), false, "0.33…"))
        val code = "{r0.33…|1/3}"
        assertEquals(code, Typing().insert(answer).formula.code)
        assertEquals("2*$code", type("2").insert(answer).formula.code)
        assertEquals("2+$code", type("2+").insert(answer).formula.code)
        assertEquals("$code*2", type("2", Typing().insert(answer)).formula.code)
        assertEquals("$code+2", type("+2", Typing().insert(answer)).formula.code)
        val before = type("2", Typing().insert(answer).moveTo(0))
        assertEquals("2*$code", before.formula.code)
        assertEquals(1, before.cursor)
        assertEquals("", type("<", Typing().insert(answer)).formula.code)
    }

    /** What is kept is read back as it was, also with results in results. */
    @Test
    fun codes() {
        val inner = Answer(Formula.of(Key.Sin, Key.D3, Key.D0, Key.Close), true, "0.5")
        val outer = Answer(Formula.of(inner, Key.Add, Key.ArcTan, Key.E), false, "1.7E−12")
        for (formula in listOf(Formula.Empty, Formula(Key.entries), Formula.of(outer, Key.Square, inner))) assertEquals(formula, Formula.parse(formula.code))
        for (wrong in listOf("1+x", "{", "{d", "{d0.5", "{d0.5|1", "1}")) assertNull(wrong, Formula.parse(wrong))
    }
}
