// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import local.calculator.core.Calculation
import local.calculator.core.Digits
import local.calculator.core.Line
import local.calculator.core.Outcome
import local.calculator.core.Writing

/** What is typed and what comes of it, at the bottom of the room there is. In a [low] display both are small. */
@Composable
fun Display(modifier: Modifier, low: Boolean, onDigits: (Digits, Int) -> Unit, onFraction: (Digits) -> Unit, onPaste: () -> Unit) {
    val calculator = LocalCalculator.current
    Column(modifier.padding(start = 16.dp, end = 13.dp).padding(vertical = if (low) 4.dp else 16.dp), Arrangement.Bottom) {
        val sizes = when {
            calculator.done -> listOf(if (low) 18.sp else 22.sp)
            low -> listOf(30.sp, 24.sp, 18.sp)
            else -> listOf(52.sp, 44.sp, 36.sp, 30.sp)
        }
        FormulaText(sizes, Modifier.weight(1f, fill = false), onPaste)
        val outcome = calculator.outcome
        when {
            calculator.busy -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.calculating), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            outcome is Outcome.Result -> {
                val result = when {
                    low -> listOf(if (calculator.done) 32.sp else 22.sp)
                    calculator.done -> listOf(57.sp, 48.sp, 40.sp, 34.sp)
                    else -> listOf(30.sp)
                }
                ResultText(outcome.digits, result, onDigits, onFraction)
            }
            outcome is Outcome.Failure -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(textOf(outcome)), Modifier.padding(vertical = 8.dp).clearAndSetSemanticsLive(stringResource(textOf(outcome))),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.End,
                )
                if (outcome == Outcome.Failure.TooLong) TextButton({ calculator.finish(patient = true) }) { Text(stringResource(R.string.take_longer)) }
            }
            // Keeps the formula where it is once the first result comes.
            !low -> Text("", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 30.sp, lineHeight = 40.sp))
        }
    }
}

private fun Modifier.clearAndSetSemanticsLive(text: String) = clearAndSetSemantics {
    contentDescription = text
    liveRegion = LiveRegionMode.Polite
}

/** At the end of the lines, so that the cursor does not touch the last digit. */
private val CursorRoom = 3.dp

private fun sized(style: TextStyle, size: TextUnit) = style.copy(fontSize = size, lineHeight = size * 1.25f, textAlign = TextAlign.End, fontFeatureSettings = "tnum")

/** The formula in the largest of [sizes] that fits in a line, or in several lines of the smallest, with its cursor. */
@Composable
private fun FormulaText(sizes: List<TextUnit>, modifier: Modifier, onPaste: () -> Unit) {
    val calculator = LocalCalculator.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val notation = currentNotation()
    val typing by rememberUpdatedState(calculator.typing)
    val written = remember(typing.formula, notation) { Writing.write(typing.formula, notation, breaks = true) }
    val answers = SpanStyle(color = MaterialTheme.colorScheme.primary)
    val text = remember(written, answers) {
        buildAnnotatedString {
            var at = 0
            for (range in written.answers) {
                append(written.text.substring(at, range.first))
                withStyle(answers) { append(written.text.substring(range)) }
                at = range.last + 1
            }
            append(written.text.substring(at))
        }
    }
    var menu by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val base = MaterialTheme.typography.displayMedium.copy(color = if (calculator.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        val density = LocalDensity.current
        val width = constraints.maxWidth - with(density) { CursorRoom.roundToPx() }
        val style = remember(text.text, sizes, width, base, density) {
            sizes.map { sized(base, it) }.firstOrNull { measurer.measure(text, it, softWrap = false, maxLines = 1).size.width <= width } ?: sized(base, sizes.last())
        }
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val scroll = rememberScrollState()
        val cursorColor = MaterialTheme.colorScheme.primary
        val blink by rememberInfiniteTransition(label = "cursor").animateFloat(
            1f, 0f, infiniteRepeatable(keyframes { durationMillis = 1000; 1f at 0; 1f at 499; 0f at 500; 0f at 999 }, RepeatMode.Restart), label = "cursor",
        )
        val offset = written.offsetOf(typing.cursor)
        // Keeps the cursor in view in a formula of many lines.
        LaunchedEffect(offset, layout, scroll.maxValue) {
            val shown = layout ?: return@LaunchedEffect
            if (scroll.maxValue == 0 || offset > shown.layoutInput.text.length) return@LaunchedEffect
            val cursor = shown.getCursorRect(offset)
            if (cursor.top < scroll.value) scroll.animateScrollTo(cursor.top.toInt())
            else if (cursor.bottom > scroll.value + scroll.viewportSize) scroll.animateScrollTo((cursor.bottom - scroll.viewportSize).toInt() + 1)
        }
        val description = if (typing.formula.isEmpty) stringResource(R.string.empty_formula) else remember(typing.formula, notation) { spoken(typing.formula, notation, resources) }
        val toStart = stringResource(R.string.cursor_start)
        val toEnd = stringResource(R.string.cursor_end)
        Text(
            text, Modifier.fillMaxWidth().padding(end = CursorRoom).verticalScroll(scroll)
                .pointerInput(written) {
                    detectTapGestures(onLongPress = { menu = true }) { place -> layout?.let { calculator.moveTo(written.indexAt(it.getOffsetForPosition(place))) } }
                }
                .drawWithContent {
                    drawContent()
                    val shown = layout
                    if (shown == null || calculator.done || shown.layoutInput.text.text != written.text) return@drawWithContent
                    val cursor = shown.getCursorRect(offset)
                    val thick = 2.dp.toPx()
                    val x = maxOf(cursor.left, thick / 2) + thick / 2
                    drawLine(cursorColor.copy(alpha = blink), Offset(x, cursor.top + cursor.height * .1f), Offset(x, cursor.bottom - cursor.height * .1f), thick)
                }
                .clearAndSetSemantics {
                    contentDescription = description
                    onLongClick { menu = true; true }
                    customActions = listOf(
                        CustomAccessibilityAction(toStart) { calculator.moveTo(0); true },
                        CustomAccessibilityAction(toEnd) { calculator.moveTo(typing.formula.items.size); true },
                    )
                },
            // The end of the line is left to the cursor.
            style = style, onTextLayout = { layout = it },
        )
        DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
            if (!typing.formula.isEmpty) MenuItem(stringResource(R.string.copy_formula), R.drawable.sym_content_copy) {
                menu = false
                copy(context, Writing.write(typing.formula, notation).text)
            }
            MenuItem(stringResource(R.string.paste), R.drawable.sym_content_paste) { menu = false; onPaste() }
            if (calculator.memory != null) MenuItem(stringResource(R.string.key_memory_recall), R.drawable.sym_memory) { menu = false; calculator.recallMemory() }
        }
    }
}

/**
 * The result in the largest of [sizes] in which all of it fits in one line. A longer one can be pushed along to see
 * more digits, which are worked out as they are needed.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ResultText(digits: Digits, sizes: List<TextUnit>, onDigits: (Digits, Int) -> Unit, onFraction: (Digits) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val calculator = LocalCalculator.current
    val context = LocalContext.current
    val notation = currentNotation()
    val measurer = rememberTextMeasurer()
    val base = if (calculator.done) MaterialTheme.typography.displayMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    else MaterialTheme.typography.displayMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val density = LocalDensity.current
    val width = constraints.maxWidth - with(density) { CursorRoom.roundToPx() }
    val fit = remember(digits, sizes, width, notation, density) {
        sizes.map { size ->
            fun wide(text: String) = measurer.measure(text, sized(base, size), constraints = Constraints()).size.width.toFloat()
            // The other signs are a little wider than a digit, and "…" can be there twice.
            val digit = wide("0000000000") / 10
            val spare = 2 * maxOf(wide("…") - digit, 0f) + maxOf(wide("−E") - 2 * digit, 0f)
            val room = ((width - spare) / digit).toInt().coerceAtLeast(8)
            Fit(size, digit, room, digits.line(room, notation))
        }.let { all -> all.firstOrNull { it.line.window(0, it.room).isWhole } ?: all.last() }
    }
    var position by remember(fit) { mutableFloatStateOf(0f) }
    var window by remember(fit) { mutableStateOf(fit.line.window(0, fit.room)) }
    LaunchedEffect(fit) {
        snapshotFlow { (position / fit.digit).toInt() }.collectLatest { at ->
            if (at != window.from) Calculation.compute(Calculation.NORMAL) { fit.line.window(at, fit.room) }?.let { window = it }
        }
    }
    val push = rememberScrollableState { delta ->
        val new = (position - delta).coerceIn(0f, fit.line.last(fit.room) * fit.digit)
        (position - new).also { position = new }
    }
    var menu by remember { mutableStateOf(false) }
    val seen = fit.line.decimalsUntil(window.until)
    Column(
        Modifier.fillMaxWidth().padding(end = CursorRoom).scrollable(push, Orientation.Horizontal, enabled = !window.isWhole).pointerInput(fit) { detectTapGestures(onLongPress = { menu = true }) },
        horizontalAlignment = Alignment.End,
    ) {
        if (window.from > 0) {
            val from = fit.line.decimalsUntil(window.from + 1) + 1
            Text(
                if (fit.line.exponent == null) stringResource(R.string.decimals_shown, from, maxOf(seen, from)) else stringResource(R.string.digits_shown, from + 1, seen + 1),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val live = calculator.done
        Text(
            window.text, Modifier.clearAndSetSemantics {
                contentDescription = "= ${window.text}"
                if (live) liveRegion = LiveRegionMode.Polite
                onLongClick { menu = true; true }
            },
            style = sized(base, fit.size), maxLines = 1, softWrap = false,
        )
    }
    Box(Modifier.align(Alignment.BottomEnd)) {
        DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
            @Composable
            fun item(text: Int, icon: Int, action: () -> Unit) = MenuItem(stringResource(text), icon) { menu = false; action() }
            item(R.string.copy_result, R.drawable.sym_content_copy) { copy(context, digits.copied(notation, if (fit.line.exponent == null) seen else 0)) }
            if (!window.isWhole) item(R.string.all_digits, R.drawable.sym_format_list_numbered) { onDigits(digits, seen) }
            if (remember(digits) { digits.fraction() } != null) item(R.string.as_fraction, R.drawable.sym_percent) { onFraction(digits) }
            item(R.string.key_memory_store, R.drawable.sym_memory) { calculator.keepInMemory() }
            item(R.string.key_memory_add, R.drawable.sym_add) { calculator.addToMemory() }
            item(R.string.key_memory_subtract, R.drawable.sym_remove) { calculator.addToMemory(subtract = true) }
        }
    }
}

/** A size of text, how wide a digit is in it, how many fit in the line, and the number written for that. */
private class Fit(val size: TextUnit, val digit: Float, val room: Int, val line: Line)
