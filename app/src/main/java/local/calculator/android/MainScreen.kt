// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import local.calculator.core.Calculation
import local.calculator.core.Digits
import local.calculator.core.Outcome

/** What a dialog shows of a result: all its digits, of which [seen] were on the screen, or its [fraction]. */
private data class Shown(val digits: Digits, val seen: Int, val fraction: Boolean)

@Composable
fun MainScreen(onHistory: () -> Unit, onSettings: () -> Unit) {
    val calculator = LocalCalculator.current
    val context = LocalContext.current
    val notation = currentNotation()
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var open by rememberSaveable { mutableStateOf(false) }
    var shown by remember { mutableStateOf<Shown?>(null) }
    val wrong = stringResource(R.string.not_a_formula)
    fun paste() {
        if (!calculator.paste(copied(context).orEmpty(), notation)) scope.launch { snack.showSnackbar(wrong) }
    }
    // Formulas and numbers are written from left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val height = maxHeight
            val bar: @Composable () -> Unit = {
                TopLine(maxWidth <= height, onHistory, onSettings, ::paste, onDigits = { shown = Shown(it, 0, false) }, onFraction = { shown = Shown(it, 0, true) })
            }
            val display: @Composable (Modifier, Boolean) -> Unit = { modifier, low ->
                Surface(modifier.pullDown(onHistory), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) {
                    Display(Modifier.fillMaxSize(), low, onDigits = { digits, seen -> shown = Shown(digits, seen, false) }, onFraction = { shown = Shown(it, 0, true) }, ::paste)
                }
            }
            if (maxWidth > height) Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                val low = height < 480.dp
                if (low) Row(Modifier.weight(0.42f), Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    display(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp), true)
                    Box(Modifier.width(IntrinsicSize.Min).widthIn(max = 260.dp)) { bar() }
                } else {
                    bar()
                    display(Modifier.weight(0.7f).fillMaxWidth(), false)
                }
                Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                    WideFunctionKeys(Modifier.weight(1f).fillMaxHeight())
                    NumberKeys(Modifier.weight(1f).fillMaxHeight())
                }
            } else Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                bar()
                display(Modifier.weight(1f).fillMaxWidth(), height < 560.dp)
                val key = ((height - 64.dp) * 0.09f).coerceIn(36.dp, 76.dp)
                val function = (key * 0.7f).coerceIn(32.dp, 48.dp)
                Spacer(Modifier.height(12.dp))
                FunctionKeys(open, { open = it }, Modifier.fillMaxWidth().animateContentSize().height(if (open) function * 3 + KeyGap * 2 else function))
                Spacer(Modifier.height(KeyGap))
                NumberKeys(Modifier.fillMaxWidth().height(key * 5 + KeyGap * 4))
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
        }
    }
    shown?.let { ResultDialog(it) { shown = null } }
}

/** Pulling the display down brings the history, which is above it. */
@Composable
private fun Modifier.pullDown(onPull: () -> Unit): Modifier {
    var pulled by remember { mutableFloatStateOf(0f) }
    val enough = with(LocalDensity.current) { 40.dp.toPx() }
    return draggable(rememberDraggableState { pulled += it }, Orientation.Vertical, onDragStarted = { pulled = 0f }, onDragStopped = { if (pulled > enough) onPull() })
}

/** The unit of angles and the memory, the history and the menu. */
@Composable
private fun TopLine(angles: Boolean, onHistory: () -> Unit, onSettings: () -> Unit, onPaste: () -> Unit, onDigits: (Digits) -> Unit, onFraction: (Digits) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val calculator = LocalCalculator.current
        val notation = currentNotation()
        // On a wide screen there are always keys for them.
        if (angles) Chip(stringResource(if (calculator.degrees) R.string.degrees else R.string.radians), stringResource(if (calculator.degrees) R.string.degrees_spoken else R.string.radians_spoken)) { calculator.changeAngles(!calculator.degrees) }
        val memory = calculator.memory
        Box(Modifier.weight(1f)) {
            var choosing by remember { mutableStateOf(false) }
            if (memory != null) {
                val value = notation.localized(memory.shown)
                Chip("M $value", stringResource(R.string.memory) + " " + value) { choosing = true }
            }
            DropdownMenu(choosing, { choosing = false }, shape = MaterialTheme.shapes.medium) {
                MenuItem(stringResource(R.string.insert_memory), R.drawable.sym_memory) { choosing = false; calculator.recallMemory() }
                MenuItem(stringResource(R.string.forget_memory), R.drawable.sym_delete) { choosing = false; calculator.forgetMemory() }
            }
        }
        SymButton(R.drawable.sym_history, stringResource(R.string.history), onClick = onHistory)
        Box {
            var menu by remember { mutableStateOf(false) }
            SymButton(R.drawable.sym_more_vert, stringResource(R.string.more_options)) { menu = true }
            DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                val digits = (calculator.outcome as? Outcome.Result)?.digits
                MenuItem(stringResource(R.string.all_digits), R.drawable.sym_format_list_numbered, digits != null) { menu = false; digits?.let(onDigits) }
                MenuItem(stringResource(R.string.as_fraction), R.drawable.sym_percent, remember(digits) { digits?.fraction() } != null) { menu = false; digits?.let(onFraction) }
                MenuItem(stringResource(R.string.paste), R.drawable.sym_content_paste) { menu = false; onPaste() }
                MenuItem(stringResource(R.string.settings), R.drawable.sym_settings) { menu = false; onSettings() }
            }
        }
    }

@Composable
private fun Chip(text: String, spoken: String, onClick: () -> Unit) =
    Surface(onClick, Modifier.height(32.dp).semantics { contentDescription = spoken }, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(Modifier.padding(horizontal = 12.dp), Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }

/** So many decimals of an endless number are shown at once. */
private const val MANY = 1000

@Composable
private fun ResultDialog(shown: Shown, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notation = currentNotation()
    val fraction = remember(shown) { if (shown.fraction) shown.digits.fraction() else null }
    // The whole number if it ends, and else a good part of it.
    val text by produceState<Pair<String, Boolean>?>(fraction?.let { it.text to true }, shown) {
        if (fraction != null) return@produceState
        value = Calculation.compute(Calculation.LONG) {
            shown.digits.exact(10_000, notation)?.let { it to true } ?: (shown.digits.written(maxOf(shown.seen, MANY), notation) to false)
        }
    }
    AlertDialog(
        onDismiss,
        title = { Text(stringResource(if (shown.fraction) R.string.as_fraction else R.string.all_digits)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Column {
                        Text(
                            text?.first ?: stringResource(R.string.calculating),
                            style = if (shown.fraction) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        fraction?.mixed?.let { Text("= $it", style = MaterialTheme.typography.titleLarge) }
                    }
                }
                val exact = text?.second
                if (exact != null) Text(
                    if (exact) stringResource(R.string.exact) else stringResource(R.string.first_decimals, maxOf(shown.seen, MANY)),
                    Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { TextButton({ text?.let { copy(context, it.first) }; onDismiss() }, enabled = text != null) { Text(stringResource(R.string.copy)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
