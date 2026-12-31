package com.supertaku.gamachan.files

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.BACKUP_TABLES
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.Contents
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.SettingsRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.data.changePayday
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.contents
import com.supertaku.gamachan.data.deletePlanned
import com.supertaku.gamachan.data.finishGoal
import com.supertaku.gamachan.data.hideCategory
import com.supertaku.gamachan.data.payAlready
import com.supertaku.gamachan.data.replaceAll
import com.supertaku.gamachan.data.saveBudget
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setAppLock
import com.supertaku.gamachan.data.setAside
import com.supertaku.gamachan.data.setAsideForBill
import com.supertaku.gamachan.data.setBillAmount
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.data.takeFromGoal
import com.supertaku.gamachan.data.tieToGoal
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.plan.alreadyPaid
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A backup of every kind of record comes back exactly, and nothing that is wrong touches what is there. */
@RunWith(RobolectricTestRunner::class)
class BackupRoundTripTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 30)
    private val made = LocalDateTime.of(2026, 12, 30, 14, 5)

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    @Before
    fun setUp() {
        database = memory()
        store = Store(database)
    }

    @After
    fun tearDown() = database.close()

    private fun memory() = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    /** At least one of everything, with every column that can be empty filled in somewhere. */
    private fun fill() {
        val cash = store.addAccount(AccountKind.CASH, "Cash", forSpending = true)
        val bank = store.addAccount(AccountKind.BANK, "Bank")
        val wallet = store.addAccount(AccountKind.EWALLET, "Wallet", forSpending = true)
        val card = store.addAccount(AccountKind.CREDIT_CARD, "Card", dueDay = 5)
        val ana = store.addAccount(AccountKind.OWES_ME, "Ana")
        val ben = store.addAccount(AccountKind.I_OWE, "Ben")
        val salary = store.addAccount(AccountKind.INCOME, "Salary", starter = "Salary")
        val food = store.addAccount(AccountKind.EXPENSE, "Food", starter = "Food")
        val old = store.addAccount(AccountKind.EXPENSE, "Old", neverFlexible = true)
        store.hideCategory(old.id, true)
        val january = YearMonth.of(2027, 1)

        val events = listOf(
            Event.OpeningBalance(bank, 50_000_00),
            Event.OpeningBalance(cash, 5_000_00),
            Event.OpeningBalance(ben, 100_00),
            Event.OpeningBalance(card, 100_00),
            Event.Income(bank, salary, 10_000_00),
            Event.Expense(cash, food, 1),
            Event.Transfer(bank, cash, 100_00, fee = 15_00),
            Event.Transfer(bank, wallet, 100_00, fee = 0, feeCategory = food),
            Event.CardPurchase(card, food, 100_00),
            Event.CardPayment(bank, card, 100_00),
            Event.CardCharge(card, SystemAccounts.FEES, 100_00),
            Event.InstallmentPurchase(card, food, 1_000_01, 3),
            Event.InstallmentPurchase(card, food, 1_000_00, 3, january, endedOn = today.plusDays(10)),
            Event.RunningInstallment(card, food, 500_00, 2, january, endedOn = today),
            Event.Refund(card, food, 10_00),
            Event.Borrow(cash, ben, 500_00),
            Event.Repay(cash, ben, principal = 100_00, interest = 5_00, interestCategory = food),
            Event.Lend(cash, ana, 300_00),
            Event.Collect(cash, ana, 100_00),
            Event.GiveUpLoan(ana, food, 50_00),
            Event.CardPurchaseForSomeone(card, ana, 40_00),
            Event.BalanceCorrection(cash, -20_00),
        )
        events.forEach { store.add(today, it, note = "a note, with \"quotes\" and ñ", today = today) }

        val bill = store.savePlanned(planned("Internet", cash, categoryId = food.id))
        store.savePlanned(planned("Card", bank, cardId = card.id))
        store.savePlanned(planned("Repay Ben", cash, lenderId = ben.id, interest = 5_00))
        store.confirmPlanned(bill, today, today, Event.Expense(cash, food, 100_00), "", today = today)
        store.skipPlanned(bill, today.plusMonths(1))
        store.payAlready(bill, today.plusMonths(3))
        // The highest id ever given out is above the highest there is.
        store.deletePlanned(store.savePlanned(planned("Gone", cash, categoryId = food.id)))

        store.changePayday(today.plusDays(15), today.plusDays(16))
        val budget = store.setBudget(food.id, 3_000_00, eachPayday = true)
        store.add(today, Event.Expense(cash, food, 2), today = today, budgetId = budget)
        store.setAsideForBill(BillDue(bill, today.plusMonths(2).toEpochDay()), bank.id, 40_00, from = cash.id, today = today)
        val power = store.savePlanned(planned("Electricity", cash, categoryId = food.id).copy(estimated = true))
        store.setBillAmount(BillDue(power, today.toEpochDay()), 123_00)
        store.saveBudget(
            BudgetRow(
                categoryId = food.id,
                name = "Trip food",
                amount = 500_00,
                startsOn = today.toEpochDay(),
                endsOn = today.plusDays(3).toEpochDay(),
            ),
            today,
        )
        store.savePlanned(planned("Course", cash, categoryId = food.id).copy(payments = 12))

        val goal = store.saveGoal(GoalRow(name = "Trip", target = 5_000_00, perPayday = 500_00), today)
        val fiesta = store.saveGoal(
            GoalRow(name = "Fiesta", target = 5_000_00, wantedBy = today.plusMonths(6).toEpochDay(), accountId = cash.id),
            today,
        )
        // The payday of tomorrow, whose pay is in already.
        store.confirmPayday(today.plusDays(1), today, Event.Income(bank, salary, 20_000_00), "", today, mapOf(goal to 300_00L, fiesta to 50_00L))
        store.tieToGoal(store.add(today, Event.Transfer(bank, cash, 100_00), today = today).id, goal)
        store.takeFromGoal(goal, cash.id, 10_00, today)
        val late = store.saveGoal(GoalRow(name = "Late", target = 0, perPayday = 1_00), today)
        // Its payday comes a week later and is dealt with by hand.
        store.setAside(late, cash.id, 1_00, today.plusDays(40))
        store.finishGoal(store.saveGoal(GoalRow(name = "Done", target = 1_00)), today)

        database.dao().save(
            SettingsRow(
                paySchedule = "weekly:5",
                cushion = 700_00,
                recordsSince = today.minusDays(40).toEpochDay(),
                setupFinished = true,
                lastTransactionId = database.dao().settings()!!.lastTransactionId + 3,
                scheduleSince = today.minusDays(5).toEpochDay(),
                mascotSize = MascotSize.entries.last(),
                mascotSizedOn = today.minusDays(1).toEpochDay(),
                shortSince = today.minusDays(2).toEpochDay(),
                jokesMuted = true,
                coinsAskedOn = today.minusDays(3).toEpochDay(),
                gapAnsweredOn = today.minusDays(4).toEpochDay(),
                lastBackupOn = today.minusDays(9).toEpochDay(),
                appLock = true,
                hideAmounts = true,
                feesName = "Bank fees",
                interestName = "Tubo",
                untrackedName = "Nawala",
                setupStep = 3,
                usualPay = 20_000_00,
                payAccountId = 1,
            ),
        )
    }

    private fun planned(
        name: String,
        from: Account,
        categoryId: Long? = null,
        cardId: Long? = null,
        lenderId: Long? = null,
        interest: Long? = null,
    ) = PlannedRow(
        name = name,
        amount = 100_00,
        firstDue = today.toEpochDay(),
        repeats = "monthly",
        accountId = from.id,
        categoryId = categoryId,
        cardId = cardId,
        lenderId = lenderId,
        interest = interest,
    )

    private fun backupFile() =
        BackupFile.seal(Backup(made, store.contents()).toBytes(), "correct horse".toCharArray(), rounds = 1_000)

    private fun open(file: ByteArray) = openBackup(context, file, "correct horse".toCharArray())

    @Test
    fun theTestDataFillsEveryColumnOfEveryTable() {
        fill()
        val contents = store.contents()
        for (table in BACKUP_TABLES) {
            val rows = contents.tables.getValue(table.name)
            for (column in table.columns) {
                assertEquals("${table.name}.${column.name} is never filled", true, rows.any { it[column.name] != null })
            }
        }
    }

    @Test
    fun everyKindOfRecordComesBackExactly() {
        fill()
        val before = store.contents()
        val accounts = store.accounts()
        val entries = store.snapshot().entries
        val plans = store.plans()
        val settings = store.settings()

        val backup = open(backupFile())
        assertEquals(made, backup.made)
        assertEquals(entries.size, backup.contents.entries)

        // Onto another phone, where setup was never done.
        val other = memory()
        val restored = Store(other)
        restored.replaceAll(backup.contents)

        assertEquals(before, restored.contents())
        assertEquals(accounts, restored.accounts())
        assertEquals(entries, restored.snapshot().entries)
        assertEquals(plans, restored.plans())
        assertEquals(settings, restored.settings())
        other.close()
    }

    @Test
    fun restoringReplacesEverythingAndNeverReusesAnId() {
        fill()
        val backup = open(backupFile())
        val before = store.contents()
        // Life goes on after the backup.
        val cash = Account(1, AccountKind.CASH)
        val food = Account(8, AccountKind.EXPENSE)
        repeat(3) { store.add(today, Event.Expense(cash, food, 1_00), today = today) }
        store.addAccount(AccountKind.BANK, "New")

        store.replaceAll(backup.contents, backedUpOn = backup.made.toLocalDate())

        assertEquals(made.toLocalDate(), store.settings().lastBackupOn)
        assertEquals(before.tables - "settings", store.contents().tables - "settings")
        // One plan was removed before the backup, and its id stays used up.
        val next = store.savePlanned(planned("Water", cash, categoryId = food.id))
        assertEquals(before.counters.getValue("planned") + 1, next)
    }

    @Test
    fun aBackupCanTurnTheAppLockOnButNeverOff() {
        fill()
        store.setAppLock(false)
        val unlocked = store.contents()
        store.setAppLock(true)
        val locked = store.contents()

        store.replaceAll(unlocked)
        assertEquals(true, store.settings().appLock)
        store.setAppLock(false)
        store.replaceAll(locked)
        assertEquals(true, store.settings().appLock)
    }

    @Test
    fun recordsThatDoNotAddUpChangeNothing() {
        fill()
        val good = store.contents()

        fun Contents.change(table: String, edit: (List<Map<String, Any?>>) -> List<Map<String, Any?>>) =
            copy(tables = tables + (table to edit(tables.getValue(table))))

        fun first(table: String, type: String, column: String, value: Any?) = good.change(table) { rows ->
            val at = rows.indexOfFirst { type.isEmpty() || it["type"] == type }
            rows.mapIndexed { index, row -> if (index == at) row + (column to value) else row }
        }

        val bad = mapOf(
            "an unknown kind of entry" to first("transactions", "", "type", "gift"),
            "an account that is not there" to first("transactions", "expense", "accountId", 999L),
            "a fee that is missing" to first("transactions", "transfer", "extra", null),
            "a loan paid past zero" to first("transactions", "repay", "amount", 90_000_00L),
            "an id that was never given out" to first("transactions", "", "id", 100_000L),
            "an unknown kind of account" to first("accounts", "", "kind", "SHOE"),
            "an unreadable payday" to first("settings", "", "paySchedule", "sometimes:1"),
            "setup never finished" to first("settings", "", "setupFinished", 0L),
            "no settings" to good.change("settings") { emptyList() },
            "a plan from nowhere" to first("planned", "", "accountId", 999L),
            "a budget for no category" to first("budgets", "", "categoryId", 999L),
            "goal money without a goal" to first("goal_moves", "", "goalId", 999L),
            "two rows with one id" to good.change("accounts") { it + it.first() },
        )
        for ((what, contents) in bad) {
            assertThrows(what, BackupException::class.java) { checkContents(context, contents) }
            assertThrows(what, RuntimeException::class.java) { store.replaceAll(contents) }
            assertEquals(what, good, store.contents())
        }
    }

    @Test
    fun aFileWithSomethingMissingOrAddedIsRefused() {
        fill()
        val json = Backup(made, store.contents()).toJson().toString()

        fun problem(edit: JSONObject.() -> Unit): BackupProblem {
            val changed = JSONObject(json).apply(edit).toString().toByteArray()
            return assertThrows(BackupException::class.java) { readBackupBytes(changed) }.problem
        }

        fun JSONObject.tables() = getJSONObject("tables")
        fun JSONObject.row(table: String) = tables().getJSONArray(table).getJSONObject(0)

        assertEquals(BackupProblem.NEWER, problem { put("database", GamachanDatabase.VERSION + 1) })
        assertEquals(BackupProblem.DAMAGED, problem { tables().remove("budgets") })
        assertEquals(BackupProblem.DAMAGED, problem { tables().put("extra", org.json.JSONArray()) })
        assertEquals(BackupProblem.DAMAGED, problem { row("accounts").remove("starter") })
        assertEquals(BackupProblem.DAMAGED, problem { row("accounts").put("colour", "red") })
        assertEquals(BackupProblem.DAMAGED, problem { row("accounts").put("id", "1") })
        assertEquals(BackupProblem.DAMAGED, problem { row("accounts").put("id", 1.5) })
        assertEquals(BackupProblem.DAMAGED, problem { row("accounts").put("name", JSONObject.NULL) })
        assertEquals(BackupProblem.DAMAGED, problem { put("entries", 1) })
        assertEquals(BackupProblem.DAMAGED, problem { remove("counters") })
    }

    @Test
    fun scheduleOfEveryKindSurvives() {
        fill()
        for (schedule in listOf(PaySchedule.DEFAULT, PaySchedule.Irregular(setOf(today)))) {
            store.changeSchedule(schedule, today)
            val other = memory()
            Store(other).replaceAll(open(backupFile()).contents)
            assertEquals(schedule, Store(other).settings().paySchedule)
            other.close()
        }
        store.setBudget(8, 1_00, name = "Snacks")
        assertEquals(8L to 1_00L, store.plans().budgets.last().let { it.categoryId to it.amount })
    }

    @Test
    fun aBackupOfRound9HasNoDueDateThatIsAlreadyPaid() {
        fill()
        val json = Backup(made, store.contents()).toJson()
        json.put("database", 5)
        val settled = json.getJSONObject("tables").getJSONArray("settled")
        repeat(settled.length()) { settled.getJSONObject(it).remove("paidAmount") }

        val backup = readBackupBytes(json.toString().toByteArray())
        checkContents(context, backup.contents)
        store.replaceAll(backup.contents)
        assertEquals(emptyList<Any>(), store.snapshot().alreadyPaid())
        assertEquals(settled.length(), store.plans().settled.size)
    }

    @Test
    fun aBackupFromTheVersionBeforeIsBroughtUpToDate() {
        fill()
        val json = Backup(made, store.contents()).toJson()
        json.put("database", 3)
        val tables = json.getJSONObject("tables")
        fun each(table: String, change: JSONObject.() -> Unit) =
            tables.getJSONArray(table).let { rows -> repeat(rows.length()) { rows.getJSONObject(it).change() } }
        tables.remove("goal_paydays")
        tables.put("splits", org.json.JSONArray())
        each("settings") { listOf("feesName", "interestName", "untrackedName", "setupStep").forEach { remove(it) } }
        tables.remove("bill_money")
        each("settings") { listOf("usualPay", "payAccountId").forEach { remove(it) } }
        each("transactions") { listOf("budgetId", "paidWith").forEach { remove(it) } }
        each("settled") { remove("paidAmount") }
        each("planned") { listOf("payments", "installment", "paidBefore", "estimated", "actualDue", "actualAmount").forEach { remove(it) } }
        // There was one to a category, for the month.
        tables.getJSONArray("budgets").let { while (it.length() > 1) it.remove(1) }
        each("budgets") { listOf("id", "name", "eachPayday", "startsOn", "endsOn").forEach { remove(it) } }
        each("goals") {
            put("plannedAmount", get("perPayday"))
            put("plannedDate", if (isNull("perPayday")) JSONObject.NULL else today.toEpochDay())
            put("plannedAfter", 0)
            listOf("perPayday", "wantedBy", "since", "accountId").forEach { remove(it) }
        }

        val backup = readBackupBytes(json.toString().toByteArray())
        checkContents(context, backup.contents)
        store.replaceAll(backup.contents)

        val trip = store.plans().goals.first { it.name == "Trip" }
        assertEquals(500_00L, trip.perPayday)
        assertEquals(null, trip.wantedBy)
        assertEquals(false, store.plans().budgets.single().eachPayday)
        assertEquals(emptyMap<OwnName, String>(), store.settings().names)
    }
}
