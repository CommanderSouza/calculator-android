// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import local.calculator.core.Answer
import local.calculator.core.Formula
import local.calculator.core.Key
import local.calculator.core.Notation
import local.calculator.core.Outcome
import java.text.DecimalFormatSymbols
import java.util.Locale

/** How numbers are written in [locale]. */
fun notation(locale: Locale): Notation {
    val symbols = DecimalFormatSymbols.getInstance(locale)
    // The separators of some languages are marks that mean something else here, or both the same.
    val point = if (symbols.decimalSeparator == ',') ',' else '.'
    val group = symbols.groupingSeparator.takeIf { it != point && (it.isWhitespace() || it in ".,'’") } ?: ' '
    return Notation(point, group)
}

@Composable
fun currentNotation(): Notation {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { notation(locale) }
}

/** What [key] is called when it is read aloud, or null for a digit. */
@StringRes
fun nameOf(key: Key): Int? = when (key) {
    Key.Point -> R.string.key_point
    Key.Add -> R.string.key_add
    Key.Subtract -> R.string.key_subtract
    Key.Multiply -> R.string.key_multiply
    Key.Divide -> R.string.key_divide
    Key.Power -> R.string.key_power
    Key.Open -> R.string.key_open
    Key.Close -> R.string.key_close
    Key.Percent -> R.string.key_percent
    Key.Factorial -> R.string.key_factorial
    Key.Square -> R.string.key_square
    Key.Root -> R.string.key_root
    Key.Pi -> R.string.key_pi
    Key.E -> R.string.key_e
    Key.Sin -> R.string.key_sin
    Key.Cos -> R.string.key_cos
    Key.Tan -> R.string.key_tan
    Key.ArcSin -> R.string.key_asin
    Key.ArcCos -> R.string.key_acos
    Key.ArcTan -> R.string.key_atan
    Key.Ln -> R.string.key_ln
    Key.Log -> R.string.key_log
    else -> null
}

/** [formula] in words, for those who listen: numbers whole, and signs by their names. */
fun spoken(formula: Formula, notation: Notation, resources: Resources): String {
    val words = StringBuilder()
    var digits = false
    for (item in formula.items) {
        val digit = item is Key && item.kind == Key.Kind.Digit
        if (!digit || !digits) words.append(' ')
        digits = digit
        when (item) {
            is Answer -> words.append(notation.localized(item.shown))
            Key.Point -> words.append(notation.point)
            is Key -> {
                words.append(nameOf(item)?.let(resources::getString) ?: item.code)
                // The functions bring their parenthesis along.
                if (item.kind == Key.Kind.Opening && item != Key.Open) words.append(' ').append(resources.getString(R.string.key_open))
            }
        }
    }
    return words.trim().toString()
}

@StringRes
fun textOf(failure: Outcome.Failure): Int = when (failure) {
    Outcome.Failure.Syntax -> R.string.failure_syntax
    Outcome.Failure.DivisionByZero -> R.string.failure_zero
    Outcome.Failure.Undefined -> R.string.failure_undefined
    Outcome.Failure.TooLong -> R.string.failure_long
    Outcome.Failure.TooLarge -> R.string.failure_large
    Outcome.Failure.OutOfRange -> R.string.failure_range
}

/** Android itself shows what was copied. */
fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

fun copied(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
