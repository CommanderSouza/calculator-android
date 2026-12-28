// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.exact

import java.math.BigInteger

/**
 * A real number that can be computed to any precision. It is not a list of digits but a way to get them:
 * [approximate] gives as many as are asked for, and the operations below ask their operands for just enough.
 *
 * The idea is Hans Boehm's, whose "constructive reals" are behind Android's calculator; this is an implementation of its
 * own. Two such numbers can be told apart when they differ, but never proven equal, so a comparison without a limit
 * gives up on equal ones in the end. [UnifiedReal] knows the usual cases in which an exact answer exists.
 *
 * Any thread may use a number. Interrupting the thread stops a computation with [Aborted].
 */
abstract class Real {
    private var known: BigInteger? = null
    private var knownAt = 0

    /** An integer n with |n * 2^[p] - this| < 2^[p]. A negative [p] asks for bits after the point. */
    @Synchronized
    fun approximate(p: Int): BigInteger {
        if (p < -LIMIT || p > LIMIT) throw PrecisionOverflow()
        known?.let { if (knownAt <= p) return it.scaled(knownAt - p) }
        if (Thread.interrupted()) throw Aborted()
        return compute(p).also {
            known = it
            knownAt = p
        }
    }

    protected abstract fun compute(p: Int): BigInteger

    /**
     * An m with 2^(m-2) < |this| < 2^m, or null when |this| < 2^([limit]+1), in which case it may be zero.
     * Without a limit it goes on until it finds one, and for zero that ends with an exception.
     */
    internal fun magnitude(limit: Int = -DEEPEST): Int? {
        var p = maxOf(limit, 0)
        while (true) {
            val a = approximate(p).abs()
            if (a > BigInteger.ONE) return p + a.bitLength()
            if (p <= limit) {
                if (limit == -DEEPEST) throw PrecisionOverflow()
                return null
            }
            p = maxOf(limit, p + p / 2 - 16)
        }
    }

    fun add(other: Real): Real = Sum(this, other)
    fun subtract(other: Real): Real = Sum(this, other.negate())
    fun negate(): Real = Negative(this)
    fun abs(): Real = Absolute(this)
    fun multiply(other: Real): Real = Product(this, other)
    fun inverse(): Real = Inverse(this)
    fun divide(other: Real): Real = Product(this, Inverse(other))

    /** Fails with an [ArithmeticException], when it is computed, for a negative number. */
    fun sqrt(): Real = SquareRoot(this)

    internal fun timesPowerOfTwo(n: Int): Real = if (n == 0) this else Shifted(this, n)

    fun exp(): Real {
        // this = n ln 2 + r, with r small
        val n = divide(LN2).approximate(0)
        if (n.bitLength() > 27) throw PrecisionOverflow()
        return Exponential(subtract(LN2.multiply(valueOf(n)))).timesPowerOfTwo(n.toInt())
    }

    fun ln(): Real {
        val m = magnitude()!!
        if (approximate(m - 4).signum() < 0) throw ArithmeticException("ln(negative)")
        // this = 2^(m-1) x, with 1/2 < x < 2, and ln x = 2 artanh((x - 1) / (x + 1))
        val x = timesPowerOfTwo(1 - m)
        val part = ArcTangent(x.subtract(ONE).divide(x.add(ONE)), hyperbolic = true).timesPowerOfTwo(1)
        return part.add(LN2.multiply(valueOf((m - 1).toLong())))
    }

    /** Splits this into quarter turns and the rest, which is less than 1. */
    private fun quarters(): Pair<Int, Real> {
        val quarter = PI.timesPowerOfTwo(-1)
        // Within 1/16, and then rounded to the nearest, which leaves a rest of less than 9/16 of a quarter turn.
        val n = divide(quarter).approximate(-4).scaled(-4)
        return n.mod(FOUR).toInt() to subtract(quarter.multiply(valueOf(n)))
    }

    fun sin(): Real {
        val (n, rest) = quarters()
        val part: Real = Wave(rest, cosine = n % 2 == 1)
        return if (n >= 2) part.negate() else part
    }

    fun cos(): Real {
        val (n, rest) = quarters()
        val part: Real = Wave(rest, cosine = n % 2 == 0)
        return if (n == 1 || n == 2) part.negate() else part
    }

    fun atan(): Real {
        // |this| < 3/8 for sure
        if (approximate(-4).abs() <= FIVE) return ArcTangent(this)
        // Halving the angle twice makes it at most an eighth of a half turn, however large this is.
        return ArcTangent(halfAngle().halfAngle()).timesPowerOfTwo(2)
    }

    /** tan(a/2) for this = tan(a). */
    private fun halfAngle() = divide(ONE.add(ONE.add(multiply(this)).sqrt()))

    /** Fails with an [ArithmeticException], when it is computed, outside of -1 to 1. */
    fun asin(): Real = divide(ONE.add(ONE.subtract(multiply(this)).sqrt())).atan().timesPowerOfTwo(1)

    /** 1 or -1 when this is known to be larger or smaller than [other], or 0 when they are within 2^[a] of each other. */
    fun compareTo(other: Real, a: Int): Int {
        val difference = approximate(a - 2).subtract(other.approximate(a - 2))
        return if (difference.abs() <= BigInteger.ONE) 0 else difference.signum()
    }

    /** Ends with an exception for equal numbers. */
    fun compareTo(other: Real): Int {
        var a = -20
        while (true) {
            val result = compareTo(other, a)
            if (result != 0) return result
            if (a < -DEEPEST) throw PrecisionOverflow()
            a *= 2
        }
    }

    fun signum(a: Int): Int = compareTo(ZERO, a)

    /** Ends with an exception for zero. */
    fun signum(): Int = compareTo(ZERO)

    /** Ten decimals, for messages. */
    override fun toString(): String = approximate(-40).toBigDecimal().divide(BigInteger.TWO.pow(40).toBigDecimal())
        .setScale(10, java.math.RoundingMode.HALF_EVEN).toPlainString()

    /** The thread was interrupted. */
    class Aborted : RuntimeException()

    /** The computation needs more digits than make sense, as when dividing by a zero that was not recognised as one. */
    class PrecisionOverflow : RuntimeException()

    companion object {
        /** No precision goes beyond this, so that the arithmetic on precisions cannot overflow. */
        private const val LIMIT = 1 shl 28

        /**
         * A number that is still zero after this many bits, some 40,000 digits, is not looked into any further: each
         * step takes longer than the last, and cannot be stopped in the middle.
         */
        private const val DEEPEST = 1 shl 17
        private val FOUR = BigInteger.valueOf(4)
        private val FIVE = BigInteger.valueOf(5)

        @JvmStatic
        fun valueOf(n: BigInteger): Real = Whole(n)

        @JvmStatic
        fun valueOf(n: Long): Real = Whole(BigInteger.valueOf(n))

        @JvmField
        val ZERO: Real = valueOf(0)

        @JvmField
        val ONE: Real = valueOf(1)

        /** Machin's formula. */
        @JvmField
        val PI: Real = ArcTangentsOfInverses(listOf(16 to 5, -4 to 239), hyperbolic = false)

        internal val LN2: Real = ArcTangentsOfInverses(listOf(18 to 26, -2 to 4801, 8 to 8749), hyperbolic = true)

        /** this * 2^[n], rounded to the nearest integer. */
        internal fun BigInteger.scaled(n: Int): BigInteger =
            if (n >= 0) shiftLeft(n) else shiftRight(-n - 1).add(BigInteger.ONE).shiftRight(1)

        /**
         * How many bits more than asked for a series is computed with: it has fewer than p + guard terms, each of which
         * is off by less than 4 in the last bit.
         */
        internal fun guard(p: Int) = 40 - Integer.numberOfLeadingZeros(maxOf(-p, 1))
    }
}

private class Whole(private val n: BigInteger) : Real() {
    override fun compute(p: Int) = n.scaled(-p)
}

private class Sum(private val a: Real, private val b: Real) : Real() {
    override fun compute(p: Int): BigInteger = a.approximate(p - 2).add(b.approximate(p - 2)).scaled(-2)
}

private class Negative(private val x: Real) : Real() {
    override fun compute(p: Int): BigInteger = x.approximate(p).negate()
}

private class Absolute(private val x: Real) : Real() {
    override fun compute(p: Int): BigInteger = x.approximate(p).abs()
}

private class Shifted(private val x: Real, private val n: Int) : Real() {
    override fun compute(p: Int): BigInteger = x.approximate(p - n)
}

private class Product(private val a: Real, private val b: Real) : Real() {
    override fun compute(p: Int): BigInteger {
        // Below this, both are too small for their product to count.
        val half = (p shr 1) - 1
        val first = a.magnitude(half)
        val x = if (first != null) a else b
        val y = if (first != null) b else a
        val size = first ?: b.magnitude(half) ?: return BigInteger.ZERO
        val yAt = p - size - 3
        val ny = y.approximate(yAt)
        if (ny.signum() == 0) return BigInteger.ZERO
        val xAt = p - (yAt + ny.bitLength()) - 3
        return x.approximate(xAt).multiply(ny).scaled(xAt + yAt - p)
    }
}

private class Inverse(private val x: Real) : Real() {
    override fun compute(p: Int): BigInteger {
        val size = x.magnitude()!!
        val at = minOf(p + 2 * size - 7, size - 3)
        val n = x.approximate(at)
        val shift = -at - p
        if (shift < 0) return BigInteger.ZERO
        val magnitude = BigInteger.ONE.shiftLeft(shift).add(n.abs().shiftRight(1)).divide(n.abs())
        return if (n.signum() < 0) magnitude.negate() else magnitude
    }
}

private class SquareRoot(private val x: Real) : Real() {
    override fun compute(p: Int): BigInteger {
        val n = x.approximate(2 * (p - 2))
        // -1 can still be a zero, or a number that is a little larger.
        if (n < BigInteger.ONE.negate()) throw ArithmeticException("sqrt(negative)")
        return if (n.signum() <= 0) BigInteger.ZERO else n.sqrt().scaled(-2)
    }
}

/** e^x for |x| < 1. */
private class Exponential(private val x: Real) : Real() {
    override fun compute(p: Int): BigInteger {
        if (p > 2) return BigInteger.ZERO
        val at = p - guard(p)
        val n = x.approximate(at)
        var term = BigInteger.ONE.shiftLeft(-at)
        var sum = term
        var k = 1L
        while (term.signum() != 0) {
            if (Thread.interrupted()) throw Aborted()
            term = term.multiply(n).scaled(at).divide(BigInteger.valueOf(k++))
            sum = sum.add(term)
        }
        return sum.scaled(at - p)
    }
}

/** The sine or cosine of x for |x| < 1. */
private class Wave(private val x: Real, private val cosine: Boolean) : Real() {
    override fun compute(p: Int): BigInteger {
        if (p > 1) return BigInteger.ZERO
        val at = p - guard(p)
        val n = x.approximate(at)
        val square = n.multiply(n).scaled(at).negate()
        var term = if (cosine) BigInteger.ONE.shiftLeft(-at) else n
        var sum = term
        var k = if (cosine) 1L else 2L
        while (term.signum() != 0) {
            if (Thread.interrupted()) throw Aborted()
            term = term.multiply(square).scaled(at).divide(BigInteger.valueOf(k * (k + 1)))
            sum = sum.add(term)
            k += 2
        }
        return sum.scaled(at - p)
    }
}

/** The arc tangent of x, or its hyperbolic one, for |x| < 1/2. */
private class ArcTangent(private val x: Real, private val hyperbolic: Boolean = false) : Real() {
    override fun compute(p: Int): BigInteger {
        if (p > 1) return BigInteger.ZERO
        val at = p - guard(p)
        val n = x.approximate(at)
        val square = n.multiply(n).scaled(at).let { if (hyperbolic) it else it.negate() }
        var power = n
        var sum = n
        var k = 3L
        while (power.signum() != 0) {
            if (Thread.interrupted()) throw Aborted()
            power = power.multiply(square).scaled(at)
            sum = sum.add(power.divide(BigInteger.valueOf(k)))
            k += 2
        }
        return sum.scaled(at - p)
    }
}

/** A sum of factor * arctan(1 / n), or of the hyperbolic ones, which is how pi and ln 2 are computed fast. */
private class ArcTangentsOfInverses(private val parts: List<Pair<Int, Int>>, private val hyperbolic: Boolean) : Real() {
    override fun compute(p: Int): BigInteger {
        if (p > 2) return BigInteger.ZERO
        // The factors make the errors of the terms larger, by less than 2^5 in all.
        val at = p - guard(p) - 5
        var sum = BigInteger.ZERO
        for ((factor, n) in parts) {
            val square = BigInteger.valueOf(n.toLong() * n).let { if (hyperbolic) it else it.negate() }
            var power = BigInteger.ONE.shiftLeft(-at).divide(BigInteger.valueOf(n.toLong()))
            var part = power
            var k = 3L
            while (power.signum() != 0) {
                if (Thread.interrupted()) throw Aborted()
                power = power.divide(square)
                part = part.add(power.divide(BigInteger.valueOf(k)))
                k += 2
            }
            sum = sum.add(part.multiply(BigInteger.valueOf(factor.toLong())))
        }
        return sum.scaled(at - p)
    }
}
