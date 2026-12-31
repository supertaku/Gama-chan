package com.supertaku.gamachan

import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.budgets.BudgetDraft
import com.supertaku.gamachan.count.CountDraft
import com.supertaku.gamachan.data.Lowered
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.goals.GoalDraft
import com.supertaku.gamachan.goals.GoalMoneyDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PlannedDraft
import com.supertaku.gamachan.plan.SplitDraft
import com.supertaku.gamachan.settings.CategoryDraft
import com.supertaku.gamachan.setup.SetupDraft
import java.io.Serializable

/** Which way the entry form was opened. A new loan and a new installment ask only what they need. */
enum class Door { ENTRY, LOAN, INSTALLMENT }

/** What is open on top of the tabs. It is kept through a rotation, with what was typed. */
sealed interface Form : Serializable {
    /** What closing it goes back to: the form it was opened from, or null for the tabs. */
    val under: Form? get() = null

    /**
     * [start] is the form as it was opened, so that closing knows whether anything was changed. [photoFailed]
     * is when it was opened because a picture of a receipt could not be read, which it says. [confirms] is the
     * bill or payday the owner picked for it.
     */
    data class Entry(
        val draft: EntryDraft,
        val start: EntryDraft = draft,
        val photoFailed: Boolean = false,
        val door: Door = Door.ENTRY,
        val confirms: Confirms? = null,
    ) : Form

    /**
     * The confirm card for what was typed in the log bar, or for a usual entry. [open] is the card whose
     * fields are showing, and [start] the cards as they were opened when nothing was typed for them.
     */
    data class Confirm(
        val cards: List<LogCard>,
        val open: Int? = null,
        val start: List<LogCard> = emptyList(),
    ) : Form

    /** An entry the form cannot change yet: it can be looked at and deleted. */
    data class View(val id: Long) : Form

    data class Account(val details: AccountDetails) : Form

    /** Paying one date of a planned item. [due] is as days since 1970-01-01. */
    data class Bill(val plannedId: Long, val due: Long, val draft: EntryDraft, val start: EntryDraft = draft) : Form

    /** Recording that the money of the payday on [scheduled] arrived. */
    data class Sweldo(val scheduled: Long, val draft: EntryDraft, val start: EntryDraft = draft) : Form

    /** Splitting the pay just recorded. [ids] are the entries saved with it, for Undo once this is done. */
    data class Split(
        val draft: SplitDraft,
        val ids: List<Long>,
        val start: SplitDraft = draft,
        /** Balance corrections lowered with the entries, for Undo too. */
        val lowered: List<Lowered> = emptyList(),
    ) : Form

    /** A new planned item, or one being changed. */
    data class Planned(val draft: PlannedDraft, val start: PlannedDraft = draft) : Form

    /** A date of irregular pay being added, or a payday being moved. */
    data class PayDate(val draft: PayDateDraft, val start: PayDateDraft = draft) : Form

    /** The monthly budget of a category, new or being changed. */
    data class Budget(val draft: BudgetDraft, val start: BudgetDraft = draft) : Form

    /** A goal, new or being changed. */
    data class Goal(val draft: GoalDraft, val start: GoalDraft = draft) : Form

    /** Money being set aside for a goal, taken back or moved. */
    data class GoalMoney(val draft: GoalMoneyDraft, val start: GoalMoneyDraft = draft) : Form

    /** Another name for the person on a loan with this id. */
    data class Person(val id: Long, val name: String, val start: String = name) : Form

    /** Spending and money in for a month, such as "2027-01". */
    data class Statistics(val month: String) : Form

    /** The guess of the money for spending in the days ahead. */
    data object Ahead : Form

    /** Cash being counted, or balances being typed again after days away. */
    data class Count(val draft: CountDraft, val start: CountDraft = draft) : Form

    data object Settings : Form

    data class PaySetting(val draft: SetupDraft, val start: SetupDraft = draft) : Form {
        override val under: Form get() = Settings
    }

    data class Cushion(val amount: String, val start: String = amount) : Form {
        override val under: Form get() = Settings
    }

    data object Categories : Form {
        override val under: Form get() = Settings
    }

    /** A category, new or being changed. */
    data class Category(val draft: CategoryDraft, val start: CategoryDraft = draft) : Form {
        override val under: Form get() = Categories
    }
}
