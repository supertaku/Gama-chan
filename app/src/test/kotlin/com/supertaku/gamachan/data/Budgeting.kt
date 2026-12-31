package com.supertaku.gamachan.data

/** A new budget, by default one for the whole category and for a month. */
fun Store.setBudget(categoryId: Long, amount: Long, eachPayday: Boolean = false, name: String = ""): Long =
    saveBudget(BudgetRow(categoryId = categoryId, name = name, amount = amount, eachPayday = eachPayday)).id
