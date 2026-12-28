// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import local.calculator.core.Formula
import local.calculator.core.Writing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun dayOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

/** What was calculated, a card for each day, the newest first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val calculator = LocalCalculator.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var clearing by remember { mutableStateOf(false) }
    val deleted = stringResource(R.string.deleted)
    val undo = stringResource(R.string.undo)
    val days by remember { derivedStateOf { calculator.entries.groupBy { dayOf(it.time) }.toList() } }
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection), containerColor = ScreenColor,
        topBar = {
            Bar(stringResource(R.string.history), scroll, onBack) {
                if (days.isNotEmpty()) SymButton(R.drawable.sym_delete, stringResource(R.string.clear_history)) { clearing = true }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { padding ->
        if (days.isEmpty()) return@Scaffold Empty(R.drawable.sym_history, stringResource(R.string.history_empty), Modifier.padding(padding).fillMaxSize())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, padding.calculateTopPadding(), 12.dp, padding.calculateBottomPadding() + 12.dp)) {
            for ((day, entries) in days) {
                item("day $day") {
                    val now = System.currentTimeMillis()
                    GroupTitle(DateUtils.getRelativeTimeSpanString(entries.first().time, now, DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_SHOW_DATE).toString())
                }
                items(entries, { it.id }) { entry ->
                    val index = entries.indexOf(entry)
                    Surface(
                        Modifier.animateItem().fillMaxWidth().padding(bottom = if (index < entries.lastIndex) 2.dp else 0.dp),
                        shape = groupShape(index, entries.size), color = MaterialTheme.colorScheme.surfaceBright,
                    ) {
                        EntryRow(entry, onBack) {
                            calculator.delete(entry)
                            scope.launch { if (snack.showSnackbar(deleted, undo) == SnackbarResult.ActionPerformed) calculator.restore(entry) }
                        }
                    }
                }
            }
        }
    }
    if (clearing) AlertDialog(
        { clearing = false },
        title = { Text(stringResource(R.string.clear_history)) },
        text = { Text(stringResource(R.string.clear_history_question)) },
        confirmButton = { TextButton({ clearing = false; calculator.clearHistory() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton({ clearing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A calculation. A tap takes its result into the formula that is being typed; the rest is in its menu. */
@Composable
private fun EntryRow(entry: Entry, onUsed: () -> Unit, onDelete: () -> Unit) {
    val calculator = LocalCalculator.current
    val context = LocalContext.current
    val notation = currentNotation()
    val formula = remember(entry.formula, notation) { Formula.parse(entry.formula)?.let { Writing.write(it, notation).text }.orEmpty() }
    val result = notation.localized(entry.shown)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface({ calculator.useResult(entry); onUsed() }, Modifier.weight(1f), color = MaterialTheme.colorScheme.surfaceBright) {
            Column(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp)) {
                Text(formula, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text("= $result", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            var menu by remember { mutableStateOf(false) }
            SymButton(R.drawable.sym_more_vert, stringResource(R.string.more_options)) { menu = true }
            DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                MenuItem(stringResource(R.string.use_result), R.drawable.sym_add) { menu = false; calculator.useResult(entry); onUsed() }
                MenuItem(stringResource(R.string.use_formula), R.drawable.sym_edit) { menu = false; calculator.useFormula(entry); onUsed() }
                MenuItem(stringResource(R.string.copy_result), R.drawable.sym_content_copy) { menu = false; calculator.copyResult(context, entry, notation) }
                MenuItem(stringResource(R.string.copy_formula), R.drawable.sym_content_copy) { menu = false; copy(context, formula) }
                MenuItem(stringResource(R.string.delete), R.drawable.sym_delete) { menu = false; onDelete() }
            }
        }
    }
}
