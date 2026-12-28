// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Escale's search gets for what is typed there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareWithEscaleTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun ask(query: String, extras: Bundle? = null) = ShareWithEscale().calculate(context, query, extras)

    @Test
    fun answers() {
        val sum = ask("1234.5*2")
        assertTrue(sum.getBoolean("ready"))
        assertEquals("1,234.5×2", sum.getString("formula"))
        assertEquals("2,469", sum.getString("result"))
        assertEquals("2469", sum.getString("copy"))
        assertFalse(sum.containsKey("degrees"))
        assertEquals("0.333333…", ask("1/3", Bundle().apply { putInt("room", 9) }).getString("result"))
        assertEquals("0.33333333333333333333", ask("1/3").getString("copy"))
    }

    @Test
    fun angles() {
        assertEquals("0.5", ask("sin(30)").getString("result"))
        assertTrue(ask("sin(30)").getBoolean("degrees"))
        context.getSharedPreferences("calculator", Context.MODE_PRIVATE).edit().putBoolean("degrees", false).commit()
        assertTrue(ask("sin(30)").getString("result")!!.startsWith("−0.988"))
        assertFalse(ask("sin(30)").getBoolean("degrees", true))
    }

    @Test
    fun nothingToCalculate() {
        for (query in listOf("", "12", "hello", "1/0", "2+", "c++", "0x10", "0b11", "077")) {
            assertTrue(query, ask(query).getBoolean("ready"))
            assertNull(query, ask(query).getString("result"))
        }
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun portuguese() {
        val answer = ask("1500,5*2")
        assertEquals("1.500,5×2", answer.getString("formula"))
        assertEquals("3.001", answer.getString("result"))
    }

    /** Anyone but Escale is turned away. */
    @Test
    fun strangers() {
        val provider = Robolectric.buildContentProvider(ShareWithEscale::class.java).create("${context.packageName}.escale").get()
        assertThrows(SecurityException::class.java) { provider.call("calculate", "1+1", null) }
    }
}
