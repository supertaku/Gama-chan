package com.supertaku.gamachan.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.mascot.MascotSize

// The rows of the database, one class for each table.

/** An account or a category. Its kind never changes: saved events depend on it. */
@Entity(tableName = "accounts")
data class AccountRow(
    /** SQLite hands out 1 and up and never reuses one. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: AccountKind,
    val name: String,
    /** Counted in safe to spend. Only cash, bank and e-wallet can be. */
    val forSpending: Boolean = false,
    /** The day of the month a card or pay later is due, if the owner gave one. */
    val dueDay: Int? = null,
    /** A category that is never flexible spending, such as bills. */
    val neverFlexible: Boolean = false,
    /**
     * No longer offered for anything new: a category the owner hid, or an account the owner closed. Its entries
     * stay and keep its name.
     */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
    /**
     * Which of the starting categories this is, such as "Food". It stays when the owner renames the
     * category, so ask [isStarter] and never look for one by its name. One that took over the records of a
     * deleted category stands in for that one too: "Food|Transport".
     */
    val starter: String? = null,
) {
    /** One of the starting categories, or one the owner gave the same name. */
    fun isStarter(name: String): Boolean =
        (starter ?: this.name).split('|').any { it.trim().equals(name, ignoreCase = true) }
}

/**
 * One transaction. It holds the event, never the postings: the engine works those out. Which columns an
 * event uses is in EventColumns.kt. The id comes from the engine, not from SQLite.
 *
 * The account columns have no foreign keys, because the app's own accounts (fees, interest and so on)
 * have ids below zero and no rows.
 */
@Entity(tableName = "transactions")
data class TransactionRow(
    @PrimaryKey val id: Long,
    /** Days since 1970-01-01. */
    val date: Long,
    val type: String,
    val accountId: Long,
    val otherId: Long? = null,
    val amount: Long,
    /** A transfer fee or repayment interest. */
    val extra: Long? = null,
    val extraCategoryId: Long? = null,
    val months: Int? = null,
    /** Year and month, such as 2026-12. */
    val firstMonth: String? = null,
    /** Days since 1970-01-01. */
    val endedOn: Long? = null,
    /** What it was, such as "coffee". Kept by the app only; the engine does not see it. */
    val note: String? = null,
    /**
     * The [BudgetRow] the owner said it counts in, or [NO_BUDGET]. Null when that was never asked. Kept by the app
     * only, as the note is. `budgetOf` in Budgets.kt says what it comes to.
     */
    val budgetId: Long? = null,
    /** For a transfer that was saved with pay, the entry of that pay. It is taken back with it. */
    val paidWith: Long? = null,
)

/**
 * Spending that is in no other budget, as the budget of an entry. No budget has this id. The one called None, which sets
 * a limit to it, has this in place of a category.
 */
const val NO_BUDGET = 0L

/** The one row of settings. */
@Entity(tableName = "settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    /** Written by [PayScheduleText]. */
    val paySchedule: String = PayScheduleText.DEFAULT,
    val cushion: Long = 500_00,
    /** The day records started, as days since 1970-01-01. */
    val recordsSince: Long? = null,
    val setupFinished: Boolean = false,
    /** The highest transaction id ever given out, so a deleted one is not used again. */
    val lastTransactionId: Long = 0,
    /** The day the pay schedule was last changed, as days since 1970-01-01. Null if it never was. */
    val scheduleSince: Long? = null,
    /** Gama-chan's size. Null until he first changes: he starts out normal. */
    val mascotSize: MascotSize? = null,
    /** The day he last changed size, as days since 1970-01-01. */
    val mascotSizedOn: Long? = null,
    /** The day safe to spend was first seen below zero, as days since 1970-01-01. Null while it is not. */
    val shortSince: Long? = null,
    /** Gama-chan makes no jokes. */
    @ColumnInfo(defaultValue = "0") val jokesMuted: Boolean = false,
    /** The day cash was last counted or the offer turned down, as days since 1970-01-01. */
    val coinsAskedOn: Long? = null,
    /** The day balances were last typed again, or that offer skipped, as days since 1970-01-01. */
    val gapAnsweredOn: Long? = null,
    /** The day the last good backup was made, as days since 1970-01-01. Null before the first. */
    val lastBackupOn: Long? = null,
    /** The app asks for a fingerprint or the phone's screen lock before it shows anything. */
    @ColumnInfo(defaultValue = "0") val appLock: Boolean = false,
    /** Every amount of the records is covered up. */
    @ColumnInfo(defaultValue = "0") val hideAmounts: Boolean = false,
    /** The owner's own names for what the app adds by itself. Null for the usual one. See [OwnName]. */
    val feesName: String? = null,
    val interestName: String? = null,
    val untrackedName: String? = null,
    /** The step of setting up the owner stopped at. Null once it is done, and for anyone from before it. */
    val setupStep: Int? = null,
    /** What a payday normally brings. Null until the owner says so. It is only ever an expectation. */
    val usualPay: Long? = null,
    /** The account pay goes into. Null until the owner says so. */
    val payAccountId: Long? = null,
)

/**
 * A bill, family support, loan repayment or other payment the owner expects, once or again and again. It
 * has no postings: confirming one payment saves an ordinary transaction, listed in [SettledRow].
 */
@Entity(tableName = "planned")
data class PlannedRow(
    /** SQLite hands out 1 and up and never reuses one, so old [SettledRow]s cannot attach to a new item. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Long,
    /** The first due date, as days since 1970-01-01. The others are counted from it. */
    val firstDue: Long,
    /** One of [REPEAT_CODES]. */
    val repeats: String,
    /** Where it is paid from: cash, bank, e-wallet or, for a bill, a card. */
    val accountId: Long,
    /** The expense category of a bill. Null for a card payment. */
    val categoryId: Long? = null,
    /** The card being paid, for a card payment. Null for a bill. */
    val cardId: Long? = null,
    /** The person being paid back, for a loan repayment. Null for anything else. */
    val lenderId: Long? = null,
    /** How much of [amount] is interest, for a loan repayment. */
    val interest: Long? = null,
    /** How many payments are to be made from [firstDue] on, for one that stops by itself. Null when it goes on. */
    val payments: Int? = null,
    /** Something bought and paid off bit by bit, straight to the store or person that sold it. */
    @ColumnInfo(defaultValue = "0") val installment: Boolean = false,
    /** How many payments of an [installment] were made before it was put in the app. */
    @ColumnInfo(defaultValue = "0") val paidBefore: Int = 0,
    /** The bill is another amount each time, as for electricity. [amount] is then only about what it comes to. */
    @ColumnInfo(defaultValue = "0") val estimated: Boolean = false,
    /** The due date whose bill came, by the date it is settled by, and what it says. Null while there is none. */
    val actualDue: Long? = null,
    val actualAmount: Long? = null,
)

/**
 * Money set aside in [accountId] for one due date of a bill, before it is paid. It only says which money is
 * spoken for: what really moved is always an ordinary entry. Once that date is paid or skipped it holds nothing.
 */
@Entity(tableName = "bill_money")
data class BillMoneyRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plannedId: Long,
    /** The date it is settled by, as in [SettledRow.due]. */
    val due: Long,
    val accountId: Long,
    val amount: Long,
    /** The day it was set aside, as days since 1970-01-01. */
    val date: Long,
    /** The pay it came from, or the transfer that moved it. Removing that entry removes this too. */
    val transactionId: Long? = null,
)

/**
 * One due date of a planned item that is dealt with: paid by an entry, already paid, or skipped. For an item that repeats
 * every payday, [due] is the schedule's own date, which stays when that payday is moved.
 */
@Entity(tableName = "settled", primaryKeys = ["plannedId", "due"])
data class SettledRow(
    val plannedId: Long,
    /** Days since 1970-01-01. */
    val due: Long,
    /** The entry that paid it. Null when the owner skipped this one, or with [paidAmount]. */
    val transactionId: Long? = null,
    /**
     * What was due, when the owner says it is already paid: before the app was used, or by someone else. No money
     * left an account for it. Null when it was skipped or paid by an entry.
     */
    val paidAmount: Long? = null,
)

/** A payday the owner moved, or whose money the owner confirmed, or both. */
@Entity(tableName = "paydays")
data class PaydayRow(
    /** The schedule's own date, as days since 1970-01-01. It names the payday. */
    @PrimaryKey val scheduled: Long,
    /** Where the owner moved it, as days since 1970-01-01. */
    val changedTo: Long? = null,
    /** The entry that recorded the money. */
    val transactionId: Long? = null,
)

/** How much the owner means to spend on something in a category each month, or each payday. */
@Entity(tableName = "budgets")
data class BudgetRow(
    /** SQLite hands out 1 and up and never reuses one, so an entry cannot end up in a newer budget. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    /** What it is for, such as "Dates" in Fun. Empty for the category itself. */
    val name: String = "",
    val amount: Long,
    /** From one payday to the day before the next, instead of a month. */
    @ColumnInfo(defaultValue = "0") val eachPayday: Boolean = false,
    /** For a budget of some days only, its first and last one, as days since 1970-01-01. After them it is gone. */
    val startsOn: Long? = null,
    val endsOn: Long? = null,
)

/** Something the owner saves for. What is set aside for it is worked out from its [GoalMoveRow]s. */
@Entity(tableName = "goals")
data class GoalRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** How much is needed, or zero for savings without an end. */
    val target: Long,
    /** What to set aside each payday. Never there together with [wantedBy]. */
    val perPayday: Long? = null,
    /** When it is wanted, as days since 1970-01-01. The amount for each payday is worked out from it. */
    val wantedBy: Long? = null,
    /**
     * The day it starts, as days since 1970-01-01. Paydays the schedule puts on this day or later count for the
     * plan, and before it nothing is asked for.
     */
    val since: Long = 0,
    /** The day the owner finished it, as days since 1970-01-01. From then on it holds no money back. */
    val finishedOn: Long? = null,
    /** Where its money is kept. Null for the account pay goes into, as it was before the owner could say. */
    val accountId: Long? = null,
)

/**
 * Money of a goal set aside in [toId], taken back from [fromId], or with both, now kept in another account.
 * It only says which money is spoken for: what really moved is always an ordinary entry.
 */
@Entity(tableName = "goal_moves")
data class GoalMoveRow(
    /** SQLite hands out 1 and up and never reuses one, so [GoalPaydayRow.moveId] stays true. */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    /** Days since 1970-01-01. */
    val date: Long,
    val amount: Long,
    val fromId: Long? = null,
    val toId: Long? = null,
    /** The pay it came from, or the transfer that moved it. Removing that entry removes this too. */
    val transactionId: Long? = null,
)

/** A payday whose share of a goal is dealt with: set aside, or passed over. */
@Entity(tableName = "goal_paydays", primaryKeys = ["goalId", "scheduled"])
data class GoalPaydayRow(
    val goalId: Long,
    /** The schedule's own date, as days since 1970-01-01. */
    val scheduled: Long,
    /** What set it aside. Null when it was passed over, or with [transactionId]. */
    val moveId: Long? = null,
    /** The pay it was dealt with on. Removing that entry removes this too. */
    val transactionId: Long? = null,
)
