// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import local.calculator.core.Key
import local.calculator.core.Reading
import local.escale.theme.EscaleTheme

val LocalCalculator = staticCompositionLocalOf<Calculator> { error("No calculator") }

enum class Screen { Main, History, Settings, Licences }

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf(Screen.Main)
    private val calculator by lazy { Calculator.of(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) read(intent)
        else screen = Screen.entries[savedInstanceState.getInt("screen")]
        setContent {
            CompositionLocalProvider(LocalCalculator provides calculator) {
                EscaleTheme { Root(screen) { screen = it } }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("screen", screen.ordinal)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    /** Escale's search hands over what was typed there. */
    private fun read(intent: Intent) {
        if (intent.action != ACTION_OPEN) return
        val formula = Reading.formula(intent.getStringExtra("formula").orEmpty().take(500)) ?: return
        screen = Screen.Main
        calculator.open(formula)
    }

    /** A keyboard types into the calculator, whatever is in focus on its screen. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (screen != Screen.Main || event.action != KeyEvent.ACTION_DOWN || !type(event)) return super.dispatchKeyEvent(event)
        return true
    }

    private fun type(event: KeyEvent): Boolean {
        val typing = calculator.typing
        if (event.isCtrlPressed) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_V -> calculator.paste(copied(this).orEmpty(), notation(resources.configuration.locales[0]))
                KeyEvent.KEYCODE_C -> (calculator.outcome as? local.calculator.core.Outcome.Result)?.let { copy(this, it.digits.copied(notation(resources.configuration.locales[0]))) }
                else -> return false
            }
            return true
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_NUMPAD_EQUALS -> calculator.finish()
            KeyEvent.KEYCODE_DEL -> calculator.erase()
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_FORWARD_DEL -> calculator.clear()
            KeyEvent.KEYCODE_DPAD_LEFT -> calculator.moveTo(typing.cursor - 1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> calculator.moveTo(typing.cursor + 1)
            KeyEvent.KEYCODE_MOVE_HOME -> calculator.moveTo(0)
            KeyEvent.KEYCODE_MOVE_END -> calculator.moveTo(typing.formula.items.size)
            else -> {
                val char = event.unicodeChar.takeIf { it > 0 }?.toChar() ?: return false
                if (char == '=') calculator.finish() else calculator.press(functions[char.lowercaseChar()] ?: Reading.key(char) ?: return false)
            }
        }
        return true
    }

    companion object {
        /** Opens the calculator with the text in the extra `formula`. */
        const val ACTION_OPEN = "local.calculator.action.OPEN"

        /** The functions by their first letter, as nobody types them out. */
        private val functions = mapOf('s' to Key.Sin, 'c' to Key.Cos, 't' to Key.Tan, 'l' to Key.Log, 'n' to Key.Ln, 'r' to Key.Root)
    }
}

@Composable
fun Root(screen: Screen, onGo: (Screen) -> Unit) {
    fun back() = onGo(if (screen == Screen.Licences) Screen.Settings else Screen.Main)
    BackHandler(screen != Screen.Main, ::back)
    Surface(Modifier.fillMaxSize(), color = ScreenColor) {
        AnimatedContent(screen, transitionSpec = {
            // The history is above the calculator, as when it is pulled down.
            when {
                targetState == Screen.History -> slideInVertically { -it } togetherWith fadeOut()
                initialState == Screen.History -> fadeIn() togetherWith slideOutVertically { -it }
                else -> fadeIn() togetherWith fadeOut()
            }
        }, label = "screen") { shown ->
            when (shown) {
                Screen.Main -> MainScreen(onHistory = { onGo(Screen.History) }, onSettings = { onGo(Screen.Settings) })
                Screen.History -> HistoryScreen(::back)
                Screen.Settings -> SettingsScreen(::back) { onGo(Screen.Licences) }
                Screen.Licences -> LicencesScreen(::back)
            }
        }
    }
}
