// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import local.calculator.core.Answer
import local.calculator.core.Calculation
import local.calculator.core.Digits
import local.calculator.core.Formula
import local.calculator.core.Key
import local.calculator.core.Notation
import local.calculator.core.Outcome
import local.calculator.core.Reading
import local.calculator.core.Typing

/**
 * The calculator itself, without its looks: what is typed, its result, the memory and the history. It lives as long as
 * the process, and what is typed is still there after that. For the main thread.
 */
class Calculator(
    context: Context, private val history: History = History(context.applicationContext),
    private val scope: CoroutineScope = MainScope(), private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val prefs = context.applicationContext.getSharedPreferences("calculator", Context.MODE_PRIVATE)

    var typing by mutableStateOf(Typing())
        private set

    /** What became of the formula: shown small while it is typed, and large once it is [done]. */
    var outcome by mutableStateOf<Outcome?>(null)
        private set

    /** Whether the user asked for the result. The next number starts a new formula, and an operator goes on with the result. */
    var done by mutableStateOf(false)
        private set

    /** Whether a result that was asked for takes a while. */
    var busy by mutableStateOf(false)
        private set
    var degrees by mutableStateOf(prefs.getBoolean("degrees", true))
        private set

    /** Whether the keys show the inverse functions. */
    var inverse by mutableStateOf(false)
    var memory by mutableStateOf<Answer?>(null)
        private set

    var vibrates by setting("vibrate")
    var keepsHistory by setting("history")

    /** The newest first. */
    val entries = mutableStateListOf<Entry>()

    private val storing = Mutex()
    private var job: Job? = null

    init {
        val formula = prefs.getString("formula", null)?.let(Formula::parse) ?: Formula.Empty
        typing = Typing(formula).moveTo(prefs.getInt("cursor", formula.items.size))
        memory = prefs.getString("memory", null)?.let(Formula::parse)?.items?.singleOrNull() as? Answer
        if (prefs.getBoolean("done", false)) work(Calculation.NORMAL) { if (it is Outcome.Result) done = true } else preview()
        store { it.all() }
    }

    private fun setting(name: String) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        private val state = mutableStateOf(prefs.getBoolean(name, true))
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) {
            state.value = value
            prefs.edit().putBoolean(name, value).apply()
        }
    }

    private fun save() = prefs.edit().putString("formula", typing.formula.code).putInt("cursor", typing.cursor).putBoolean("done", done)
        .putBoolean("degrees", degrees).putString("memory", memory?.code).apply()

    private fun change(new: Typing) {
        typing = new
        done = false
        preview()
        save()
    }

    /** Works out what is typed, and hands it to [then] unless something else is typed meanwhile. */
    private fun work(timeout: Long, then: (Outcome) -> Unit) {
        job?.cancel()
        busy = false
        val formula = typing.formula
        val degrees = degrees
        job = scope.launch {
            // An old result goes when the new one is not there at once, but does not flicker.
            val late = launch {
                delay(200)
                if (timeout == Calculation.QUICK) outcome = null else busy = true
            }
            val new = Calculation.run(formula, degrees, timeout)
            late.cancel()
            busy = false
            outcome = new
            then(new)
        }
    }

    /** Shows the result of what is typed so far, if there is one. */
    private fun preview() {
        if (outcome is Outcome.Failure) outcome = null
        if (typing.formula.isInteresting) return work(Calculation.QUICK) { if (it is Outcome.Failure) outcome = null }
        job?.cancel()
        busy = false
        outcome = null
    }

    /** The result as something to go on with; null while there is none. */
    fun answer(): Answer? = (outcome as? Outcome.Result)?.let { Answer.of(typing.formula, degrees, it.digits) }

    fun press(key: Key) = change(start(key).type(key))

    fun parenthesis() = change((if (done) Typing() else typing).parenthesis())

    /** After a result an operator goes on with it, and anything else begins anew. */
    private fun start(key: Key): Typing {
        if (!done) return typing
        val goesOn = key.kind == Key.Kind.Binary || key.kind == Key.Kind.Suffix
        return if (goesOn) Typing(Formula.of(answer() ?: return typing)) else Typing()
    }

    /** Types several keys that belong together, such as those of 10ˣ. */
    fun press(vararg keys: Key) = change(keys.fold(start(keys.first())) { typing, key -> typing.type(key) })

    fun erase() {
        if (busy) return preview()
        change(if (done) typing.moveTo(typing.formula.items.size) else typing.erase())
    }

    fun clear() = change(Typing())

    fun moveTo(index: Int) = change(typing.moveTo(index))

    fun changeAngles(toDegrees: Boolean) {
        if (toDegrees == degrees) return
        // A result that was asked for stays what it is.
        val result = answer().takeIf { done && typing.formula.turns }
        degrees = toDegrees
        if (result != null) change(Typing(Formula.of(result))) else if (!done) change(typing) else save()
    }

    /** Works out what is typed for good, with the time that [patient] users have. */
    fun finish(patient: Boolean = false) {
        if (done || busy || !typing.formula.isInteresting) return
        typing = typing.moveTo(typing.formula.items.size)
        work(if (patient) Calculation.LONG else Calculation.NORMAL) {
            if (it !is Outcome.Result) return@work
            done = true
            save()
            if (keepsHistory) remember(it.digits)
        }
    }

    private fun remember(digits: Digits) {
        val entry = Entry(0, typing.formula.trimmed().code, degrees, digits.line(SHOWN, Notation.Plain).window(0, SHOWN).text, System.currentTimeMillis())
        store { listOf(it.add(entry)) }
    }

    /** Puts what [read] returns in front of [entries]. */
    private fun store(read: (History) -> List<Entry>) {
        scope.launch {
            storing.withLock {
                try {
                    entries.addAll(0, withContext(io) { read(history) })
                } catch (e: android.database.sqlite.SQLiteException) {
                    Log.w("Calculator", "The history cannot be read or written", e)
                }
            }
        }
    }

    fun delete(entry: Entry) {
        entries.remove(entry)
        store { it.delete(entry.id); emptyList() }
    }

    /** Puts [entry] back after it was deleted. */
    fun restore(entry: Entry) {
        scope.launch {
            storing.withLock {
                val back = withContext(io) { history.restore(entry) }
                entries.add(entries.indexOfFirst { it.id < back.id }.let { if (it < 0) entries.size else it }, back)
            }
        }
    }

    fun clearHistory() {
        entries.clear()
        store { it.clear(); emptyList() }
    }

    /** Inserts something that was worked out or copied before. */
    fun insert(formula: Formula) = change((if (done) Typing() else typing).insert(formula))

    /** Reads [text], as from the clipboard; false when it is not a formula. */
    fun paste(text: String, notation: Notation): Boolean {
        insert(Reading.formula(text, notation) ?: return false)
        return true
    }

    /** Starts anew with [formula]. */
    fun open(formula: Formula) = change(Typing(formula))

    fun useFormula(entry: Entry) {
        val formula = Formula.parse(entry.formula) ?: return
        if (formula.turns) degrees = entry.degrees
        open(formula)
    }

    fun useResult(entry: Entry) = again(entry) { formula, digits -> insert(Formula.of(Answer.of(formula, entry.degrees, digits))) }

    fun copyResult(context: Context, entry: Entry, notation: Notation) = again(entry) { _, digits -> copy(context, digits.copied(notation)) }

    /** Works out [entry] again, as only a few of its digits are kept. */
    private fun again(entry: Entry, then: (Formula, Digits) -> Unit) {
        val formula = Formula.parse(entry.formula) ?: return
        scope.launch { (Calculation.run(formula, entry.degrees, Calculation.LONG) as? Outcome.Result)?.let { then(formula, it.digits) } }
    }

    fun keepInMemory() {
        memory = answer() ?: return
        save()
    }

    fun forgetMemory() {
        memory = null
        save()
    }

    /** Adds the result to the memory, or subtracts it. */
    fun addToMemory(subtract: Boolean = false) {
        val new = answer() ?: return
        val sum = Formula(listOfNotNull(memory, if (subtract) Key.Subtract else Key.Add.takeIf { memory != null }, new))
        scope.launch {
            val result = Calculation.run(sum, degrees, Calculation.NORMAL) as? Outcome.Result ?: return@launch
            memory = Answer.of(sum, degrees, result.digits)
            save()
        }
    }

    fun recallMemory() = memory?.let { insert(Formula.of(it)) }

    companion object {
        /** So many characters of a result are kept in the history. */
        private const val SHOWN = 22

        private var instance: Calculator? = null

        fun of(context: Context): Calculator = instance ?: Calculator(context).also { instance = it }

        /** For Escale's questions, which come on other threads. */
        fun usesDegrees(context: Context) = context.getSharedPreferences("calculator", Context.MODE_PRIVATE).getBoolean("degrees", true)
    }
}
