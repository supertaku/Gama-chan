package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import java.time.LocalDate

/** A Wednesday. */
internal val TODAY: LocalDate = LocalDate.of(2026, 12, 30)

internal val CASH = AccountRow(1, AccountKind.CASH, "Cash")
internal val BDO = AccountRow(2, AccountKind.BANK, "BDO")
internal val GCASH = AccountRow(3, AccountKind.EWALLET, "GCash")
internal val VISA = AccountRow(4, AccountKind.CREDIT_CARD, "Visa")
internal val MARIBANK = AccountRow(5, AccountKind.BANK, "MariBank")
internal val MARIBANK_CREDIT = AccountRow(6, AccountKind.CREDIT_CARD, "MariBank Credit")
internal val FOOD = AccountRow(10, AccountKind.EXPENSE, "Food")
internal val TRANSPORT = AccountRow(11, AccountKind.EXPENSE, "Transport")
internal val BILLS = AccountRow(12, AccountKind.EXPENSE, "Bills")
internal val SHOPPING = AccountRow(13, AccountKind.EXPENSE, "Shopping")
internal val SALARY = AccountRow(20, AccountKind.INCOME, "Salary")

internal val ACCOUNTS =
    listOf(CASH, BDO, GCASH, VISA, MARIBANK, MARIBANK_CREDIT, FOOD, TRANSPORT, BILLS, SHOPPING, SALARY)
