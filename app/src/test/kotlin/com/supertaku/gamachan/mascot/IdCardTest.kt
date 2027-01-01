package com.supertaku.gamachan.mascot

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.TestApp
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.ui.amountsHidden
import java.time.LocalDate
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** His ID, opened from Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class IdCardTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val test by lazy { TestApp(compose) }

    private val today = LocalDate.now()

    @After
    fun show() {
        amountsHidden = false
    }

    @Test
    fun theIdShowsWhatWasDoneAndHidesItsMoney() {
        test.setUp(since = today.minusDays(9))
        fun account(name: String) = test.book().accounts.first { it.name == name }.let { Account(it.id, it.kind) }
        val cash = account("Cash")
        val bills = account("Bills")
        val salary = account("Salary")
        test.read {
            val store = test.app.store
            store.add(today, Event.Income(cash, salary, 12_345_00))
            val water = store.savePlanned(
                PlannedRow(
                    name = "Water",
                    amount = 300_00,
                    firstDue = today.toEpochDay(),
                    repeats = Repeat.MONTHLY.code,
                    accountId = cash.id,
                    categoryId = bills.id,
                ),
            )
            store.confirmPlanned(water, today, today, Event.Expense(cash, bills, 300_00), "")
        }

        test.press("settings")
        test.press("settings_id")
        test.waitFor("screen_Id")
        test.field("id_money_in").assertTextContains("₱12,345")
        test.field("id_bills").assertTextContains("1")
        test.field("id_entries").assertTextContains("2")
        test.field("id_since").assertTextContains("10 days together")
        test.press("close")
        test.waitFor("settings_id")
        test.press("close")

        // The eye on Home covers this amount too.
        test.press("hide_amounts")
        test.press("settings")
        test.press("settings_id")
        test.field("id_money_in").assertTextContains("₱•••")
    }
}
