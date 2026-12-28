// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingTest {
    private val en = Notation('.', ',')
    private val pt = Notation(',', '.')

    private fun read(text: String, notation: Notation? = null) = Reading.formula(text, notation)?.code

    @Test
    fun symbols() {
        assertEquals("1+2*3/4-5", read("1 + 2 × 3 ÷ 4 − 5"))
        assertEquals("2*3", read("2x3 ="))
        assertEquals("2^3", read("2**3"))
        assertEquals("√(9)+π", read("sqrt(9) + PI"))
        assertEquals("asin(1)+asin(1)+asin(1)", read("asin(1)+arcsin(1)+sin⁻¹(1)"))
        assertEquals("sin(30)+tan(45)", read("sen(30)+tg(45)"))
        assertEquals("log(100)", read("log10(100)"))
        assertEquals("e^(2)", read("exp(2)"))
        assertEquals("5²+5^3", read("5²+5³"))
        assertEquals("15%", read("15%"))
        assertEquals("2e^2", read("2e^2"))
    }

    @Test
    fun marks() {
        assertEquals("1234.5", read("1,234.5"))
        assertEquals("1234.5", read("1.234,5"))
        assertEquals("1234567", read("1,234,567"))
        assertEquals("1234567.89", read("1.234.567,89"))
        assertEquals("1.5", read("1,5"))
        assertEquals("1.5", read("1.5", pt))
        assertEquals("1234", read("1.234", pt))
        assertEquals("1.234", read("1,234", pt))
        assertEquals("1234", read("1,234", en))
        assertEquals("1.234", read("1.234"))
        assertEquals("1.234", read("1,234"))
        assertEquals(".5", read(",5"))
        assertEquals("1234.5", read("1 234,5"))
        assertNull(read("1,23,4"))
        assertNull(read("1.2.3"))
    }

    @Test
    fun powersOfTen() {
        assertEquals("1.5*10^-3", read("1.5E-3"))
        assertEquals("2/(1.5*10^10)", read("2/1.5e+10"))
    }

    @Test
    fun unknown() {
        for (text in listOf("", "  ", "=", "hello", "log2(8)", "0x1f", "max(1,2)", "3 apples", "$5")) assertNull(text, read(text))
    }

    @Test
    fun keys() {
        assertEquals(listOf(Key.D7, Key.Point, Key.Point, Key.Add, Key.Multiply, Key.Divide, Key.Pi, Key.E, Key.Root, Key.Close, null, null), "7.,+*/pe√)k ".map(Reading::key))
    }
}
