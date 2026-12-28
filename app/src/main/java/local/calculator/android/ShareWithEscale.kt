// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.runBlocking
import local.calculator.core.Calculation
import local.calculator.core.Formula
import local.calculator.core.Outcome
import local.calculator.core.Reading
import local.calculator.core.Writing
import local.escale.integration.EscaleProvider

/**
 * What Escale can ask the calculator: `calculate`, with what was typed into the launcher's search. The answer has the
 * `formula` and its `result` as text ready to show, the result to `copy`, and `degrees` where the angles matter. Without
 * a `result` the text is not a formula that the calculator can work out.
 */
class ShareWithEscale : EscaleProvider() {
    override fun answer(context: Context, method: String, arg: String?, extras: Bundle?): Bundle? =
        if (method == "calculate") calculate(context, arg.orEmpty(), extras) else null

    internal fun calculate(context: Context, query: String, extras: Bundle?): Bundle {
        val room = (extras?.getInt("room", ROOM) ?: ROOM).coerceIn(8, 60)
        val degrees = Calculator.usesDegrees(context)
        return Bundle().apply {
            putBoolean("ready", true)
            val formula = Reading.formula(query.take(500))?.takeIf(Formula::isInteresting) ?: return@apply
            val digits = (runBlocking { Calculation.run(formula, degrees, Calculation.QUICK) } as? Outcome.Result)?.digits ?: return@apply
            val notation = notation(context.resources.configuration.locales[0])
            putString("formula", Writing.write(formula, notation).text)
            putString("result", digits.line(room, notation).window(0, room).text)
            putString("copy", digits.copied(notation))
            if (formula.turns) putBoolean("degrees", degrees)
        }
    }

    private companion object {
        const val ROOM = 20
    }
}
