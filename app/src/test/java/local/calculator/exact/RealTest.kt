// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.exact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Random
import kotlin.math.abs

/** The constructive reals against known digits, against each other, and against Java's own floating point. */
class RealTest {
    private fun real(numerator: Long, denominator: Long = 1) = Real.valueOf(numerator).divide(Real.valueOf(denominator))

    /** The first [count] decimals, rounded down. */
    private fun Real.decimals(count: Int): String {
        val scaled = multiply(Real.valueOf(BigInteger.TEN.pow(count))).approximate(-20).shiftRight(20)
        return BigDecimal(scaled, count).toPlainString()
    }

    private fun assertSame(expected: Real, actual: Real, bits: Int = -2000) =
        assertTrue("$expected and $actual differ", expected.subtract(actual).approximate(bits).abs() <= BigInteger.ONE)

    private fun assertClose(expected: Double, actual: Real, about: String) {
        val value = actual.approximate(-80).toBigDecimal().divide(BigInteger.TWO.pow(80).toBigDecimal()).toDouble()
        assertTrue("$about: $value instead of $expected", abs(expected - value) <= 1e-13 * maxOf(1.0, abs(expected)))
    }

    @Test
    fun constants() {
        assertEquals("3.14159265358979323846264338327950288419716939937510582097494459230781640628620899", Real.PI.decimals(80))
        assertEquals("2.71828182845904523536028747135266249775724709369995957496696762772407663035354759", Real.ONE.exp().decimals(80))
        assertEquals("0.69314718055994530941723212145817656807550013436025525412068000949339362196969471", Real.valueOf(2).ln().decimals(80))
        assertEquals("1.41421356237309504880168872420969807856967187537694807317667973799073247846210703", Real.valueOf(2).sqrt().decimals(80))
        // The digits from the 1000th on, "...2164201989 38095...", as in every table.
        assertTrue(Real.PI.decimals(1000).endsWith("2164201989"))
    }

    @Test
    fun likeFloatingPoint() {
        val random = Random(37)
        repeat(400) {
            // Not larger than 100, or rounding the angle itself would count.
            val d = 1L + random.nextInt(100_000)
            val n = random.nextLong(200 * d) - 100 * d
            val x = real(n, d)
            val v = n.toDouble() / d
            assertClose(kotlin.math.sin(v), x.sin(), "sin $v")
            assertClose(kotlin.math.cos(v), x.cos(), "cos $v")
            assertClose(kotlin.math.atan(v), x.atan(), "atan $v")
            assertClose(kotlin.math.exp(v), x.exp(), "exp $v")
            if (v > 0) assertClose(kotlin.math.ln(v), x.ln(), "ln $v")
            if (v > 0) assertClose(kotlin.math.sqrt(v), x.sqrt(), "sqrt $v")
            val part = real(random.nextInt(2001) - 1000L, 1000)
            assertClose(kotlin.math.asin(part.approximate(-60).toDouble() / (1L shl 60)), part.asin(), "asin")
        }
    }

    @Test
    fun inversesUndoEachOther() {
        for (x in listOf(real(1, 3), real(7, 2), real(1, 1_000_000), real(123_456_789), Real.PI)) {
            assertSame(x, x.sqrt().multiply(x.sqrt()))
            assertSame(x, x.ln().exp())
            assertSame(x, x.atan().let { it.sin().divide(it.cos()) })
            assertSame(Real.ONE, x.multiply(x.inverse()))
            assertSame(Real.ONE, x.sin().multiply(x.sin()).add(x.cos().multiply(x.cos())))
        }
        for (x in listOf(real(1, 3), real(-70), Real.PI)) assertSame(x.negate().exp(), x.exp().inverse(), -300)
        for (x in listOf(real(1, 3), real(-999_999, 1_000_000), real(0), real(1, 7).negate())) assertSame(x, x.asin().sin())
        assertSame(Real.PI, Real.ONE.asin().multiply(Real.valueOf(2)))
        assertSame(Real.PI.negate(), Real.valueOf(-1).asin().multiply(Real.valueOf(2)))
    }

    /** Where ordinary calculators fail: a very large angle, and the difference of two nearly equal numbers. */
    @Test
    fun hardCases() {
        val large = Real.valueOf(BigInteger.TEN.pow(20))
        assertSame(large, large.atan().let { it.sin().divide(it.cos()) })
        assertSame(large.sin().negate(), large.add(Real.PI).sin())
        val tiny = Real.valueOf(BigInteger.TEN.pow(40)).inverse()
        assertSame(real(1, 2), Real.ONE.add(tiny).sqrt().subtract(Real.ONE).divide(tiny), -120)
        assertSame(Real.valueOf(-1), Real.PI.cos())
    }

    /** What was computed before must not change the answer for another precision by more than it may be off. */
    @Test
    fun precisionsAgree() {
        val make = listOf<() -> Real>(
            { Real.valueOf(7).sqrt() }, { Real.valueOf(5).ln() }, { real(22, 7).sin() }, { real(-9, 4).exp() }, { real(5).atan() },
            { Real.PI.inverse() }, { Real.PI.multiply(Real.valueOf(3).sqrt()) }, { real(-1, 3).asin() },
        )
        for (new in make) {
            val exact = new().approximate(-3000)
            for (p in listOf(3, 1, 0, -1, -2, -7, -30, -64, -500, -2999)) {
                val error = new().approximate(p).shiftLeft(p + 3000).subtract(exact).abs()
                assertTrue("off by too much at $p", error <= BigInteger.ONE.shiftLeft(p + 3000))
            }
        }
    }

    @Test
    fun comparisons() {
        assertEquals(1, Real.PI.compareTo(real(355, 113).subtract(real(1, 1000))))
        assertEquals(-1, Real.PI.compareTo(real(355, 113)))
        assertEquals(0, Real.PI.compareTo(Real.PI.add(real(1, 1_000_000)), -10))
        assertEquals(-1, real(-1, 1_000_000).signum())
    }

    @Test
    fun domains() {
        assertThrows(ArithmeticException::class.java) { Real.valueOf(-2).sqrt().approximate(-10) }
        assertThrows(ArithmeticException::class.java) { Real.valueOf(-2).ln().approximate(-10) }
        assertThrows(ArithmeticException::class.java) { Real.valueOf(2).asin().approximate(-10) }
        assertThrows(Real.PrecisionOverflow::class.java) { Real.valueOf(BigInteger.TEN.pow(12)).exp().approximate(0) }
        Thread.currentThread().interrupt()
        assertThrows(Real.Aborted::class.java) { Real.valueOf(2).sqrt().approximate(-50) }
    }
}
