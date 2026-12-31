package com.supertaku.gamachan.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.accounts.canDelete
import com.supertaku.gamachan.accounts.changeIn
import com.supertaku.gamachan.accounts.entriesOf
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.newEntry
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.plan.newPlanned
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Closing an account and deleting a category never lose an entry or a peso. */
@RunWith(RobolectricTestRunner::class)
class ClosingTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store
    private val today = LocalDate.of(2027, 1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 5_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 3_000_00, forSpending = true),
                NewAccount("SPayLater", AccountKind.PAY_LATER, 0, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
    }

    @After
    fun close() = database.close()

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun account(name: String) = row(name).let { Account(it.id, it.kind) }

    private fun refused(action: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { action() }.message

    private fun bill(from: String, category: String = "Bills") = store.savePlanned(
        PlannedRow(
            name = "Internet",
            amount = 1_000_00,
            firstDue = today.toEpochDay(),
            repeats = "monthly",
            accountId = row(from).id,
            categoryId = row(category).id,
        ),
    )

    @Test
    fun closingAnAccountMovesItsMoneyBillsAndGoals() {
        val bdo = account("BDO")
        bill("BDO")
        val goal = store.saveGoal(GoalRow(name = "Trip", target = 9_000_00), today)
        store.setAside(goal, bdo.id, 500_00, today)
        store.add(today, Event.Expense(bdo, account("Food"), 100_00), today = today)
        val before = store.ledger().netWorth()

        assertEquals("Choose where what is left in it goes.", refused { store.closeAccount(bdo.id, null, today) })
        store.closeAccount(bdo.id, row("Cash").id, today)

        val book = store.snapshot()
        assertEquals(true, row("BDO").hidden)
        assertEquals(0L, store.ledger().balance(bdo))
        assertEquals(7_900_00L, store.ledger().balance(account("Cash")))
        assertEquals(before, store.ledger().netWorth())
        assertEquals(row("Cash").id, book.plans.planned.single().accountId)
        assertEquals(mapOf(row("Cash").id to 500_00L), book.goals().single().held)
        // It is no longer offered, but for an entry it is already on.
        val draft = EntryDraft(date = today.toEpochDay())
        assertEquals(listOf("Cash", "SPayLater"), draft.accountChoices(book.accounts).map { it.name })
        assertEquals(
            listOf("Cash", "BDO", "SPayLater"),
            draft.copy(accountId = bdo.id).accountChoices(book.accounts).map { it.name },
        )

        store.reopenAccount(bdo.id)
        assertEquals(false, row("BDO").hidden)
    }

    @Test
    fun aCardStillOwedOnCannotBeClosed() {
        val later = account("SPayLater")
        store.add(today, Event.InstallmentPurchase(later, account("Shopping"), 3_000_00, 3), today = today)

        assertEquals("₱3,000 is still owed on it. Pay that first.", refused { store.closeAccount(later.id, null, today) })
        store.add(today, Event.CardPayment(account("Cash"), later, 3_000_00), today = today)
        store.closeAccount(later.id, null, today)

        assertEquals(true, row("SPayLater").hidden)
    }

    @Test
    fun oneAccountWithMoneyHasToStay() {
        store.deleteAccount(row("BDO").id)

        val message = "Keep at least one account. Add another one first."
        assertEquals(message, refused { store.closeAccount(row("Cash").id, null, today) })
        assertEquals(message, refused { store.deleteAccount(row("Cash").id) })
    }

    @Test
    fun onlyAnAccountWithoutEntriesIsDeleted() {
        val bdo = account("BDO")
        assertEquals(true, store.snapshot().canDelete(row("BDO")))
        store.deleteAccount(bdo.id)
        assertEquals(null, store.accounts().find { it.name == "BDO" })
        // What it started with is gone too.
        assertEquals(5_000_00L, store.ledger().netWorth())

        store.add(today, Event.Expense(account("Cash"), account("Food"), 1_00), today = today)
        assertEquals("This account has entries. Close it instead.", refused { store.deleteAccount(row("Cash").id) })
    }

    @Test
    fun theEntriesOfADeletedCategoryGoWhereTheOwnerSays() {
        val cash = account("Cash")
        val fun1 = store.add(today, Event.Expense(cash, account("Fun"), 200_00), today = today)
        store.add(today, Event.Transfer(cash, account("BDO"), 100_00, 15_00, account("Fun")), today = today)
        bill("Cash", category = "Fun")
        store.setBudget(row("Fun").id, 1_000_00)
        store.setBudget(row("Food").id, 2_000_00)
        assertEquals(CategoryUse(entries = 2, bills = 1, budget = true), store.categoryUse(row("Fun").id))
        assertEquals("Choose where its entries go.", refused { store.deleteCategory(row("Fun").id, null) })

        store.deleteCategory(row("Fun").id, MoveTo.Other(row("Food").id))

        assertEquals(null, store.accounts().find { it.name == "Fun" })
        assertEquals(Event.Expense(cash, account("Food"), 200_00), store.entry(fun1.id).transaction.event)
        assertEquals(215_00L, store.ledger().balance(account("Food")))
        assertEquals(row("Food").id, store.plans().planned.single().categoryId)
        // Its budget is gone and the other one is as it was.
        assertEquals(listOf(row("Food").id to 2_000_00L), store.plans().budgets.map { it.categoryId to it.amount })
        // "Sine" and other words for Fun now find Food.
        assertEquals(listOf(true, true), listOf("Fun", "Food").map { row("Food").isStarter(it) })
    }

    @Test
    fun randomIsMadeWhenItIsFirstNeededAndUsedAgain() {
        val cash = account("Cash")
        store.add(today, Event.Expense(cash, account("Fun"), 200_00), today = today)
        store.add(today, Event.Expense(cash, account("Home"), 50_00), today = today)
        store.add(today, Event.Income(cash, account("Salary"), 900_00), today = today)
        store.addCategory(AccountKind.INCOME, "Side job", fixed = false)

        store.deleteCategory(row("Fun").id, MoveTo.Random)
        store.changeCategory(row("Random").id, "Whatever", fixed = false)
        store.deleteCategory(row("Home").id, MoveTo.Random)
        assertEquals(250_00L, store.ledger().balance(account("Whatever")))

        // Income has one of its own, which the app now takes for salary.
        store.deleteCategory(row("Salary").id, MoveTo.Random)
        assertEquals(true, row("Random income").isStarter("Salary"))
        // Nothing was recorded with this one, so it needs no other place.
        store.deleteCategory(row("Side job").id, null)
    }

    @Test
    fun theLastCategoryOfAKindStays() {
        assertEquals("Keep at least one category showing.", refused { store.deleteCategory(row("Salary").id, null) })
    }

    @Test
    fun familyIsNotHandedOnWithItsEntries() {
        store.add(today, Event.Expense(account("Cash"), account("Family"), 200_00), today = today)
        store.deleteCategory(row("Family").id, MoveTo.Other(row("Food").id))

        assertEquals(false, row("Food").isStarter("Family"))
    }

    @Test
    fun whatTheAppAddsCanBeRenamed() {
        store.rename(OwnName.FEES, " Bank fees ")
        assertEquals(mapOf(OwnName.FEES to "Bank fees"), store.settings().names)
        assertEquals(SystemAccounts.FEES.id, OwnName.FEES.accountId)
        assertEquals("Another category has that name.", refused { store.rename(OwnName.INTEREST, "bank fees") })
        assertEquals("Another category has that name.", refused { store.rename(OwnName.INTEREST, "Food") })

        store.rename(OwnName.FEES, "")
        assertEquals(emptyMap<OwnName, String>(), store.settings().names)
    }

    @Test
    fun thePageOfAnAccountHasOnlyItsOwnEntriesOfToday() {
        store.add(today.minusDays(1), Event.Expense(account("Cash"), account("Food"), 90_00), today = today)
        val food = store.add(today, Event.Expense(account("Cash"), account("Food"), 165_00), today = today)
        val moved = store.add(today, Event.Transfer(account("BDO"), account("Cash"), 500_00), today = today)

        val book = store.snapshot()
        assertEquals(listOf(moved.id, food.id), book.entriesOf(row("Cash"), today).map { it.transaction.id })
        assertEquals(listOf(moved.id), book.entriesOf(row("BDO"), today).map { it.transaction.id })
        assertEquals(500_00L, book.entriesOf(row("Cash"), today).first().changeIn(row("Cash")))
    }

    @Test
    fun aNewFormStartsWithTheAccountUsedLast() {
        // Nothing to go by yet, and more than one to pick from.
        assertEquals(null, store.snapshot().newEntry(today).accountId)
        store.add(today, Event.Expense(account("BDO"), account("Food"), 80_00), today = today)
        store.add(today, Event.Income(account("Cash"), account("Salary"), 80_00), today = today)
        assertEquals(row("BDO").id, store.snapshot().newEntry(today).accountId)
        assertEquals(row("BDO").id, store.snapshot().newPlanned(today).accountId)

        // A bill goes by the bill before it.
        bill("Cash")
        assertEquals(row("Cash").id, store.snapshot().newPlanned(today).accountId)
    }
}
