// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import local.calculator.core.Outcome
import local.escale.theme.EscaleTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.TimeZone

/** Waits until [calculator] has worked out what it was asked, as it does that on other threads. */
fun settle(calculator: Calculator, done: () -> Boolean = { calculator.outcome != null }) {
    repeat(1000) {
        // The timeouts are kept by the main thread's clock, which only moves when it is told to.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
        if (done()) return
        Thread.sleep(10)
    }
    error("Nothing came of ${calculator.typing.formula.code}")
}

/**
 * The screens with sample calculations, drawn on the JVM in light and dark and with Escale's square and round corners.
 * `gradle :app:recordRoborazziDebug` redraws src/test/screenshots.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class ScreensTest(private val dark: Boolean, private val corner: Int) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val name = (if (dark) "dark" else "light") + "_r$corner"

    @Before
    fun setUp() {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        SampleTheme.use(context, corner)
        // Compose's own test runner opens a plain ComponentActivity, which the app does not declare.
        shadowOf(context.packageManager).addOrUpdateActivity(ActivityInfo().apply {
            this.name = ComponentActivity::class.java.name
            packageName = context.packageName
        })
    }

    private fun calculator() = Calculator(context, History(context, null), CoroutineScope(Dispatchers.Main), Dispatchers.Main)

    private fun type(calculator: Calculator, text: String, finish: Boolean = false) {
        calculator.open(local.calculator.core.Reading.formula(text)!!)
        settle(calculator)
        if (finish) {
            calculator.finish()
            settle(calculator) { calculator.done || calculator.outcome is Outcome.Failure }
        }
    }

    /** The cursor blinks without end, so the clock is moved by hand: waiting for idle would hang. */
    private fun shoot(file: String?, calculator: Calculator, content: @Composable () -> Unit = { MainScreen({}, {}) }, act: ComposeUiTest.() -> Unit = {}) = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalCalculator provides calculator) { EscaleTheme { androidx.compose.material3.Surface(color = ScreenColor) { content() } } } }
        mainClock.advanceTimeBy(1100)
        act()
        if (file != null) onRoot().captureRoboImage("src/test/screenshots/${file}_$name.png")
    }

    private fun ComposeUiTest.press(description: String) {
        onNodeWithContentDescription(description).performClick()
        mainClock.advanceTimeBy(1000)
        shadowOf(Looper.getMainLooper()).idle()
        // To where the cursor shows again.
        mainClock.advanceTimeBy(100)
    }

    @Test
    fun typing() = shoot("typing", calculator().also { type(it, "1250*3+499.9") })

    @Test
    fun functions() = shoot("functions", calculator().also {
        type(it, "42*3", finish = true)
        it.keepInMemory()
        type(it, "sin(60)^2+√2")
    }) { press("More functions") }

    @Test
    fun result() = shoot("result", calculator().also { type(it, "2500*1.0475^12", finish = true) })

    /** Pushed along, the result shows its later digits, and says which they are. */
    @Test
    fun digits() = shoot("digits", calculator().also { type(it, "1/7", finish = true) }) {
        onNode(hasContentDescription("= ", substring = true)).performTouchInput { swipeLeft(durationMillis = 400) }
        repeat(10) {
            mainClock.advanceTimeBy(400)
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
        }
        onNodeWithText("Decimals", substring = true).assertExists()
    }

    /** A result as a fraction, from the menu. */
    @Test
    fun fraction() = shoot(null, calculator().also { type(it, "7/3", finish = true) }) {
        press("More options")
        onNodeWithText("As a fraction").performClick()
        mainClock.advanceTimeBy(1000)
        onNodeWithText("= 2 1/3").assertExists()
        onNodeWithText("This is the exact number.").assertExists()
        onNode(isDialog()).captureRoboImage("src/test/screenshots/fraction_$name.png")
    }

    /** All digits of a number that ends, however long it is. */
    @Test
    fun allDigits() = shoot(null, calculator().also { type(it, "2^200", finish = true) }) {
        press("More options")
        onNodeWithText("All digits").performClick()
        repeat(5) {
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
            mainClock.advanceTimeBy(500)
        }
        onNodeWithText("1606938044258990275541962092341162602522202993782792835301376").assertExists()
    }

    /** The keys do what they say, also from the history. */
    @Test
    fun pressing() {
        val calculator = calculator()
        shoot(null, calculator) {
            for (key in listOf("1", "2", "times", "parenthesis", "3", "plus", "4", "parenthesis")) press(key)
            assertEquals("12*(3+4)", calculator.typing.formula.code)
            press("equals")
            settle(calculator) { calculator.done }
            press("Delete")
            press("Delete")
            assertEquals("12*(3+4", calculator.typing.formula.code)
            press("More functions")
            press("Inverse functions")
            press("ten to the power of")
            assertEquals("12*(3+410^", calculator.typing.formula.code)
            press("Clear")
            assertEquals("", calculator.typing.formula.code)
        }
    }

    @Test
    fun failure() {
        val calculator = calculator()
        // Equal, which nothing here can know.
        calculator.open(local.calculator.core.Reading.formula("1/(√11*√13-√143)")!!)
        calculator.finish()
        settle(calculator) { calculator.outcome is Outcome.Failure }
        shoot("failure", calculator)
    }

    /** A formula of several lines, in Portuguese and with the largest text. */
    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h740dp-xhdpi", fontScale = 1.5f)
    fun large() {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        shoot("large", calculator().also {
            type(it, "1234567.89*(98765.4321-1.5)+sin(12.5)*1000000-77")
            it.moveTo(9)
        }) { press("Mais funções") }
    }

    @Test
    fun history() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val now = System.currentTimeMillis()
        val history = History(context, null)
        for ((i, entry) in listOf("85*12" to "1,020", "sin(30)*4" to "2", "100/7" to "14.2857142857142857…", "2^200" to "1.60693804425899E60", "1899-15%" to "1,614.15").withIndex()) {
            history.add(Entry(0, entry.first, true, entry.second, now - (4 - i) / 2 * 86_400_000L))
        }
        val calculator = Calculator(context, history, CoroutineScope(Dispatchers.Main), Dispatchers.Main)
        settle(calculator) { calculator.entries.size == 5 }
        shoot("history", calculator, { HistoryScreen {} })
    }

    @Test
    fun settings() = shoot("settings", calculator(), { SettingsScreen({}, {}) })

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun wide() {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        shoot("wide", calculator().also { type(it, "3*(4+5)²") })
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0} corner={1}")
        fun cases() = listOf(arrayOf<Any>(false, 0), arrayOf<Any>(false, 24), arrayOf<Any>(true, 0), arrayOf<Any>(true, 24))
    }
}
