package com.supertaku.gamachan.settings

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.CategoryUse
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addPayDate
import com.supertaku.gamachan.data.categoryUse
import com.supertaku.gamachan.data.changeCategory
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.hideCategory
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.renamePerson
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.log.guessCategory
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.newPlanned
import com.supertaku.gamachan.plan.upcoming
import com.supertaku.gamachan.setup.PayChoice
import com.supertaku.gamachan.setup.PayDraft
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Categories, the names of people, payday and the cushion, changed after setup. */
@RunWith(RobolectricTestRunner::class)
class SettingsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next payday is Friday the 15th. */
    private val today = LocalDate.of(2027, 1, 7)

    private fun open(schedule: PaySchedule) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true)),
            schedule,
            today,
        )
    }

    @Before
    fun setUp() = open(PaySchedule.DEFAULT)

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun account(name: String) = row(name).let { Account(it.id, it.kind) }

    private fun rename(from: String, to: String) = store.changeCategory(row(from).id, to, row(from).neverFlexible)

    private fun refused(action: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { action() }.message

    private fun typed(line: String) = store.snapshot().let { readLog(line, it.accounts, it.entries, today) }
        .cards.single().draft

    private fun usual(note: String) =
        guessCategory(EntryType.EXPENSE, note, EntryDraft(date = 0).categoryChoices(store.accounts()), emptyList())

    @Test
    fun aRenamedCategoryKeepsItsEntriesItsLookAndTheWordsForIt() {
        val food = account("Food")
        val entry = store.add(today, Event.Expense(account("Cash"), food, 80_00), today = today)

        rename("Food", "  Meals ")

        assertEquals("Meals", store.accounts().first { it.id == food.id }.name)
        assertEquals(entry, store.entry(entry.id).transaction)
        assertEquals(CategoryLook.FOOD, row("Meals").look)
        assertEquals(food.id, usual("kape"))
        assertEquals(food.id, typed("80 Cash meals").categoryId)
    }

    @Test
    fun billsFamilyAndSalaryAreStillKnownByAnotherName() {
        rename("Bills", "Utilities")
        rename("Family", "Parents")
        rename("Salary", "Wages")
        store.savePlanned(
            PlannedRow(
                name = "Padala",
                amount = 2_000_00,
                firstDue = date(1, 10).toEpochDay(),
                repeats = Repeat.MONTHLY.code,
                accountId = row("Cash").id,
                categoryId = row("Parents").id,
            ),
        )

        val book = store.snapshot()
        val parts = book.ledger.safeToSpendParts(book.budget(today), today)!!
        assertEquals(0L to 2_000_00L, parts.bills to parts.family)
        assertEquals(row("Utilities").id, newPlanned(book.accounts, today).categoryId)
        assertEquals(row("Wages").id, typed("+ 15000 salary Cash").categoryId)
    }

    @Test
    fun aCategoryNeedsANameOfItsOwn() {
        assertEquals("Another category has that name.", refused { rename("Food", " transport") })
        assertEquals("Another category has that name.", refused { CategoryDraft(name = "salary").save(store) })
        assertEquals("Give the category a name.", refused { CategoryDraft(name = " ").save(store) })
        store.hideCategory(row("Fun").id, hidden = true)
        assertEquals(
            "A hidden category has that name. Show that one again, or use another name.",
            refused { CategoryDraft(name = "fun").save(store) },
        )

        // Its own name in other letters is no clash.
        rename("Food", "FOOD")
        assertEquals("FOOD", store.accounts().first().name)
    }

    @Test
    fun aNewCategoryIsOfferedAndOnlySpendingCanBeFixed() {
        CategoryDraft(name = "Pets", fixed = true).save(store)
        CategoryDraft(name = "Allowance", income = true, fixed = true).save(store)

        assertEquals(true, row("Pets").neverFlexible)
        assertEquals(CategoryLook.OTHER, row("Pets").look)
        assertEquals(AccountKind.INCOME to false, row("Allowance").let { it.kind to it.neverFlexible })
        assertEquals("Pets", EntryDraft(date = 0).categoryChoices(store.accounts()).last().name)
        assertEquals(row("Pets").toCategoryDraft(), CategoryDraft(row("Pets").id, "Pets", income = false, fixed = true))
    }

    @Test
    fun aHiddenCategoryIsNotOfferedButOldEntriesKeepIt() {
        val leisure = account("Fun")
        val entry = store.add(today, Event.Expense(account("Cash"), leisure, 80_00), today = today)

        store.hideCategory(leisure.id, hidden = true)

        val accounts = store.accounts()
        assertEquals(false, EntryDraft(date = 0).categoryChoices(accounts).any { it.id == leisure.id })
        // An old entry opened again still has it to keep.
        val old = EntryDraft(date = 0, categoryId = leisure.id)
        assertEquals(true, old.categoryChoices(accounts).any { it.id == leisure.id })
        assertEquals(entry, store.entry(entry.id).transaction)
        assertNull(usual("netflix"))
        assertNull(typed("fun 80 Cash").categoryId)

        store.hideCategory(leisure.id, hidden = false)
        assertEquals(leisure.id, usual("netflix"))
    }

    @Test
    fun theLastCategoryOfItsKindCannotBeHidden() {
        assertEquals(
            "Keep at least one category showing.",
            refused { store.hideCategory(row("Salary").id, hidden = true) },
        )
        CategoryDraft(name = "Side jobs", income = true).save(store)
        store.hideCategory(row("Salary").id, hidden = true)
        assertEquals(true, row("Salary").hidden)
    }

    @Test
    fun aPersonIsRenamedOnBothSidesOfTheirLoans() {
        val cash = account("Cash")
        val lender = store.person(AccountKind.I_OWE, "Ben")
        val borrower = store.person(AccountKind.OWES_ME, "ben")
        store.add(today, Event.Borrow(cash, lender, 500_00), today = today)
        store.add(today, Event.Lend(cash, borrower, 200_00), today = today)

        store.renamePerson(lender.id, " Benjie ")

        assertEquals(listOf("Benjie", "Benjie"), store.accounts().filter { it.kind.isLoan }.map { it.name })
        assertEquals(-500_00L, store.ledger().balance(lender))
        assertEquals(200_00L, store.ledger().balance(borrower))
    }

    @Test
    fun aPersonCannotTakeTheNameOfAnAccountOrOfSomeoneElse() {
        val cash = account("Cash")
        val ben = store.person(AccountKind.I_OWE, "Ben")
        val ana = store.person(AccountKind.I_OWE, "Ana")
        // Nobody sees this one: nothing was ever recorded with them.
        store.person(AccountKind.I_OWE, "Carlo")
        store.add(today, Event.Borrow(cash, ben, 500_00), today = today)
        store.add(today, Event.Borrow(cash, ana, 100_00), today = today)

        assertEquals("Type a name.", refused { store.renamePerson(ben.id, " ") })
        assertEquals(
            "An account already has that name. Give the person another one.",
            refused { store.renamePerson(ben.id, "cash") },
        )
        assertEquals("Someone on your loans already has that name.", refused { store.renamePerson(ben.id, "ana") })

        store.renamePerson(ben.id, "Carlo")
        assertEquals("Carlo", store.accounts().first { it.id == ben.id }.name)
        // The name leads to the one with the loan, not to the leftover.
        assertEquals(ben, store.person(AccountKind.I_OWE, "carlo"))
    }

    @Test
    fun anotherPaydayCountsFromTheDayItIsChanged() {
        PayDraft(pay = PayChoice.WEEKLY, weekday = DayOfWeek.MONDAY, payInto = account("Cash").id).savePayday(store, date(1, 20))

        assertEquals(PaySchedule.Weekly(DayOfWeek.MONDAY), store.settings().paySchedule)
        assertEquals(date(1, 25), store.snapshot().upcoming(date(1, 20)).payday?.date)
        // Mondays from before the change were never paydays, so nobody asks about them.
        assertEquals(emptyList<Any>(), store.snapshot().latePaydays(date(1, 20)))
        assertEquals(listOf(date(1, 25)), store.snapshot().latePaydays(date(1, 26)).map { it.date })
    }

    @Test
    fun aPaydaySavedAsItWasChangesNothing() {
        store.snapshot().toPayDraft().savePayday(store, date(1, 20))

        assertNull(store.settings().scheduleSince)
        assertEquals(listOf(date(1, 15)), store.snapshot().latePaydays(date(1, 20)).map { it.date })
        assertEquals(
            "Tap at least one payday.",
            refused { PayDraft(pay = PayChoice.MONTHLY, monthDays = emptySet()).savePayday(store, today) },
        )
    }

    @Test
    fun irregularPayKeepsTheDatesItHas() {
        database.close()
        open(PaySchedule.Irregular(emptySet()))
        store.addPayDate(date(1, 20))

        store.snapshot().toPayDraft().savePayday(store, today)

        assertEquals(PaySchedule.Irregular(setOf(date(1, 20))), store.settings().paySchedule)
    }

    @Test
    fun theFormShowsThePaydayThatIsSaved() {
        assertEquals(setOf(15, 31), store.snapshot().toPayDraft().monthDays)
        val weekly = PaySchedule.Weekly(DayOfWeek.FRIDAY)
        for (schedule in listOf(PaySchedule.DEFAULT, PaySchedule.Monthly(setOf(7)), weekly)) {
            assertEquals(schedule, store.settings().copy(paySchedule = schedule).toPayDraft().paySchedule())
        }
    }

    @Test
    fun theCushionIsChangedAndABlankOneIsNone() {
        fun cushion() = store.snapshot().let { it.ledger.safeToSpendParts(it.budget(today), today)?.cushion }

        saveCushion("1,000", store)
        assertEquals(1_000_00L, cushion())
        assertEquals("Type the amount like 1,250.50.", refused { saveCushion("abc", store) })
        saveCushion("", store)
        assertEquals(0L, cushion())
        assertEquals("", cushionText(0))
    }

    @Test
    fun aCategoryKnowsWhatUsesIt() {
        val food = account("Food")
        store.add(today, Event.Expense(account("Cash"), food, 80_00), today = today)
        store.setBudget(food.id, 1_000_00)

        assertEquals(CategoryUse(entries = 1, bills = 0, budget = true), store.snapshot().useOf(row("Food")))
        assertEquals(store.categoryUse(food.id), store.snapshot().useOf(row("Food")))
        assertEquals(CategoryUse(entries = 0, bills = 0, budget = false), store.snapshot().useOf(row("Fun")))
    }

    @Test
    fun daysOfTheMonthAreSaidAsPeopleSayThem() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "30th"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 30).map(::ordinal),
        )
    }

    @Test
    fun onlyXiaomiPhonesGetTheAdviceAboutAutostart() {
        listOf("Xiaomi", "Redmi", "POCO").forEach { assertEquals(it, true, stopsReminders(it)) }
        listOf("Google", "samsung", "").forEach { assertEquals(it, false, stopsReminders(it)) }
    }

    @Test
    fun theUsualPayIsSavedAndABlankOneIsNone() {
        fun save(typed: String) = store.snapshot().toPayDraft().copy(usualPay = typed).savePayday(store, today)

        save("20,000")
        assertEquals(20_000_00L, store.settings().usualPay)
        assertEquals("20,000", store.snapshot().toPayDraft().usualPay)
        assertEquals("Type the amount like 1,250.50, or leave it empty.", refused { save("abc") })
        save("")
        assertNull(store.settings().usualPay)
    }
}
