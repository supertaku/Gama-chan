package com.supertaku.gamachan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2026, 12, 30)

    /** The database as version 1 of the app made it, from the layout exported then. */
    private fun makeVersion1(fill: (SQLiteDatabase) -> Unit) {
        val file = File("schemas/com.supertaku.gamachan.data.GamachanDatabase/1.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        val path = context.getDatabasePath(GamachanDatabase.FILE)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { database ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                database.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) database.execSQL(setup.getString(i))
            fill(database)
            database.version = 1
        }
    }

    @Test
    fun version1KeepsItsDataAndGainsAnEmptyNote() {
        makeVersion1 {
            it.execSQL("INSERT INTO accounts VALUES (1, 'CASH', 'Cash', 1, NULL, 0)")
            it.execSQL("INSERT INTO accounts VALUES (2, 'EXPENSE', 'Food', 0, NULL, 0)")
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount) " +
                    "VALUES (4, ${day.toEpochDay()}, 'expense', 1, 2, 8000)",
            )
            it.execSQL("INSERT INTO settings VALUES (1, 'weekly:5', 50000, ${day.toEpochDay()}, 1, 4)")
        }
        val cash = Account(1, AccountKind.CASH)
        val food = Account(2, AccountKind.EXPENSE)
        val old = Transaction(4, day, Event.Expense(cash, food, 80_00))

        // Opened the way the app opens it, so a migration that is not registered fails here.
        val database = GamachanDatabase.open(context)
        runBlocking(Dispatchers.IO) {
            val store = Store(database)
            val book = store.book.first()
            assertEquals(listOf(Entry(old, note = "")), book.entries)
            assertEquals(listOf("Cash", "Food"), book.accounts.map { it.name })
            assertEquals(true, store.settings().setupFinished)

            val added = store.add(day, Event.Expense(cash, food, 1_00), note = "coffee", today = day)
            assertEquals(5L, added.id)
            assertEquals(listOf("", "coffee"), store.book.first().entries.map { it.note })
        }
        database.close()
    }
}
