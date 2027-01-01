package com.supertaku.gamachan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.planStart
import com.supertaku.gamachan.mascot.MascotMemory
import com.supertaku.gamachan.plan.alreadyPaid
import com.supertaku.gamachan.plan.openDues
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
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

            val added = store.add(day, Event.Refund(cash, food, 1_00), note = "coffee", today = day)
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
            store.add(day, Event.BalanceCorrection(cash, 2_000_00), today = day)
            val paid = store.confirmPlanned(id, day, day, Event.Expense(cash, food, 1_699_00), "", today = day)!!
            store.changePayday(day.plusDays(2), day.plusDays(3))

            val after = store.plans()
            assertEquals(listOf(SettledRow(id, day.toEpochDay(), paid.id)), after.settled)
            assertEquals(day.plusDays(2).toEpochDay(), after.paydays.single().scheduled)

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
            assertEquals(listOf(food.id to 1_000_00L), store.plans().budgets.map { it.categoryId to it.amount })
            val wanted = GoalRow(
                name = "Trip",
                target = 5_000_00,
                perPayday = 100_00,
            )
            val goal = store.saveGoal(wanted, day)
            store.setAside(goal, cash.id, 50_00, day)
            store.finishGoal(goal, day)
            assertEquals(
                wanted.copy(id = goal, since = store.snapshot().planStart(day), finishedOn = day.toEpochDay()),
                store.plans().goals.single(),
            )
            assertEquals(
                GoalMoveRow(1, goal, day.toEpochDay(), 50_00, toId = cash.id),
                store.plans().goalMoves.single(),
            )
        }
        database.close()
    }

    /** What the owner's phone holds before the update to round 8. */
    @Test
    fun version3KeepsItsPlansBudgetsAndGoals() {
        makeVersion(3) {
            it.execSQL("INSERT INTO accounts VALUES (1, 'CASH', 'Cash', 1, NULL, 0, 0, NULL)")
            it.execSQL("INSERT INTO accounts VALUES (2, 'EXPENSE', 'Food', 0, NULL, 0, 0, 'Food')")
            it.execSQL("INSERT INTO accounts VALUES (3, 'EXPENSE', 'Fun', 0, NULL, 0, 1, 'Fun')")
            it.execSQL("INSERT INTO accounts VALUES (4, 'INCOME', 'Salary', 0, NULL, 0, 0, 'Salary')")
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount, note) " +
                    "VALUES (4, ${day.toEpochDay()}, 'income', 1, 4, 900000, 'Salary')",
            )
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount, note) " +
                    "VALUES (5, ${day.toEpochDay()}, 'income', 1, 4, 100, 'Salary')",
            )
            it.execSQL(
                "INSERT INTO settings (id, paySchedule, cushion, recordsSince, setupFinished, lastTransactionId, " +
                    "jokesMuted, appLock, hideAmounts) " +
                    "VALUES (1, 'monthly:15,31', 50000, ${day.toEpochDay() - 60}, 1, 5, 0, 1, 0)",
            )
            it.execSQL("INSERT INTO planned VALUES (1, 'Market', 50000, ${day.toEpochDay()}, 'weekly', 1, 2, NULL, NULL, NULL)")
            it.execSQL("INSERT INTO settled VALUES (1, ${day.toEpochDay()}, NULL)")
            it.execSQL("INSERT INTO paydays VALUES (${day.toEpochDay()}, NULL, 4)")
            it.execSQL("INSERT INTO splits VALUES (4, 1, 2, 3, 4)")
            it.execSQL("INSERT INTO budgets VALUES (2, 300000)")
            // Goal 2 was deleted, so its id is used up.
            it.execSQL("INSERT INTO goals VALUES (1, 'Trip', 500000, 50000, ${day.toEpochDay()}, 7, NULL)")
            it.execSQL("INSERT INTO goals VALUES (2, 'Gone', 1, NULL, NULL, 0, NULL)")
            it.execSQL("DELETE FROM goals WHERE id = 2")
            it.execSQL("INSERT INTO goal_moves VALUES (1, 1, ${day.toEpochDay()}, 5000, NULL, 1, NULL)")
        }

        val database = GamachanDatabase.open(context)
        runBlocking(Dispatchers.IO) {
            val store = Store(database)
            val book = store.book.first()

            assertEquals(listOf("Fun"), book.accounts.filter { it.hidden }.map { it.name })
            assertEquals(listOf(BudgetRow(1, categoryId = 2, amount = 3_000_00, eachPayday = false)), book.plans.budgets)
            val market = book.plans.planned.single()
            assertEquals("weekly" to null, market.repeats to market.payments)
            // The one that was skipped stays skipped, and the next is a week later.
            assertEquals(day.plusDays(7), book.openDues(day.plusDays(7)).single().date)
            // The amount is kept, now for each payday from tomorrow on.
            val trip = book.plans.goals.single()
            assertEquals(500_00L to null, trip.perPayday to trip.wantedBy)
            assertEquals(5_000_00L, trip.target)
            assertEquals(LocalDate.now(ZoneOffset.UTC).plusDays(1).toEpochDay(), trip.since)
            assertEquals(50_00L, book.goals().single().saved)
            assertEquals(3L, store.saveGoal(GoalRow(name = "New", target = 1_00)))
            // The pay of a payday is called what its category is. One recorded by hand keeps its note.
            assertEquals(listOf("", "Salary"), book.entries.map { it.note })
            assertEquals(true, book.settings.appLock)
            assertEquals(emptyMap<OwnName, String>(), book.settings.names)
            assertEquals(null, book.settings.setupStep)
        }
        database.close()
    }

    /** What the owner's phone holds before the update to round 9. */
    @Test
    fun version4KeepsItsBudgetsBillsAndEntries() {
        makeVersion(4) {
            it.execSQL("INSERT INTO accounts VALUES (1, 'CASH', 'Cash', 1, NULL, 0, 0, NULL)")
            it.execSQL("INSERT INTO accounts VALUES (2, 'EXPENSE', 'Food', 0, NULL, 0, 0, 'Food')")
            it.execSQL("INSERT INTO accounts VALUES (3, 'EXPENSE', 'Fun', 0, NULL, 0, 0, 'Fun')")
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount, note) " +
                    "VALUES (4, ${day.toEpochDay()}, 'expense', 1, 2, 8000, 'lunch')",
            )
            it.execSQL(
                "INSERT INTO settings (id, paySchedule, cushion, recordsSince, setupFinished, lastTransactionId, " +
                    "jokesMuted, appLock, hideAmounts) " +
                    "VALUES (1, 'monthly:15,31', 50000, ${day.toEpochDay() - 60}, 1, 4, 0, 0, 0)",
            )
            it.execSQL(
                "INSERT INTO planned (id, name, amount, firstDue, repeats, accountId, categoryId) " +
                    "VALUES (1, 'Rent', 800000, ${day.toEpochDay()}, 'monthly', 1, 2)",
            )
            it.execSQL("INSERT INTO budgets (categoryId, amount, eachPayday) VALUES (3, 100000, 1)")
            it.execSQL("INSERT INTO budgets (categoryId, amount, eachPayday) VALUES (2, 300000, 0)")
        }

        val database = GamachanDatabase.open(context)
        runBlocking(Dispatchers.IO) {
            val store = Store(database)
            val book = store.book.first()
            val kept = book.plans.budgets.map { Triple(it.categoryId, it.amount, it.eachPayday) }.toSet()
            assertEquals(setOf(Triple(2L, 3_000_00L, false), Triple(3L, 1_000_00L, true)), kept)
            assertEquals(listOf("", ""), book.plans.budgets.map { it.name })
            // What was spent before still counts in the budget of its category.
            val entry = book.entries.single()
            assertEquals("lunch" to null, entry.note to entry.budgetId)
            val rent = book.plans.planned.single()
            assertEquals(false to 0, rent.installment to rent.paidBefore)
            assertEquals(emptyList<Any>(), book.plans.billMoney)
            assertEquals(null, book.settings.usualPay)
            // And a second budget fits beside the first now.
            store.setBudget(3, 500_00, name = "Games")
            assertEquals(3, store.plans().budgets.size)
        }
        database.close()
    }

    /** What the owner's phone holds before the update to round 10. */
    @Test
    fun version6CallsNoneRandomUnlessThatNameIsTaken() {
        fun names(vararg rows: String): List<String> {
            context.deleteDatabase(GamachanDatabase.FILE)
            makeVersion(6) { db ->
                rows.forEachIndexed { index, row ->
                    db.execSQL("INSERT INTO accounts (id, kind, name, forSpending, neverFlexible, starter) VALUES (${index + 1}, $row)")
                }
            }
            val database = GamachanDatabase.open(context)
            return runBlocking(Dispatchers.IO) { Store(database).accounts().sortedBy { it.id }.map { it.name } }.also { database.close() }
        }
        assertEquals(listOf("Food", "Random"), names("'EXPENSE', 'Food', 0, 0, 'Food'", "'EXPENSE', 'None', 0, 0, 'Random'"))
        assertEquals(listOf("random", "None"), names("'EXPENSE', 'random', 0, 0, NULL", "'EXPENSE', 'None', 0, 0, 'Random'"))
    }

    @Test
    fun version5KeepsItsBillsAndWhatWasPaidAndSkipped() {
        makeVersion(5) {
            it.execSQL("INSERT INTO accounts (id, kind, name, forSpending, neverFlexible) VALUES (1, 'CASH', 'Cash', 1, 0)")
            it.execSQL("INSERT INTO accounts (id, kind, name, forSpending, neverFlexible) VALUES (2, 'EXPENSE', 'Bills', 0, 0)")
            it.execSQL(
                "INSERT INTO transactions (id, date, type, accountId, otherId, amount, note) " +
                    "VALUES (4, ${day.toEpochDay()}, 'expense', 1, 2, 800000, 'Rent')",
            )
            it.execSQL(
                "INSERT INTO settings (id, paySchedule, cushion, recordsSince, setupFinished, lastTransactionId, " +
                    "jokesMuted, appLock, hideAmounts) " +
                    "VALUES (1, 'monthly:15,31', 50000, ${day.toEpochDay() - 60}, 1, 4, 0, 0, 0)",
            )
            it.execSQL(
                "INSERT INTO planned (id, name, amount, firstDue, repeats, accountId, categoryId) " +
                    "VALUES (1, 'Rent', 800000, ${day.toEpochDay()}, 'monthly', 1, 2)",
            )
            it.execSQL("INSERT INTO settled (plannedId, due, transactionId) VALUES (1, ${day.toEpochDay()}, 4)")
            it.execSQL("INSERT INTO settled (plannedId, due, transactionId) VALUES (1, ${day.plusMonths(1).toEpochDay()}, NULL)")
        }

        val database = GamachanDatabase.open(context)
        runBlocking(Dispatchers.IO) {
            val store = Store(database)
            val book = store.book.first()
            assertEquals(listOf(4L, null), book.plans.settled.sortedBy { it.due }.map { it.transactionId })
            // One that was skipped stays skipped: it was never said to be paid.
            assertEquals(emptyList<Any>(), book.alreadyPaid())
            store.payAlready(1, day.plusMonths(2))
            assertEquals(listOf(8_000_00L), store.book.first().alreadyPaid().map { it.amount })
        }
        database.close()
    }
}
