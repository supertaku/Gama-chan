package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * One line of a transaction, in centavos.
 * Plus means owned or spent. Minus means owed or received.
 */
data class Posting(val account: Account, val amount: Long)

/** Something that happened with money. Each one knows its own postings, which add up to zero. */
sealed interface Event {
    fun postings(): List<Posting>

    /** Salary or other money received. */
    data class Income(val to: Account, val category: Account, val amount: Long) : Event {
        init {
            requireMoney(to)
            requireKind(category, AccountKind.INCOME)
            requirePositive(amount)
        }

        override fun postings() = move(from = category, to = to, amount = amount)
    }

    data class Expense(val from: Account, val category: Account, val amount: Long) : Event {
        init {
            requireMoney(from)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amount)
        }

        override fun postings() = move(from = from, to = category, amount = amount)
    }

    /** A transfer or cash-in. A fee is its own expense line, paid from the same account. */
    data class Transfer(
        val from: Account,
        val to: Account,
        val amount: Long,
        val fee: Long = 0,
        val feeCategory: Account = SystemAccounts.FEES,
    ) : Event {
        init {
            requireMoney(from)
            requireMoney(to)
            require(from != to) { "A transfer needs two different accounts" }
            requirePositive(amount)
            require(fee >= 0) { "A fee cannot be negative" }
            requireKind(feeCategory, AccountKind.EXPENSE)
        }

        override fun postings(): List<Posting> {
            if (fee == 0L) return move(from = from, to = to, amount = amount)
            return listOf(
                Posting(to, amount),
                Posting(feeCategory, fee),
                Posting(from, -Math.addExact(amount, fee)),
            )
        }
    }

    data class CardPurchase(val card: Account, val category: Account, val amount: Long) : Event {
        init {
            requireKind(card, AccountKind.CREDIT_CARD)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amount)
        }

        override fun postings() = move(from = card, to = category, amount = amount)
    }

    data class CardPayment(val from: Account, val card: Account, val amount: Long) : Event {
        init {
            requireMoney(from)
            requireKind(card, AccountKind.CREDIT_CARD)
            requirePositive(amount)
        }

        override fun postings() = move(from = from, to = card, amount = amount)
    }

    /** Card interest or a card fee. */
    data class CardCharge(val card: Account, val category: Account, val amount: Long) : Event {
        init {
            requireKind(card, AccountKind.CREDIT_CARD)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amount)
        }

        override fun postings() = move(from = card, to = category, amount = amount)
    }

    /**
     * A card debt paid in monthly shares. Budgets count one share a month, and a share is not taken
     * off safe to spend until it is due. The `recorded` dates below are the transaction's date.
     */
    sealed interface Installment : Event {
        val card: Account
        val category: Account

        /** What the shares add up to. */
        val total: Long
        val months: Int

        /**
         * The day it was cancelled or paid off, as the owner marked it. From that day none of it is left
         * for later. It is not before the transaction's date.
         */
        val endedOn: LocalDate?

        /** The month of the first share. */
        fun firstShareMonth(recorded: LocalDate): YearMonth

        /** The share the schedule puts in [month], ignoring an early end. Odd centavos go to the last month. */
        fun scheduledShare(month: YearMonth, recorded: LocalDate): Long {
            val index = firstShareMonth(recorded).until(month, ChronoUnit.MONTHS)
            val shares = sharesOf(total, months)
            return when {
                index < 0 || index >= months -> 0
                index < months - 1 -> shares.each
                else -> shares.last
            }
        }

        /** What budgets count in [month]. After an early end, its month takes every share from then on. */
        fun shareIn(month: YearMonth, recorded: LocalDate): Long {
            val end = YearMonth.from(endedOn ?: return scheduledShare(month, recorded))
            if (month < end) return scheduledShare(month, recorded)
            if (month > end) return 0
            val first = firstShareMonth(recorded)
            val counted = (0 until months)
                .map { first.plusMonths(it.toLong()) }
                .filter { it < end }
                .sumOf { scheduledShare(it, recorded) }
            return total - counted
        }
    }

    /**
     * The postings carry the full debt and full expense on the purchase date.
     * Budgets spread it over [months], starting at [firstMonth] (the purchase month if not given).
     */
    data class InstallmentPurchase(
        override val card: Account,
        override val category: Account,
        override val total: Long,
        override val months: Int,
        val firstMonth: YearMonth? = null,
        override val endedOn: LocalDate? = null,
    ) : Installment {
        init {
            requireKind(card, AccountKind.CREDIT_CARD)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(total)
            require(months > 0) { "An installment needs at least one month" }
        }

        override fun postings() = move(from = card, to = category, amount = total)

        override fun firstShareMonth(recorded: LocalDate): YearMonth = firstMonth ?: YearMonth.from(recorded)
    }

    /**
     * An installment that was already running when the app was set up. What is left is an opening debt on
     * the card, not new spending, so the card's own opening balance must leave it out. Budgets count the
     * months left, starting at [firstMonth].
     */
    data class RunningInstallment(
        override val card: Account,
        override val category: Account,
        val amountLeft: Long,
        val monthsLeft: Int,
        val firstMonth: YearMonth,
        override val endedOn: LocalDate? = null,
    ) : Installment {
        init {
            requireKind(card, AccountKind.CREDIT_CARD)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amountLeft)
            require(monthsLeft > 0) { "An installment needs at least one month" }
        }

        override val total: Long get() = amountLeft
        override val months: Int get() = monthsLeft

        override fun postings() = move(from = card, to = SystemAccounts.OPENING_BALANCE, amount = amountLeft)

        override fun firstShareMonth(recorded: LocalDate) = firstMonth
    }

    /** Money back from a shop, into a money account or off the card. It lowers the original category. */
    data class Refund(val to: Account, val category: Account, val amount: Long) : Event {
        init {
            require(to.kind.isMoney || to.kind == AccountKind.CREDIT_CARD) {
                "A refund goes to cash, bank, e-wallet or a credit card"
            }
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amount)
        }

        override fun postings() = move(from = category, to = to, amount = amount)
    }

    data class Borrow(val to: Account, val lender: Account, val amount: Long) : Event {
        init {
            requireMoney(to)
            requireKind(lender, AccountKind.I_OWE)
            requirePositive(amount)
        }

        override fun postings() = move(from = lender, to = to, amount = amount)
    }

    /** [principal] pays the loan down. [interest] is anything paid on top. [Ledger.repayment] splits a payment. */
    data class Repay(
        val from: Account,
        val lender: Account,
        val principal: Long,
        val interest: Long = 0,
        val interestCategory: Account = SystemAccounts.INTEREST,
    ) : Event {
        init {
            requireMoney(from)
            requireKind(lender, AccountKind.I_OWE)
            require(principal >= 0 && interest >= 0 && (principal > 0 || interest > 0)) {
                "A repayment needs a positive amount"
            }
            requireKind(interestCategory, AccountKind.EXPENSE)
        }

        override fun postings() = listOf(
            Posting(lender, principal),
            Posting(interestCategory, interest),
            Posting(from, -Math.addExact(principal, interest)),
        ).filter { it.amount != 0L }
    }

    data class Lend(val from: Account, val borrower: Account, val amount: Long) : Event {
        init {
            requireMoney(from)
            requireKind(borrower, AccountKind.OWES_ME)
            requirePositive(amount)
        }

        override fun postings() = move(from = from, to = borrower, amount = amount)
    }

    data class Collect(val to: Account, val borrower: Account, val amount: Long) : Event {
        init {
            requireMoney(to)
            requireKind(borrower, AccountKind.OWES_ME)
            requirePositive(amount)
        }

        override fun postings() = move(from = borrower, to = to, amount = amount)
    }

    data class GiveUpLoan(val borrower: Account, val category: Account, val amount: Long) : Event {
        init {
            requireKind(borrower, AccountKind.OWES_ME)
            requireKind(category, AccountKind.EXPENSE)
            requirePositive(amount)
        }

        override fun postings() = move(from = borrower, to = category, amount = amount)
    }

    /** I put it on my card, and they owe me. Not my spending. */
    data class CardPurchaseForSomeone(val card: Account, val borrower: Account, val amount: Long) : Event {
        init {
            requireKind(card, AccountKind.CREDIT_CARD)
            requireKind(borrower, AccountKind.OWES_ME)
            requirePositive(amount)
        }

        override fun postings() = move(from = card, to = borrower, amount = amount)
    }

    data class PaluwaganContribution(val from: Account, val paluwagan: Account, val amount: Long) : Event {
        init {
            requireMoney(from)
            requireKind(paluwagan, AccountKind.PALUWAGAN)
            requirePositive(amount)
        }

        override fun postings() = move(from = from, to = paluwagan, amount = amount)
    }

    data class PaluwaganPayout(val to: Account, val paluwagan: Account, val amount: Long) : Event {
        init {
            requireMoney(to)
            requireKind(paluwagan, AccountKind.PALUWAGAN)
            requirePositive(amount)
        }

        override fun postings() = move(from = paluwagan, to = to, amount = amount)
    }

    /**
     * A visible fix when the real balance differs from the recorded one. [change] is the effect on net worth:
     * minus is missing money ("untracked spending"), plus is extra ("correction", not income).
     * [Ledger.correction] works it out from the real balance.
     */
    data class BalanceCorrection(val account: Account, val change: Long) : Event {
        init {
            require(account.kind.countsInNetWorth) { "Only an owned or owed balance can be corrected" }
            require(change != 0L) { "There is nothing to correct" }
        }

        override fun postings() =
            if (change > 0) {
                move(from = SystemAccounts.CORRECTION, to = account, amount = change)
            } else {
                move(from = account, to = SystemAccounts.UNTRACKED_SPENDING, amount = Math.negateExact(change))
            }
    }

    /**
     * What an account already held when it was added. [amount] is what is in it, or what is owed on a
     * card or to a person. A minus paluwagan amount means I owe the group.
     */
    data class OpeningBalance(val account: Account, val amount: Long) : Event {
        init {
            require(account.kind.countsInNetWorth) { "Only an owned or owed account has an opening balance" }
            require(amount != 0L) { "An opening balance of zero needs no entry" }
        }

        override fun postings(): List<Posting> {
            val signed = if (account.kind.isDebt) Math.negateExact(amount) else amount
            return listOf(
                Posting(account, signed),
                Posting(SystemAccounts.OPENING_BALANCE, Math.negateExact(signed)),
            )
        }
    }
}

/** What a month of an installment comes to, and what the last one does. */
data class Shares(val each: Long, val last: Long)

/** [total] over [months], with the odd centavos in the last month. */
fun sharesOf(total: Long, months: Int): Shares {
    val each = total / months
    return Shares(each, total - each * (months - 1))
}

private fun move(from: Account, to: Account, amount: Long) = listOf(Posting(to, amount), Posting(from, -amount))

private fun requirePositive(amount: Long) = require(amount > 0) { "The amount must be more than zero" }

private fun requireKind(account: Account, kind: AccountKind) =
    require(account.kind == kind) { "Expected a $kind account, got ${account.kind}" }

private fun requireMoney(account: Account) =
    require(account.kind.isMoney) { "Expected cash, bank or e-wallet, got ${account.kind}" }
