// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

/** One thing in a formula that is typed, shown and deleted as a whole. */
sealed interface Item {
    /** How it is kept: [Formula.parse] reads it back. */
    val code: String
}

enum class Key(override val code: String, val kind: Kind) : Item {
    D0("0", Kind.Digit), D1("1", Kind.Digit), D2("2", Kind.Digit), D3("3", Kind.Digit), D4("4", Kind.Digit),
    D5("5", Kind.Digit), D6("6", Kind.Digit), D7("7", Kind.Digit), D8("8", Kind.Digit), D9("9", Kind.Digit),
    Point(".", Kind.Digit),
    Add("+", Kind.Binary), Subtract("-", Kind.Binary), Multiply("*", Kind.Binary), Divide("/", Kind.Binary), Power("^", Kind.Binary),
    Open("(", Kind.Opening), Close(")", Kind.Closing),
    Percent("%", Kind.Suffix), Factorial("!", Kind.Suffix), Square("²", Kind.Suffix),
    Root("√", Kind.Prefix),
    Pi("π", Kind.Constant), E("e", Kind.Constant),

    // The functions bring their parenthesis along.
    Sin("sin(", Kind.Opening), Cos("cos(", Kind.Opening), Tan("tan(", Kind.Opening),
    ArcSin("asin(", Kind.Opening), ArcCos("acos(", Kind.Opening), ArcTan("atan(", Kind.Opening),
    Ln("ln(", Kind.Opening), Log("log(", Kind.Opening);

    enum class Kind { Digit, Binary, Opening, Closing, Suffix, Prefix, Constant }

    /** Whether degrees or radians matter to it. */
    val turns: Boolean get() = this in Sin..ArcTan

    companion object {
        fun digit(n: Int) = entries[n]
    }
}

/**
 * An earlier result in a formula: the [formula] that gives it, so that nothing is lost to rounding, and the few digits
 * that are shown for it, in the notation of [Digits] with a point.
 */
data class Answer(val formula: Formula, val degrees: Boolean, val shown: String) : Item {
    // Put together once, so that a long chain of answers is not gone through again and again.
    override val code: String = "{${if (degrees) 'd' else 'r'}$shown|${formula.code}}"

    companion object {
        /** Longer than this, a formula in a formula in a formula gives way to its value with a thousand digits. */
        private const val MOST_CODE = 4_000

        /** The result of [formula]: just its value where that can be written exactly, so that long chains stay short. */
        fun of(formula: Formula, degrees: Boolean, digits: Digits): Answer {
            val fraction = digits.fraction()
            val value = digits.exact(60, Notation.Plain)
                ?: fraction?.takeIf { it.name.isEmpty() && it.text.length <= 60 }?.text
                ?: if (formula.code.length > MOST_CODE) digits.written(1000, Notation.Plain) else null
            return Answer(value?.let { Reading.formula(it) } ?: formula.trimmed(), degrees, digits.short())
        }
    }
}

/** A formula as it is typed, an immutable list of [items]. */
@JvmInline
value class Formula(val items: List<Item>) {
    val isEmpty: Boolean get() = items.isEmpty()

    val code: String get() = items.joinToString("") { it.code }

    /** Without the operators at its end, which have nothing to work on yet. */
    fun trimmed() = Formula(items.dropLastWhile { it is Key && it.kind == Key.Kind.Binary })

    /** Whether there is something to work out, and not only a number. */
    val isInteresting: Boolean
        get() {
            val all = trimmed().items
            val from = if (all.firstOrNull() == Key.Subtract) 1 else 0
            return all.drop(from).any { it is Key && it.kind != Key.Kind.Digit || it is Answer && ELLIPSIS in it.shown }
        }

    /** Whether the answer depends on degrees or radians. An [Answer] brings its own. */
    val turns: Boolean get() = items.any { it is Key && it.turns }

    /** How many parentheses are open before [at]. */
    fun openBefore(at: Int): Int {
        var open = 0
        for (item in items.subList(0, at)) if (item is Key) when (item.kind) {
            Key.Kind.Opening -> open++
            Key.Kind.Closing -> if (open > 0) open--
            else -> {}
        }
        return open
    }

    companion object {
        const val ELLIPSIS = '…'
        val Empty = Formula(emptyList())

        fun of(vararg items: Item) = Formula(items.toList())

        private val byLength = Key.entries.sortedByDescending { it.code.length }

        /** Reads [Formula.code]; null when that is not what [code] is. */
        fun parse(code: String): Formula? {
            val reader = Reader(code)
            return reader.formula().takeIf { reader.at == code.length }
        }

        private class Reader(val code: String) {
            var at = 0

            fun formula(): Formula {
                val items = mutableListOf<Item>()
                while (at < code.length) items += answer() ?: key() ?: break
                return Formula(items)
            }

            private fun key(): Key? = byLength.firstOrNull { code.startsWith(it.code, at) }?.also { at += it.code.length }

            private fun answer(): Answer? {
                if (code[at] != '{' || at + 1 >= code.length) return null
                val start = at
                val degrees = code[at + 1] == 'd'
                val bar = code.indexOf('|', at)
                if (bar >= 0) {
                    val shown = code.substring(at + 2, bar)
                    at = bar + 1
                    val formula = formula()
                    if (at < code.length && code[at] == '}') {
                        at++
                        return Answer(formula, degrees, shown)
                    }
                }
                at = start
                return null
            }
        }
    }
}
