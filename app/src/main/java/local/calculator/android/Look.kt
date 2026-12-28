// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// Escale's look, as docs/look.md in its repository has it.

@Composable
fun Sym(@DrawableRes id: Int, description: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier.size(24.dp), tint)

@Composable
fun SymButton(@DrawableRes id: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) =
    IconButton(onClick, enabled = enabled) { Sym(id, description) }

/** Escale's screens: surfaceContainer, with a top bar of the same colour that darkens when scrolled. */
val ScreenColor: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun barColors() = TopAppBarDefaults.topAppBarColors(containerColor = ScreenColor, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

/** The bar of a sub-screen: a centred title, and an arrow back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, scroll: TopAppBarScrollBehavior?, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) = CenterAlignedTopAppBar(
    { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    navigationIcon = { SymButton(R.drawable.sym_arrow_back, stringResource(R.string.back), onClick = onBack) },
    actions = actions, colors = barColors(), scrollBehavior = scroll,
)

/** The shape of row [index] of [count] in a list drawn as one Escale group. */
@Composable
fun groupShape(index: Int, count: Int): Shape {
    val outer = MaterialTheme.shapes.medium
    val inner = MaterialTheme.shapes.extraSmall
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(top.topStart, top.topEnd, bottom.bottomEnd, bottom.bottomStart)
}

@Composable
fun GroupTitle(text: String) =
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)

/** Escale's preference group: a title, and rows on surfaceBright, 2 dp apart. */
@Composable
fun Group(title: String, vararg rows: @Composable () -> Unit) = Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    GroupTitle(title)
    rows.forEachIndexed { i, row -> Surface(Modifier.fillMaxWidth(), shape = groupShape(i, rows.size), color = MaterialTheme.colorScheme.surfaceBright) { row() } }
}

/** A row: an icon, a title with a detail under it, and a control at the end. */
@Composable
fun Line(title: String, detail: String?, @DrawableRes icon: Int, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Sym(icon, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }

@Composable
fun SwitchLine(title: String, detail: String?, @DrawableRes icon: Int, on: Boolean, onChange: (Boolean) -> Unit) =
    Line(title, detail, icon, Modifier.clickable(role = Role.Switch) { onChange(!on) }) { Switch(on, onChange) }

@Composable
fun MenuItem(text: String, @DrawableRes icon: Int, enabled: Boolean = true, onClick: () -> Unit) =
    DropdownMenuItem({ Text(text) }, onClick, leadingIcon = { Sym(icon) }, enabled = enabled)

/** An empty screen, as Escale's: an icon and a line. */
@Composable
fun Empty(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) =
    Column(modifier.padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(icon), null, Modifier.padding(bottom = 24.dp).size(64.dp), color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
    }
