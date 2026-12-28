// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.calculator.core.Key
import local.calculator.core.Notation
import local.calculator.core.Writing
import local.escale.theme.EscaleTheme

/** The space between two keys. */
val KeyGap = 6.dp

/** What a key is for, which its colour shows. */
enum class Tone { Digit, Operator, Function, Clear, Equals, On }

@Composable
private fun colorOf(tone: Tone): Color = with(MaterialTheme.colorScheme) {
    when (tone) {
        Tone.Digit -> surfaceBright
        Tone.Operator -> secondaryContainer
        Tone.Function -> surfaceContainerHighest
        Tone.Clear -> tertiaryContainer
        Tone.Equals, Tone.On -> primary
    }
}

/**
 * One key. Its corners are Escale's `large` ones and tighten while it is pressed; [spoken] is what it is called when it
 * is read aloud.
 */
@Composable
fun RowScope.KeyButton(
    label: String, spoken: String, tone: Tone, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, width: Float = 1f, isOn: Boolean? = null,
    longLabel: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val view = LocalView.current
    val vibrates = LocalCalculator.current.vibrates
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val base = EscaleTheme.corner ?: 12.dp
    val corner by animateDpAsState(if (pressed) base * 2 / 3 else base * 4 / 3, MaterialTheme.motionScheme.fastSpatialSpec<Dp>(), label = "corner")
    val color = colorOf(tone)
    fun press(action: () -> Unit) {
        if (vibrates) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        action()
    }
    Box(
        // The spring of the corner may go a little below nothing.
        modifier.weight(width).fillMaxHeight().clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(color)
            .combinedClickable(touches, ripple(), onLongClick = onLongClick?.let { { press(it) } }, hapticFeedbackEnabled = false) { press(onClick) }
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                if (isOn != null) selected = isOn
                onClick { onClick(); true }
                if (onLongClick != null) onLongClick(longLabel) { onLongClick(); true }
            },
        Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.contentColorFor(color)) {
            if (icon != null) Sym(icon) else {
                val large = tone != Tone.Function && tone != Tone.On
                BasicText(
                    label, Modifier.padding(horizontal = 4.dp, vertical = 2.dp), MaterialTheme.typography.headlineMedium.copy(LocalContentColor.current, lineHeight = TextUnit.Unspecified), maxLines = 1, softWrap = false,
                    autoSize = TextAutoSize.StepBased(10.sp, if (large) 28.sp else 20.sp, 1.sp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.KeyFor(key: Key, tone: Tone) {
    val calculator = LocalCalculator.current
    val notation = currentNotation()
    val label = Writing.symbol(key, notation).removeSuffix(if (key == Key.Open) "" else "(").let { if (key == Key.Square) "x²" else it }
    KeyButton(label, nameOf(key)?.let { stringResource(it) } ?: label, tone) { calculator.press(key) }
}

/** Rows of keys, all of the same height. */
@Composable
private fun Keys(modifier: Modifier, vararg rows: @Composable RowScope.() -> Unit) = Column(modifier, Arrangement.spacedBy(KeyGap)) {
    for (row in rows) Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(KeyGap)) { row() }
}

/** The digits and the four operations. */
@Composable
fun NumberKeys(modifier: Modifier) {
    val calculator = LocalCalculator.current
    @Composable
    fun RowScope.digits(vararg digits: Int) = digits.forEach { KeyFor(Key.digit(it), Tone.Digit) }
    Keys(
        modifier,
        {
            KeyButton(stringResource(R.string.clear), stringResource(R.string.key_clear), Tone.Clear) { calculator.clear() }
            KeyButton("( )", stringResource(R.string.key_parentheses), Tone.Operator) { calculator.parenthesis() }
            KeyFor(Key.Percent, Tone.Operator)
            KeyFor(Key.Divide, Tone.Operator)
        },
        { digits(7, 8, 9); KeyFor(Key.Multiply, Tone.Operator) },
        { digits(4, 5, 6); KeyFor(Key.Subtract, Tone.Operator) },
        { digits(1, 2, 3); KeyFor(Key.Add, Tone.Operator) },
        {
            digits(0)
            KeyFor(Key.Point, Tone.Digit)
            KeyButton(
                "", stringResource(R.string.key_erase), Tone.Digit, icon = R.drawable.sym_backspace, longLabel = stringResource(R.string.key_clear), onLongClick = calculator::clear,
            ) { calculator.erase() }
            KeyButton("=", stringResource(R.string.key_equals), Tone.Equals) { calculator.finish() }
        },
    )
}

@Composable
private fun RowScope.Trigonometry() {
    val inverse = LocalCalculator.current.inverse
    KeyFor(if (inverse) Key.ArcSin else Key.Sin, Tone.Function)
    KeyFor(if (inverse) Key.ArcCos else Key.Cos, Tone.Function)
    KeyFor(if (inverse) Key.ArcTan else Key.Tan, Tone.Function)
}

@Composable
private fun RowScope.Logarithms() {
    val calculator = LocalCalculator.current
    if (calculator.inverse) {
        KeyButton("eˣ", stringResource(R.string.key_exp), Tone.Function) { calculator.press(Key.E, Key.Power) }
        KeyButton("10ˣ", stringResource(R.string.key_ten), Tone.Function) { calculator.press(Key.D1, Key.D0, Key.Power) }
    } else {
        KeyFor(Key.Ln, Tone.Function)
        KeyFor(Key.Log, Tone.Function)
    }
}

@Composable
private fun RowScope.InverseKey() {
    val calculator = LocalCalculator.current
    KeyButton(stringResource(R.string.inverse), stringResource(R.string.key_inverse), if (calculator.inverse) Tone.On else Tone.Function, isOn = calculator.inverse) {
        calculator.inverse = !calculator.inverse
    }
}

/** Degrees or radians: the one in use is marked. */
@Composable
private fun RowScope.AngleKeys() {
    val calculator = LocalCalculator.current
    for (degrees in listOf(true, false)) KeyButton(
        stringResource(if (degrees) R.string.degrees else R.string.radians), stringResource(if (degrees) R.string.degrees_spoken else R.string.radians_spoken),
        if (calculator.degrees == degrees) Tone.On else Tone.Function, isOn = calculator.degrees == degrees,
    ) { calculator.changeAngles(degrees) }
}

/** The functions above the digits: one row, and two more when [open]. */
@Composable
fun FunctionKeys(open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier) {
    val first: @Composable RowScope.() -> Unit = {
        KeyFor(Key.Root, Tone.Function)
        KeyFor(Key.Pi, Tone.Function)
        KeyFor(Key.Power, Tone.Function)
        KeyFor(Key.Factorial, Tone.Function)
        KeyButton("", stringResource(if (open) R.string.key_fewer else R.string.key_more), Tone.Function, icon = if (open) R.drawable.sym_expand_more else R.drawable.sym_expand_less) { onOpen(!open) }
    }
    if (!open) Keys(modifier, first)
    else Keys(modifier, first, { Trigonometry(); KeyFor(Key.Square, Tone.Function); InverseKey() }, { Logarithms(); KeyFor(Key.E, Tone.Function); AngleKeys() })
}

/** All functions, beside the digits on a wide screen. */
@Composable
fun WideFunctionKeys(modifier: Modifier) {
    val calculator = LocalCalculator.current
    val result = calculator.outcome is local.calculator.core.Outcome.Result
    Keys(
        modifier,
        { InverseKey(); AngleKeys(); KeyFor(Key.Square, Tone.Function) },
        { Trigonometry(); KeyFor(Key.Pi, Tone.Function) },
        { Logarithms(); KeyFor(Key.E, Tone.Function); KeyFor(Key.Power, Tone.Function) },
        { KeyFor(Key.Root, Tone.Function); KeyFor(Key.Factorial, Tone.Function); KeyFor(Key.Open, Tone.Function); KeyFor(Key.Close, Tone.Function) },
        {
            KeyButton("MS", stringResource(R.string.key_memory_store), Tone.Function) { if (result) calculator.keepInMemory() }
            KeyButton("MR", stringResource(R.string.key_memory_recall), Tone.Function) { calculator.recallMemory() }
            KeyButton("M+", stringResource(R.string.key_memory_add), Tone.Function) { calculator.addToMemory() }
            KeyButton("M${Notation.MINUS}", stringResource(R.string.key_memory_subtract), Tone.Function) { calculator.addToMemory(subtract = true) }
        },
    )
}
