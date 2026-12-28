// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import local.calculator.core.Key.Kind
import local.calculator.exact.BoundedRational
import local.calculator.exact.UnifiedReal
import java.math.BigInteger

/** The formula is not complete, or makes no sense. */
class SyntaxException : Exception()

/** A whole number with so many digits that working it out would keep the phone busy, and could not be stopped. */
class TooLargeException : Exception()

/**
 * Works out a formula. The rules are those of Android's calculator (CalculatorExpr in LineageOS's ExactCalculator,
 * Apache-2.0): a missing operator multiplies, a missing parenthesis at the end is closed, the root binds more tightly
 * than anything else, −2² is −4, and 200 + 10% is 220.
 */
internal class Evaluation(private val formula: Formula, private val degrees: Boolean) {
    private val tokens = tokens(formula.trimmed())
    private var at = 0

    private sealed interface Token
    private class Value(val real: UnifiedReal) : Token
    private class Sign(val key: Key) : Token

    fun result(): UnifiedReal {
        if (tokens.isEmpty()) throw SyntaxException()
        val result = sum()
        if (at != tokens.size) throw SyntaxException()
        return result
    }

    /** Puts the digits together to numbers, and works out the earlier results. */
    private fun tokens(formula: Formula): List<Token> {
        val tokens = mutableListOf<Token>()
        val digits = StringBuilder()
        fun number() {
            if (digits.isEmpty()) return
            tokens += Value(number(digits.toString()))
            digits.clear()
        }
        for (item in formula.items) {
            if (item is Key && item.kind == Kind.Digit) {
                digits.append(item.code)
                continue
            }
            number()
            tokens += when (item) {
                is Key -> Sign(item)
                is Answer -> Value(Evaluation(item.formula, item.degrees).result())
            }
        }
        number()
        return tokens
    }

    private fun number(digits: String): UnifiedReal {
        val whole = digits.substringBefore('.')
        val fraction = digits.substringAfter('.', "")
        if (whole.length + fraction.length == 0 || '.' in fraction) throw SyntaxException()
        return UnifiedReal(BoundedRational(BigInteger(whole + fraction), BigInteger.TEN.pow(fraction.length)))
    }

    private fun sign(offset: Int = 0) = (tokens.getOrNull(at + offset) as? Sign)?.key

    private fun take(key: Key): Boolean = (sign() == key).also { if (it) at++ }

    private fun sum(): UnifiedReal {
        var value = product()
        while (sign() == Key.Add || sign() == Key.Subtract) {
            val minus = sign() == Key.Subtract
            at++
            if (isPercent()) {
                val part = (tokens[at] as Value).real.multiply(HUNDREDTH)
                at += 2
                value = value.multiply(if (minus) UnifiedReal.ONE.subtract(part) else UnifiedReal.ONE.add(part))
            } else {
                val next = product()
                value = if (minus) value.subtract(next) else value.add(next)
            }
        }
        return value
    }

    /** A plain number with a percent sign and nothing that binds it to what follows: 200 + 10% is meant to be 220. */
    private fun isPercent() = tokens.getOrNull(at) is Value && sign(1) == Key.Percent &&
        (at + 2 >= tokens.size || sign(2) == Key.Add || sign(2) == Key.Subtract || sign(2) == Key.Close)

    private fun product(): UnifiedReal {
        var value = signed()
        while (at < tokens.size) {
            value = when {
                take(Key.Multiply) -> value.multiply(signed())
                take(Key.Divide) -> value.divide(signed())
                startsFactor() -> value.multiply(signed())
                else -> break
            }
        }
        return value
    }

    private fun startsFactor(): Boolean = when (sign()?.kind) {
        null, Kind.Opening, Kind.Prefix, Kind.Constant -> true
        else -> false
    }

    private fun signed(): UnifiedReal = if (take(Key.Subtract)) power().negate() else power()

    private fun power(): UnifiedReal {
        val base = suffixed()
        if (!take(Key.Power)) return base
        val exponent = signed()
        val whole = base.bigIntegerValue()?.abs()?.takeIf { it.bitLength() > 1 }
        val times = exponent.bigIntegerValue()
        if (whole != null && times != null && times > (MOST_BITS / whole.bitLength()).toBigInteger()) throw TooLargeException()
        return base.pow(exponent)
    }

    private fun suffixed(): UnifiedReal {
        var value = single()
        while (true) value = when {
            take(Key.Factorial) -> {
                if (value.bigIntegerValue()?.let { it > MOST_FACTORIAL } == true) throw TooLargeException()
                value.fact()
            }
            take(Key.Square) -> {
                if (value.bigIntegerValue()?.let { it.bitLength() > MOST_BITS / 2 } == true) throw TooLargeException()
                value.multiply(value)
            }
            take(Key.Percent) -> value.multiply(HUNDREDTH)
            else -> return value
        }
    }

    private fun single(): UnifiedReal {
        val token = tokens.getOrNull(at) ?: throw SyntaxException()
        at++
        if (token is Value) return token.real
        return when ((token as Sign).key) {
            Key.Pi -> UnifiedReal.PI
            Key.E -> UnifiedReal.E
            Key.Root -> (if (take(Key.Subtract)) single().negate() else single()).sqrt()
            Key.Open -> argument()
            Key.Sin -> radians(argument()).sin()
            Key.Cos -> radians(argument()).cos()
            Key.Tan -> radians(argument()).let { it.sin().divide(it.cos()) }
            Key.ArcSin -> turned(argument().asin())
            Key.ArcCos -> turned(argument().acos())
            Key.ArcTan -> turned(argument().atan())
            Key.Ln -> argument().ln()
            Key.Log -> argument().ln().divide(UnifiedReal.TEN.ln())
            else -> throw SyntaxException()
        }
    }

    /** What is in the parentheses that were just opened. */
    private fun argument(): UnifiedReal {
        val value = sum()
        if (!take(Key.Close) && at != tokens.size) throw SyntaxException()
        return value
    }

    private fun radians(angle: UnifiedReal) = if (degrees) angle.multiply(UnifiedReal.RADIANS_PER_DEGREE) else angle
    private fun turned(radians: UnifiedReal) = if (degrees) radians.divide(UnifiedReal.RADIANS_PER_DEGREE) else radians

    private companion object {
        val HUNDREDTH: UnifiedReal = UnifiedReal(100).inverse()

        /** About 1.2 million digits. More than are ever shown, as such numbers may be divided by one another. */
        const val MOST_BITS = 4_000_000
        val MOST_FACTORIAL = 200_000.toBigInteger()
    }
}
