package com.supertaku.gamachan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.mascot.MascotMemory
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

    /** The database as an older version of the app made it, from the layout exported then. */
    private fun makeVersion(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val file = File("schemas/com.supertaku.gamachan.data.GamachanDatabase/$version.json")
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
            database.version = version
        }
    }

    @Test
    fun version1KeepsItsDataAndGainsAnEmptyNote() {
        makeVersion(1) {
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
            assertEquals(listOf(null, "Food"), book.accounts.map { it.starter })
            assertEquals(true, store.settings().setupFinished)

            val added = store.add(day, Event.Expense(cash, food, 1_00), note = "coffee", today = day)
            assertEquals(5L, added.id)
            assertEquals(listOf("", "coffee"), store.book.first().entries.map { it.note })
        }
        database.close()
    }

    @Test
    fun version2KeepsItsDataAndGainsTheTablesForPlans() {
        makeVersion(2) {
            it.execSQL("INSERT INTO accounts VALUES (1, 'CASH', 'Cash', 1, NULL, 0)")
            it.execSQL("INSERT INTO accounts VALUES (2, 'EXPENSE', 'Food', 0, NULL, 0)")
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount, note) " +
                    "VALUES (4, ${day.toEpochDay()}, 'expense', 1, 2, 8000, 'coffee')",
            )
            it.execSQL("INSERT INTO settings VALUES (1, 'weekly:5', 50000, ${day.toEpochDay()}, 1, 4)")
        }
        val cash = Account(1, AccountKind.CASH)
        val food = Account(2, AccountKind.EXPENSE)
        val old = Transaction(4, day, Event.Expense(cash, food, 80_00))

        // Room checks every table against the entities as it opens, so wrong SQL fails here.
        val database = GamachanDatabase.open(context)
        runBlocking(Dispatchers.IO) {
            val store = Store(database)
            val book = store.book.first()
            assertEquals(listOf(Entry(old, note = "coffee")), book.entries)
            assertEquals(Plans(), book.plans)
            assertEquals(listOf(false, false), book.accounts.map { it.hidden })
            // What a category was from the start is kept, so that it can be renamed.
            assertEquals(listOf(null, "Food"), book.accounts.map { it.starter })
            assertEquals(null, store.settings().scheduleSince)
            // Gama-chan starts out normal, with his jokes on.
            assertEquals(MascotMemory(), store.settings().mascot)
            assertEquals(false, store.settings().jokesMuted)
            // Cash was never counted, and no gap was answered.
            assertEquals(null, store.settings().coinsAskedOn)
            assertEquals(null, store.settings().gapAnsweredOn)
            // No backup was ever made.
            assertEquals(null, store.settings().lastBackupOn)
            assertEquals(false, store.settings().appLock)
            store.setAppLock(true)
            assertEquals(true, store.settings().appLock)
            assertEquals(false, store.settings().hideAmounts)
            store.hideAmounts(true)
            assertEquals(true, store.settings().hideAmounts)
            store.backedUp(day)
            assertEquals(day, store.settings().lastBackupOn)
            store.countAsked(day)
            assertEquals(day, store.settings().coinsAskedOn)
            store.muteJokes(true)
            assertEquals(true, store.settings().jokesMuted)
            // 500 kept out of 0 or less in cash, seen for the first time.
            store.updateMascot(day)
            assertEquals(MascotMemory(shortSince = day), store.settings().mascot)

            // Each new table takes what is saved in it.
            val id = store.savePlanned(
                PlannedRow(
                    name = "Internet",
                    amount = 1_699_00,
                    firstDue = day.toEpochDay(),
                    repeats = "monthly",
                    accountId = 1,
                    categoryId = 2,
                ),
            )
            assertEquals(1L, id)
            val paid = store.confirmPlanned(id, day, day, Event.Expense(cash, food, 1_699_00), "", today = day)!!
            store.changePayday(day.plusDays(2), day.plusDays(3))
            store.saveSplit(SplitRow(paid.id, 1, 2, 3, 4))

            val after = store.plans()
            assertEquals(listOf(SettledRow(id, day.toEpochDay(), paid.id)), after.settled)
            assertEquals(day.plusDays(2).toEpochDay(), after.paydays.single().scheduled)
            assertEquals(SplitRow(paid.id, 1, 2, 3, 4), after.split)

            val ben = store.person(AccountKind.I_OWE, "Ben")
            store.add(day, Event.Borrow(cash, ben, 500_00), today = day)
            val repayment = PlannedRow(
                name = "Repay Ben",
                amount = 100_00,
                firstDue = day.toEpochDay(),
                repeats = "monthly",
                accountId = 1,
                lenderId = ben.id,
                interest = 5_00,
            )
            val planned = store.savePlanned(repayment)
            assertEquals(repayment.copy(id = planned), store.plans().planned.last())

            store.setBudget(food.id, 1_000_00)
            assertEquals(listOf(BudgetRow(food.id, 1_000_00)), store.plans().budgets)
            val wanted = GoalRow(
                name = "Trip",
                target = 5_000_00,
                plannedAmount = 100_00,
                plannedDate = day.toEpochDay(),
            )
            val goal = store.saveGoal(wanted)
            store.setAside(goal, cash.id, 50_00, day)
            store.finishGoal(goal, day)
            assertEquals(
                wanted.copy(id = goal, finishedOn = day.toEpochDay()),
                store.plans().goals.single(),
            )
            assertEquals(
                GoalMoveRow(1, goal, day.toEpochDay(), 50_00, toId = cash.id),
                store.plans().goalMoves.single(),
            )
        }
        database.close()
    }
}
