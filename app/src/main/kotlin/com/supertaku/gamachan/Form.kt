package com.supertaku.gamachan

import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.budgets.BudgetDraft
import com.supertaku.gamachan.count.CashCount
import com.supertaku.gamachan.count.CountDraft
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.goals.GoalDraft
import com.supertaku.gamachan.goals.GoalMoneyDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.Typed
import com.supertaku.gamachan.plan.BillMoneyDraft
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PayWay
import com.supertaku.gamachan.plan.PlannedDraft
import com.supertaku.gamachan.plan.Route
import com.supertaku.gamachan.plan.SpendingMove
import com.supertaku.gamachan.settings.CategoryDraft
import com.supertaku.gamachan.setup.PayDraft
import java.io.Serializable

/** Which way the entry form was opened. A new loan, a new installment and a transfer from an account ask only what they need. */
enum class Door { ENTRY, LOAN, INSTALLMENT, TRANSFER }

/** What is open on top of the tabs. It is kept through a rotation, with what was typed. */
sealed interface Form : Serializable {
    /** What closing it goes back to: the form it was opened from, or null for the tabs. */
    val under: Form? get() = null

    /** It slides up over the tabs, which stay in view behind it. */
    val sheet: Boolean get() = false

    /**
     * [start] is the form as it was opened, so that closing knows whether anything was changed. [confirms]
     * is the bill or payday the owner picked for it.
     */
    data class Entry(
        val draft: EntryDraft,
        val start: EntryDraft = draft,
        val door: Door = Door.ENTRY,
        val confirms: Confirms? = null,
        /** For a new installment: how it is paid. */
        val way: PayWay? = null,
    ) : Form

    /**
     * The confirm card for what was typed in the log bar, or for a usual entry. [open] is the card whose
     * fields are showing, and [start] the cards as they were opened when nothing was typed for them.
     */
    data class Confirm(
        val cards: List<LogCard>,
        val open: Int? = null,
        val start: List<LogCard> = emptyList(),
        /** Typed in the widget's bar or for a receipt, so the log bar of the app is left as it is. */
        val elsewhere: Boolean = false,
    ) : Form {
        override val sheet: Boolean get() = true
    }

    /** What is on a receipt whose picture could not be read, typed by hand: a box for each entry. */
    data class Typing(val boxes: List<Typed> = listOf(Typed())) : Form

    /** An entry the form cannot change yet: it can be looked at and deleted. */
    data class View(val id: Long) : Form

    /** With [under] it was opened from a form that needs the account, which then has it picked. */
    data class Account(
        val details: AccountDetails,
        val start: AccountDetails = details,
        override val under: Entry? = null,
    ) : Form

    /** One account with everything recorded with it. What is opened from it goes back to it. */
    data class AccountPage(val id: Long) : Form

    /**
     * Money going to a bill, a card or a person, or coming from one. [bill] is the planned payment it settles, and
     * [due] the day that one is due, as days since 1970-01-01. A card shown by itself has a [due] and no [bill].
     */
    data class Money(
        val draft: EntryDraft,
        val bill: Confirms.Bill? = null,
        val due: Long? = null,
        val start: EntryDraft = draft,
    ) : Form {
        override val sheet: Boolean get() = true
    }

    /**
     * Recording that the money of the payday on [scheduled] arrived, with what of it is set aside for each goal in
     * [goals], by goal id, and for each bill in [bills], as typed, and what moves on for spending.
     */
    data class Sweldo(
        val scheduled: Long,
        val draft: EntryDraft,
        val goals: Map<Long, String> = emptyMap(),
        val bills: Map<BillDue, String> = emptyMap(),
        val move: SpendingMove = SpendingMove(),
        /** What is left of the last pay and goes to Savings, as typed. */
        val unused: String = "",
        /** The transfers the owner has not made yet. */
        val notYet: Set<Route> = emptySet(),
        val start: EntryDraft = draft,
        val startGoals: Map<Long, String> = goals,
        val startBills: Map<BillDue, String> = bills,
        val startUnused: String = unused,
    ) : Form {
        override val sheet: Boolean get() = true
    }

    /** Money being set aside for a bill that is not paid yet. */
    data class BillMoney(val draft: BillMoneyDraft, val start: BillMoneyDraft = draft) : Form {
        override val sheet: Boolean get() = true
    }

    /** A bill that was paid or a payday that arrived, by its entry: it can be said that it did not. */
    data class Paid(val entryId: Long) : Form {
        override val sheet: Boolean get() = true
    }

    /** A due date that was marked as already paid: it can be said that it was not. */
    data class AlreadyPaid(val bill: BillDue) : Form {
        override val sheet: Boolean get() = true
    }

    /** One goal, person or installment at a glance. An installment goes by the id of its entry. */
    data class Record(val of: Of, val id: Long) : Form {
        enum class Of { GOAL, PERSON, INSTALLMENT }

        override val sheet: Boolean get() = true
    }

    /** A new planned item, or one being changed. [way] is how a new installment is paid. */
    data class Planned(val draft: PlannedDraft, val start: PlannedDraft = draft, val way: PayWay? = null) : Form

    /** A date of irregular pay being added, or a payday being moved. With [under] it was opened from a goal. */
    data class PayDate(
        val draft: PayDateDraft,
        val start: PayDateDraft = draft,
        override val under: Goal? = null,
    ) : Form

    /** The budget of a category, new or being changed. */
    data class Budget(val draft: BudgetDraft, val start: BudgetDraft = draft) : Form

    /** A goal, new or being changed. */
    data class Goal(val draft: GoalDraft, val start: GoalDraft = draft) : Form

    /** Money being set aside for a goal, or taken back. */
    data class GoalMoney(val draft: GoalMoneyDraft, val start: GoalMoneyDraft = draft) : Form {
        override val sheet: Boolean get() = true
    }

    /** The person on a loan with this id being changed. */
    data class Person(val id: Long, val name: String, val start: String = name) : Form

    /** Spending and money in for a month, such as "2027-01". */
    data class Statistics(val month: String) : Form

    /** The guess of the money for spending in the days ahead. */
    data object Ahead : Form

    /** Balances being typed again. With [only] it is a single one, from the page of its account. */
    data class Count(val draft: CountDraft, val only: Boolean = false, val start: CountDraft = draft) : Form {
        override val sheet: Boolean get() = only
    }

    /**
     * [spent] is more than is [safe] to spend. What is really in the accounts it comes out of is typed in [counts], and
     * saved together with what was typed in [under].
     */
    data class Overspending(
        override val under: Form,
        val spent: Long,
        val safe: Long,
        val counts: List<CashCount>,
    ) : Form {
        override val sheet: Boolean get() = true
    }

    data object Settings : Form

    /**
     * When pay is expected. It opens from the settings, with [fromPlan] from the payday in the calendar, or from a
     * [goal] that cannot be planned without one.
     */
    data class PaySetting(
        val draft: PayDraft,
        val fromPlan: Boolean = false,
        val start: PayDraft = draft,
        val goal: Goal? = null,
    ) : Form {
        override val under: Form? get() = goal ?: Settings.takeUnless { fromPlan }
    }

    data class Cushion(val amount: String, val start: String = amount) : Form {
        override val under: Form get() = Settings
    }

    data object Sounds : Form {
        override val under: Form get() = Settings
    }

    /** Gama-chan's ID card. */
    data object MascotId : Form {
        override val under: Form get() = Settings
    }

    /** How to set up and use the app, step by step. */
    data class Guide(
        /** Whether it goes back to the settings. From Home it goes back there. */
        val fromSettings: Boolean,
    ) : Form {
        override val under: Form? get() = Settings.takeIf { fromSettings }
    }

    /** The picture of how the app handles the owner's money. */
    data object MoneyMap : Form {
        override val under: Form get() = Settings
    }

    data object Categories : Form {
        override val under: Form get() = Settings
    }

    /** A category, new or being changed. */
    data class Category(val draft: CategoryDraft, val start: CategoryDraft = draft) : Form {
        override val under: Form get() = Categories
    }

    /** Another name for what the app adds by itself. Its usual [start] is not saved as one. */
    data class OwnNaming(val own: OwnName, val name: String, val start: String = name) : Form {
        override val under: Form get() = Categories
    }
}
