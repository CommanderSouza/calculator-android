// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.core

import local.calculator.core.Key.Kind

/** A formula with the place in it where the next key goes: before item [cursor]. */
data class Typing(val formula: Formula = Formula.Empty, val cursor: Int = formula.items.size) {
    private val items get() = formula.items
    private val before get() = items.getOrNull(cursor - 1)
    private val after get() = items.getOrNull(cursor)

    /** Whether what is before the cursor is a complete value, so that an operator can follow. */
    private val valueBefore: Boolean
        get() = when (val item = before) {
            null -> false
            is Answer -> true
            is Key -> item.kind == Kind.Digit || item.kind == Kind.Closing || item.kind == Kind.Suffix || item.kind == Kind.Constant
        }

    private fun insert(vararg new: Item) = Typing(Formula(items.subList(0, cursor) + new + items.subList(cursor, items.size)), cursor + new.size)

    /** Inserts [key]. One that makes no sense here is ignored, and an operator replaces the one before it. */
    fun type(key: Key): Typing = when (key.kind) {
        Kind.Digit -> number(key)
        Kind.Binary -> operator(key)
        Kind.Suffix -> if (valueBefore) insert(key) else this
        Kind.Closing -> if (valueBefore && formula.openBefore(cursor) > 0) insert(key) else this
        Kind.Opening, Kind.Prefix, Kind.Constant -> insert(key)
    }

    /** One key for both parentheses: it closes where something is open and complete, else it opens. */
    fun parenthesis(): Typing = if (valueBefore && formula.openBefore(cursor) > 0) insert(Key.Close) else insert(Key.Open)

    private fun number(key: Key): Typing {
        if (key == Key.Point && Key.Point in numberAtCursor()) return this
        // Digits beside an earlier result would look like a part of it.
        return when {
            before is Answer -> insert(Key.Multiply, key)
            after is Answer -> insert(key, Key.Multiply).back()
            else -> insert(key)
        }
    }

    private fun numberAtCursor(): List<Item> {
        fun digit(item: Item) = item is Key && item.kind == Kind.Digit
        return items.subList(0, cursor).takeLastWhile(::digit) + items.subList(cursor, items.size).takeWhile(::digit)
    }

    private fun operator(key: Key): Typing {
        fun binary(item: Item?) = item is Key && item.kind == Kind.Binary
        // An operator after the cursor is replaced too, except for a minus, which can be the sign of what follows.
        val rest = items.subList(cursor, items.size).let { if (binary(it.firstOrNull()) && (it.first() != Key.Subtract || key == Key.Subtract)) it.drop(1) else it }
        val typed = items.subList(0, cursor)
        // All the operators just before the cursor, such as the two of "2 × −".
        val value = Typing(Formula(typed.dropLastWhile(::binary) + rest), typed.dropLastWhile(::binary).size)
        val last = typed.lastOrNull()
        return when {
            key == Key.Subtract -> typed.dropLast(if (last == Key.Add || last == Key.Subtract) 1 else 0).let { Typing(Formula(it + rest), it.size).insert(key) }
            value.valueBefore -> value.insert(key)
            else -> this
        }
    }

    private fun back() = copy(cursor = cursor - 1)

    /** Removes what is before the cursor. */
    fun erase(): Typing = if (cursor == 0) this else Typing(Formula(items.subList(0, cursor - 1) + items.subList(cursor, items.size)), cursor - 1)

    /** Inserts an earlier result or a pasted formula, apart from the numbers beside it. */
    fun insert(other: Formula): Typing {
        if (other.isEmpty) return this
        fun number(item: Item?) = item is Answer || item is Key && item.kind == Kind.Digit
        val new = buildList {
            if (number(before) && number(other.items.first())) add(Key.Multiply)
            addAll(other.items)
            if (number(after) && number(other.items.last())) add(Key.Multiply)
        }
        return insert(*new.toTypedArray())
    }

    fun moveTo(at: Int) = copy(cursor = at.coerceIn(0, items.size))
}
