// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigitsTest {
    private fun digits(text: String, degrees: Boolean = false) =
        (Calculation.evaluate(Reading.formula(text)!!, degrees) as Outcome.Result).digits

    private fun show(text: String, room: Int = 12) = digits(text).line(room, Notation.Plain).window(0, room).text

    @Test
    fun fits() {
        assertEquals("0", show("0"))
        assertEquals("12,345,678", show("12345678"))
        assertEquals("−1,234.5", show("-1234.5"))
        assertEquals("0.3333333333…".take(11) + "…", show("1/3"))
        assertEquals("0.0000025", show("2.5/10^6"))
        assertEquals("100,000,000", show("10^8"))
        // Without room for the separators, the number still goes first.
        assertEquals("123456789012", show("123456789012"))
    }

    @Test
    fun powersOfTen() {
        assertEquals("1.0E13", show("10^13"))
        assertEquals("1.0E−13", show("1/10^13"))
        assertEquals("−2.5E−9", show("-2.5/10^9"))
        assertEquals("3.3333333…E19".length, show("10^20/3", 13).length)
        assertEquals("3.3333333…E19", show("10^20/3", 13))
        assertEquals("2.6525285…E32", show("30!", 13))
        assertEquals("1.234567E13", show("12345670000000", 12))
        assertEquals("3.333333…E−21", show("1/(3*10^20)", 13))
        assertEquals("3.3333…E−2001", show("1/(3*10^2000)", 13))
    }

    /** Sliding along the line loses nothing and repeats nothing. */
    @Test
    fun windows() {
        for ((text, whole) in listOf("1/7" to "0.142857142857142857142857142857", "100!" to null, "2^100/2^60" to "1,099,511,627,776", "2^-40" to null)) {
            val digits = digits(text)
            for (room in 8..20) {
                val line = digits.line(room, Notation.Plain)
                var read = ""
                var at = 0
                while (read.length < 60) {
                    val window = line.window(at, room)
                    assertTrue("${window.text} is too long for $room", window.text.length <= maxOf(room, 3 + line.exponent.toString().length + 1))
                    val body = window.text.substringBefore('E').trim(Formula.ELLIPSIS)
                    read += body.drop(maxOf(read.length - (if (window.from > 0) window.from + 1 else 0), 0))
                    if (!window.canGoOn) break
                    at = minOf(window.until - 1, line.last(room))
                }
                // Without the separators, which are left out where there is no room for them.
                if (line.exponent == null && whole != null && "," in read == "," in whole) assertTrue("$read for $text in $room", whole.startsWith(read.take(whole.length)) || read.startsWith(whole))
                if (text == "100!") assertTrue(read, read.replace(".", "").startsWith("93326215443944152681699238856266700490715968264381"))
                if (text == "2^-40" && line.exponent != null) assertEquals("9.094947017729282379150390625", read)
            }
        }
    }

    @Test
    fun windowsOfEndlessNumbers() {
        val line = digits("π").line(12, Notation.Plain)
        val first = line.window(0, 12)
        assertEquals("3.141592653…", first.text)
        assertTrue(first.canGoOn)
        assertFalse(first.isWhole)
        val far = line.window(1000, 12)
        assertEquals("…9380952572…", far.text)
        assertEquals(1009, line.decimalsUntil(far.until))
        assertEquals(Line.MOST, line.last(12))
    }

    @Test
    fun signs() {
        assertFalse(digits("1/3-1/3").isNegative)
        assertTrue(digits("-1/10^40").isNegative)
        assertTrue(digits("1/3-1").isNegative)
        assertEquals("−0.66666…", show("1/3-1", 9))
        // Zero, but not known to be: it is not given a sign or an end.
        assertEquals("0.00000…", show("√11*√13-√143", 8))
    }

    @Test
    fun written() {
        val pt = Notation(',', '.')
        assertEquals("1.234.567,25", digits("1234567.25").line(20, pt).window(0, 20).text)
        assertEquals("1234567,25", digits("1234567.25").exact(100, pt))
        assertEquals("93326215443944152681699238856266700490715968264381621468592963895217599993229915608941463976156518286253697920827223758251185210916864000000000000000000000000", digits("100!").exact(1000, pt))
        assertNull(digits("1/3").exact(1000, pt))
        assertNull(digits("100!").exact(100, pt))
        assertEquals("−0,33333", digits("-1/3").written(5, pt))
        assertEquals("0,333333333…", pt.localized(digits("1/3").short()))
    }

    @Test
    fun fractions() {
        assertEquals("1/3", digits("1/3").fraction()!!.text)
        assertEquals("−7/3", digits("-14/6").fraction()!!.text)
        assertEquals("−2 1/3", digits("-14/6").fraction()!!.mixed)
        assertNull(digits("1/3").fraction()!!.mixed)
        assertNull(digits("4/2").fraction())
        assertEquals("1/4", digits("0.25").fraction()!!.text)
        assertEquals("√2/2", digits("sin(45)", degrees = true).fraction()!!.text)
        assertEquals("π/4", digits("atan(1)").fraction()!!.text)
        assertEquals("−3π/4", digits("-3π/4").fraction()!!.text)
        assertEquals("2π", digits("2π").fraction()!!.text)
        assertEquals("e", digits("e").fraction()!!.text)
        assertEquals("3ln(2)", digits("ln(8)").fraction()!!.text)
        assertNull(digits("√11").fraction())
    }
}
