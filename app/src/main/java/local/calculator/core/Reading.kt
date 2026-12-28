// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

/** Reads formulas that were written elsewhere: pasted, typed into Escale's search, or sent by a keyboard. */
object Reading {
    /** What one symbol or word stands for, longest first. */
    private val words: List<Pair<String, List<Key>>> = buildMap<String, List<Key>> {
        for (key in Key.entries) if (key.kind != Key.Kind.Digit) put(key.code, listOf(key))
        fun all(key: Key, vararg texts: String) = texts.forEach { put(it, listOf(key)) }
        all(Key.Multiply, "×", "·", "⋅", "∙", "x", "✕")
        all(Key.Divide, "÷", "∕", "⁄", ":")
        all(Key.Subtract, "−", "–", "‐", "‑")
        all(Key.Power, "**")
        all(Key.Pi, "pi", "𝜋")
        all(Key.Root, "sqrt", "√")
        all(Key.Open, "[")
        all(Key.Close, "]")
        for ((name, inverse) in listOf(Key.Sin to Key.ArcSin, Key.Cos to Key.ArcCos, Key.Tan to Key.ArcTan)) {
            val short = name.code.dropLast(1)
            all(inverse, "arc$short(", "$short⁻¹(", "$short^-1(")
        }
        all(Key.Sin, "sen(")
        all(Key.Tan, "tg(")
        all(Key.Log, "log10(", "lg(")
        put("exp(", listOf(Key.E, Key.Power, Key.Open))
        put("³", listOf(Key.Power, Key.D3))
    }.toList().sortedByDescending { it.first.length }

    /**
     * The formula in [text], or null when there is something in it that the calculator does not know. Commas and points
     * are told apart by where they stand, and by [notation] where that says nothing: "1.234" is a large number where a
     * point groups the digits. Without a [notation] a single one is always taken for the decimal point.
     */
    fun formula(text: String, notation: Notation? = null): Formula? {
        val source = text.trim().removeSuffix("=").removePrefix("=").lowercase().filterNot { it.isWhitespace() || it in IGNORED }
        // Not a product: Escale's search answers these itself
        if (HEXADECIMAL.matchesAt(source, 0)) return null
        val items = mutableListOf<Item>()
        var at = 0
        while (at < source.length) {
            val number = NUMBER.matchAt(source, at)
            if (number != null) {
                val read = number(number, notation) ?: return null
                // A number with a power of ten is a product, so it is kept together where something else is around it.
                val alone = number.value.length == source.length
                if (Key.Power in read && !alone) items.addAll(listOf(Key.Open) + read + Key.Close) else items.addAll(read)
                at = number.range.last + 1
                continue
            }
            val (word, keys) = words.firstOrNull { source.startsWith(it.first, at) } ?: return null
            items.addAll(keys)
            at += word.length
        }
        return Formula(items).takeIf { !it.isEmpty }
    }

    private fun number(match: MatchResult, notation: Notation?): List<Key>? {
        val digits = match.groupValues[1]
        val exponent = match.groupValues[2]
        val marks = digits.filter { !it.isDigit() }
        val point = when {
            marks.isEmpty() -> null
            // The last of two kinds is the decimal point: 1,234.5 and 1.234,5.
            marks.toSet().size > 1 -> marks.last()
            marks.length > 1 -> null
            notation != null && marks[0] == notation.group && GROUPED.matches(digits) -> null
            else -> marks[0]
        }
        if (point != null && digits.count { it == point } > 1) return null
        val whole = if (point == null) digits else digits.substringBefore(point)
        if (whole.any { !it.isDigit() } && !GROUPED.matches(whole)) return null
        val keys = whole.filter { it.isDigit() }.map(::digit).toMutableList()
        if (point != null) {
            keys += Key.Point
            keys += digits.substringAfter(point).map(::digit)
        }
        if (exponent.isNotEmpty()) {
            keys += listOf(Key.Multiply, Key.D1, Key.D0, Key.Power)
            for (c in exponent.removePrefix("+")) keys += if (c.isDigit()) digit(c) else Key.Subtract
        }
        return keys
    }

    private fun digit(c: Char) = Key.digit(c.digitToInt())

    /** The key for something typed on a keyboard, or null. */
    fun key(c: Char): Key? = when {
        c in '0'..'9' -> digit(c)
        c == '.' || c == ',' -> Key.Point
        c == 'p' || c == 'P' -> Key.Pi
        else -> words.firstOrNull { it.first == c.lowercase() }?.second?.singleOrNull()
    }

    /** Digits with marks between them, and a power of ten: "1.5e-3", but not the e of "2e" or "2e^2". */
    private val NUMBER = Regex("([.,]?[0-9]+(?:[.,][0-9]+)*[.,]?)(?:e([+\\-−]?[0-9]+))?")
    private val GROUPED = Regex("[0-9]{1,3}(?:([.,])[0-9]{3})(?:\\1[0-9]{3})*")
    private val HEXADECIMAL = Regex("0x[0-9a-f]")
    private const val IGNORED = "'\u00A0\u202F\u2009\u200E\u200F_"
}
