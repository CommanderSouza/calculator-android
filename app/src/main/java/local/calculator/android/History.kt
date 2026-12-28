// SPDX-License-Identifier: GPL-3.0-or-later
package local.calculator.android

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** A calculation that was done: its [formula] as [local.calculator.core.Formula.code] and what was [shown] for it. */
data class Entry(val id: Long, val formula: String, val degrees: Boolean, val shown: String, val time: Long)

/** The calculations that were done, kept on the phone until they are deleted. Not for the main thread. */
class History(context: Context, name: String? = "history.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, formula TEXT NOT NULL, degrees INTEGER NOT NULL, shown TEXT NOT NULL, time INTEGER NOT NULL)")

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    /** All of them, the newest first. */
    fun all(): List<Entry> = readableDatabase.query("entries", null, null, null, null, null, "id DESC").use { rows ->
        buildList { while (rows.moveToNext()) add(Entry(rows.getLong(0), rows.getString(1), rows.getInt(2) != 0, rows.getString(3), rows.getLong(4))) }
    }

    /** Keeps [entry], whose id is of no matter, and returns it with its own. */
    fun add(entry: Entry): Entry = insert(entry, null)

    /** Puts [entry] back in its place. */
    fun restore(entry: Entry): Entry = insert(entry, entry.id)

    private fun insert(entry: Entry, id: Long?): Entry {
        val row = ContentValues().apply {
            put("id", id)
            put("formula", entry.formula)
            put("degrees", if (entry.degrees) 1 else 0)
            put("shown", entry.shown)
            put("time", entry.time)
        }
        return entry.copy(id = writableDatabase.insertOrThrow("entries", null, row))
    }

    fun delete(id: Long) {
        writableDatabase.delete("entries", "id = ?", arrayOf("$id"))
    }

    fun clear() {
        writableDatabase.delete("entries", null, null)
    }
}
