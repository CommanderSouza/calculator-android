// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import local.calculator.core.Key.Kind

/** A formula as text, and where each of its items stands in it. */
class Written(val text: String, private val starts: IntArray, val answers: List<IntRange>) {
    /** The place in the text where the cursor before item [index] is drawn. */
    fun offsetOf(index: Int) = starts[index]

    /** The place between two items that is nearest to [offset] in the text. */
    fun indexAt(offset: Int): Int {
        val next = starts.indexOfFirst { it >= offset }
        if (next <= 0) return maxOf(next, 0)
        return if (offset - starts[next - 1] < starts[next] - offset) next - 1 else next
    }
}

object Writing {
    /** Lines may be broken here. It takes no room. */
    private const val BREAK = '\u200B'

    fun symbol(key: Key, notation: Notation): String = when (key) {
        Key.Point -> notation.point.toString()
        Key.Multiply -> "×"
        Key.Divide -> "÷"
        Key.Subtract -> Notation.MINUS.toString()
        Key.ArcSin -> "sin⁻¹("
        Key.ArcCos -> "cos⁻¹("
        Key.ArcTan -> "tan⁻¹("
        else -> key.code
    }

    /** [formula] the way it is read, with [breaks] after its operators where it may go on in the next line. */
    fun write(formula: Formula, notation: Notation, breaks: Boolean = false): Written {
        val text = StringBuilder()
        val items = formula.items
        val starts = IntArray(items.size + 1)
        val answers = mutableListOf<IntRange>()
        // How many digits are still to come before the point, or -1 after it.
        var whole = 0
        items.forEachIndexed { i, item ->
            starts[i] = text.length
            if (item is Answer) {
                val shown = notation.localized(item.shown)
                // -5² is -25, and the square of the result -5 is not.
                val apart = item.shown.startsWith(Notation.MINUS) && (i > 0 || (items.getOrNull(1) as? Key)?.let { it.kind != Kind.Binary || it == Key.Power } == true)
                text.append(if (apart) "($shown)" else shown)
                answers += starts[i] until text.length
                return@forEachIndexed
            }
            val key = item as Key
            if (key.kind == Kind.Digit && key != Key.Point) {
                if ((items.getOrNull(i - 1) as? Key)?.kind != Kind.Digit) {
                    whole = items.subList(i, items.size).takeWhile { it is Key && it.kind == Kind.Digit && it != Key.Point }.size
                }
                text.append(key.code)
                whole--
                if (whole > 0 && whole % 3 == 0) text.append(notation.group)
            } else {
                text.append(symbol(key, notation))
                whole = 0
                if (breaks && key.kind == Kind.Binary && i < items.lastIndex) text.append(BREAK)
            }
        }
        starts[items.size] = text.length
        return Written(text.toString(), starts, answers)
    }
}
