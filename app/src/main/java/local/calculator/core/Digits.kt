// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import local.calculator.core.Formula.Companion.ELLIPSIS
import local.calculator.exact.UnifiedReal
import java.math.BigInteger

/** The characters a number is written with where the user is. */
data class Notation(val point: Char = '.', val group: Char = ',') {
    /** [whole] with a separator every three digits, once there are more than three. */
    fun grouped(whole: String): String {
        val digits = whole.trimStart(MINUS)
        val result = StringBuilder(whole.substring(0, whole.length - digits.length))
        digits.forEachIndexed { i, digit ->
            if (i > 0 && (digits.length - i) % 3 == 0) result.append(group)
            result.append(digit)
        }
        return result.toString()
    }

    /** From the notation with a point and commas, in which an [Answer] keeps what it shows, to this one. */
    fun localized(text: String) = buildString {
        for (c in text) append(if (c == '.') point else if (c == ',') group else c)
    }

    companion object {
        const val MINUS = '−'

        /** What is kept: the same for every language. */
        val Plain = Notation()
    }
}

/**
 * The digits of a result, as many as are asked for. They are cut off and never rounded, so that a digit that is shown
 * stays when more of them follow, and "…" says that there are more.
 *
 * The functions here can take long for large numbers: they are not for the main thread, and end when it is interrupted.
 */
class Digits(private val real: UnifiedReal) {
    /** How many decimals the number has, or null when they do not end, or are not known to. */
    val decimals: Int? = real.digitsRequired().takeIf { it != Int.MAX_VALUE }

    private var known = ""
    private var knownDecimals = -1

    /** The number with [count] decimals, cut off, as "-12.345". */
    @Synchronized
    private fun cut(count: Int): String {
        val wanted = decimals?.let { minOf(count, it) } ?: count
        if (knownDecimals < wanted + if (decimals == null) SPARE else 0) {
            // More than is asked for: the last digit of an endless number may still change.
            knownDecimals = if (decimals == null) wanted + wanted / 4 + 2 * SPARE else wanted
            known = real.toStringTruncated(knownDecimals)
        }
        return known.substring(0, known.length - knownDecimals + wanted)
    }

    /** The digits before the point, "0" at least. */
    private val whole: String by lazy { cut(0).substringBefore('.').removePrefix("-") }

    /** How many zeros follow the point in a number below 1, or null when it is zero as far as can be told. */
    private val leadingZeros: Int? by lazy {
        val bits = real.leadingBinaryZeroes()
        val enough = when {
            decimals != null -> decimals
            bits < MOST_ZERO_BITS -> (bits * LOG_OF_2).toInt() + 5
            else -> SURE
        }
        // Most numbers show themselves much sooner.
        listOf(minOf(60, enough), enough).firstNotNullOfOrNull { count -> cut(count).substringAfter('.').indexOfFirst { it != '0' }.takeIf { it >= 0 } }
    }

    val isNegative: Boolean by lazy { (if (whole != "0") 0 else leadingZeros?.plus(1))?.let { cut(it).startsWith("-") } ?: false }

    /**
     * The number as a line of text. It is as long as the number, so a window onto it moves along: [Line.window].
     * In a line of [room] characters its start can be read, with a power of ten where the number is too large or too
     * small for that.
     */
    fun line(room: Int, notation: Notation): Line {
        val sign = if (isNegative) Notation.MINUS.toString() else ""
        val grouped = notation.grouped(whole)
        // A digit after the point should have its place too, or the mark that there are more.
        val fits = sign.length + grouped.length + (if (decimals == 0) 0 else 2) <= room
        if (whole != "0") {
            if (fits) return plain(sign + grouped, notation)
            if (decimals == 0 && sign.length + whole.length <= room) return plain(sign + whole, notation)
            val exponent = whole.length - 1
            // The zeros at the end of a large whole number say nothing.
            val length = if (decimals == 0) whole.trimEnd('0').length else decimals?.let { whole.length + it }
            return Line(sign + whole[0] + notation.point, 1, length?.let { maxOf(it - 1, 1) }, exponent) { from, to ->
                (if (to > whole.length) cut(to - whole.length).removePrefix("-").replace(".", "") else whole).padEnd(to, '0').substring(from, to)
            }
        }
        val zeros = leadingZeros
        if (zeros == null || zeros <= LEADING_ZEROS) return plain(sign + "0", notation)
        return Line(sign + digitsAfter(zeros, zeros + 1) + notation.point, zeros + 1, decimals?.let { maxOf(it - zeros - 1, 1) }, -zeros - 1) { from, to ->
            digitsAfter(from, to)
        }
    }

    private fun plain(start: String, notation: Notation) =
        if (decimals == 0) Line(start, 0, 0, null) { _, _ -> "" }
        else Line(start + notation.point, 0, decimals, null, ::digitsAfter)

    /** The decimals from [from] up to [to], counted from the point. */
    private fun digitsAfter(from: Int, to: Int) = cut(to).substringAfter('.').padEnd(to, '0').substring(from, to)

    /** The whole number without separators, or null when it does not end or is longer than [limit]. */
    fun exact(limit: Int, notation: Notation): String? {
        val count = decimals ?: return null
        if (whole.length + count > limit) return null
        return written(count, notation)
    }

    /** The number with [count] decimals, without separators. */
    fun written(count: Int, notation: Notation): String =
        cut(count).removeSuffix(".").replace('.', notation.point).replace("-", if (isNegative) "${Notation.MINUS}" else "")

    /** What goes to the clipboard: the whole number where it ends within reason, or else [count] decimals, or 20 digits. */
    fun copied(notation: Notation, count: Int = 0): String =
        exact(2000, notation) ?: written(maxOf(count, 20 + (if (whole == "0") leadingZeros ?: 0 else -whole.length), 0), notation)

    /** A few digits, for the place of this number in a formula and in the history. */
    fun short(): String = line(SHORT, Notation.Plain).window(0, SHORT).text

    /**
     * The number in a form without a decimal point: a fraction, or a multiple of π, e, a root or a logarithm. Null when
     * there is none, or it would say nothing new.
     */
    fun fraction(): Fraction? {
        if (!real.exactlyDisplayable() || decimals == 0) return null
        val form = FORM.matchEntire(real.toNiceString()) ?: return null
        val (minus, over, under, name) = form.destructured
        if (over.length + under.length > 400) return null
        val factor = if (over.isEmpty()) BigInteger.ONE else BigInteger(over)
        if (under.isEmpty() && name.isEmpty()) return null
        return Fraction(minus.isNotEmpty(), factor, if (under.isEmpty()) BigInteger.ONE else BigInteger(under), name)
    }

    private companion object {
        const val SPARE = 10

        /** After this many zeros a number is taken for zero, unless it is known how small it is. */
        const val SURE = 1000
        const val MOST_ZERO_BITS = 150_000
        const val LOG_OF_2 = 0.30103

        /** More zeros after the point than this are written as a power of ten. */
        const val LEADING_ZEROS = 6
        const val SHORT = 12

        /** What [UnifiedReal.toNiceString] gives: "-7/3", "2π", "(-1/2)√3", "ln(5)". */
        val FORM = Regex("\\(?(-?)(\\d*)(?:/(\\d+))?\\)?((?:π|e|√\\d+|ln\\(\\d+\\))?)")
    }
}

/** [over] · [name] / [under]; [name] is empty for a plain fraction. */
data class Fraction(val negative: Boolean, val over: BigInteger, val under: BigInteger, val name: String) {
    val text: String
        get() {
            val top = if (over == BigInteger.ONE && name.isNotEmpty()) name else over.toString() + name
            return (if (negative) "${Notation.MINUS}" else "") + top + if (under == BigInteger.ONE) "" else "/$under"
        }

    /** "2 1/3" for 7/3, or null when it is not larger than 1 or has a [name]. */
    val mixed: String?
        get() {
            if (name.isNotEmpty() || over < under) return null
            val (whole, rest) = over.divideAndRemainder(under)
            return "${if (negative) "${Notation.MINUS}" else ""}$whole $rest/$under"
        }
}

/**
 * A number written in one line: [start], then the digits from [first] on, which are [count] many or endless (null), and
 * a power of ten if [exponent] is one.
 */
class Line internal constructor(
    private val start: String, private val first: Int, private val count: Int?, val exponent: Int?, private val digits: (from: Int, to: Int) -> String,
) {
    private val power = exponent?.let { "E$it".replace('-', Notation.MINUS) }.orEmpty()

    /** What can be seen of the line: the digits after the point (or after the first one) up to [until]. */
    data class Window(val text: String, val from: Int, val until: Int, val canGoOn: Boolean, val isWhole: Boolean)

    /** The part of the line that starts at [from], which is 0 or larger, in [room] characters. */
    fun window(from: Int, room: Int): Window {
        val space = maxOf(room - power.length, 3)
        val length = count?.let { start.length + it } ?: Int.MAX_VALUE
        if (length <= space) return Window(start + digits(first, first + count!!) + power, 0, length, canGoOn = false, isWhole = true)
        val at = from.coerceIn(0, last(room))
        // The marks for what is left out take the place of a character each.
        val before = if (at > 0) 1 else 0
        val more = at + space < length
        val until = minOf(at + space, length) - if (more) 1 else 0
        val shown = part(at + before, until)
        return Window((if (before > 0) "$ELLIPSIS" else "") + shown + (if (more) "$ELLIPSIS" else "") + power, at, until, more, isWhole = false)
    }

    /** The last place to start a window from, where the end of the number is seen. */
    fun last(room: Int): Int = count?.let { maxOf(start.length + it - maxOf(room - power.length, 3), 0) } ?: MOST

    private fun part(from: Int, to: Int): String {
        val head = if (from < start.length) start.substring(from, minOf(to, start.length)) else ""
        if (to <= start.length) return head
        return head + digits(first + maxOf(from - start.length, 0), first + to - start.length)
    }

    /** How many digits after the point, or after the first one with an [exponent], a [Window.until] stands for. */
    fun decimalsUntil(until: Int) = maxOf(until - start.length, 0)

    companion object {
        /** As far as anyone will look into an endless number. */
        const val MOST = 100_000
    }
}
