// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScrollPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(Modifier.nestedScroll(scroll.nestedScrollConnection), containerColor = ScreenColor, topBar = { Bar(title, scroll, onBack) }) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 16.dp)) { content() }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onLicences: () -> Unit) = ScrollPage(stringResource(R.string.settings), onBack) {
    val calculator = LocalCalculator.current
    val context = LocalContext.current
    Group(stringResource(R.string.settings_general), {
        SwitchLine(stringResource(R.string.settings_vibrate), stringResource(R.string.settings_vibrate_detail), R.drawable.sym_vibration, calculator.vibrates) { calculator.vibrates = it }
    }, {
        SwitchLine(stringResource(R.string.settings_history), stringResource(R.string.settings_history_detail), R.drawable.sym_history, calculator.keepsHistory) { calculator.keepsHistory = it }
    })
    Group(stringResource(R.string.about), {
        val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
        Line(stringResource(R.string.app_name), stringResource(R.string.version, version.orEmpty()), R.drawable.sym_info)
    }, {
        Line(stringResource(R.string.licences), stringResource(R.string.licences_detail), R.drawable.sym_description, Modifier.clickable(onClick = onLicences))
    })
}

/** What the app is made of, and the licence that most of it asks to be passed on. */
@Composable
fun LicencesScreen(onBack: () -> Unit) = ScrollPage(stringResource(R.string.licences), onBack) {
    val context = LocalContext.current
    val text = remember { context.assets.open("licences.txt").bufferedReader().use { it.readText() } }
    Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
