package com.supertaku.gamachan.engine

/**
 * The kinds of ledger account. Some hold money that is owned or owed.
 * The others only record why that money changed.
 */
enum class AccountKind {
    CASH,
    BANK,
    EWALLET,
    CREDIT_CARD,

    /** Shopping paid off later without a card, such as SPayLater, GGives or Home Credit. It works as a card does. */
    PAY_LATER,

    /** A person who owes me. */
    OWES_ME,

    /** A person I owe. */
    I_OWE,
    INCOME,
    EXPENSE,
    CORRECTION,
    OPENING_BALANCE;

    /** Cash, bank or e-wallet. */
    val isMoney: Boolean get() = this == CASH || this == BANK || this == EWALLET

    /** Credit card or pay later: what is bought with it is owed until its due day. */
    val isCard: Boolean get() = this == CREDIT_CARD || this == PAY_LATER

    /** A person on one side of a loan. */
    val isLoan: Boolean get() = this == OWES_ME || this == I_OWE

    /** Normally holds what I owe, not what I have. */
    val isDebt: Boolean get() = isCard || this == I_OWE

    val countsInNetWorth: Boolean
        get() = this != INCOME && this != EXPENSE && this != CORRECTION && this != OPENING_BALANCE
}

data class Account(val id: Long, val kind: AccountKind)

/** Accounts the app always has. Their ids are below zero, so accounts the owner adds (1 and up) never collide. */
object SystemAccounts {
    val OPENING_BALANCE = Account(-1, AccountKind.OPENING_BALANCE)
    val CORRECTION = Account(-2, AccountKind.CORRECTION)
    val UNTRACKED_SPENDING = Account(-3, AccountKind.EXPENSE)
    val FEES = Account(-4, AccountKind.EXPENSE)
    val INTEREST = Account(-5, AccountKind.EXPENSE)
}
