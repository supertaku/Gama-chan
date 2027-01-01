package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.AccountKind
import java.time.LocalDate

// What the store saves: everything at once, for a backup.

/** Every record and setting, read in one go, for a backup or an export. */
fun Store.contents(): Contents = database.runInTransaction<Contents> {
    database.openHelper.writableDatabase.readContents()
}

/**
 * Replaces every record and setting with [contents], as restoring a backup does, or nothing. What is
 * written is read back the way the app reads it, and any problem with it throws and leaves everything as
 * it was. [backedUpOn] becomes the day of the last backup. A backup can turn the app lock on, never off.
 */
fun Store.replaceAll(contents: Contents, backedUpOn: LocalDate? = null) {
    database.runInTransaction {
        val locked = dao.settings()?.appLock == true
        database.openHelper.writableDatabase.writeContents(contents)
        check(database.openHelper.writableDatabase.readContents() == contents) { "Not written as it was read" }
        requireSensible(contents)
        if (locked) dao.save(row().copy(appLock = true))
        if (backedUpOn != null) dao.save(row().copy(lastBackupOn = backedUpOn.toEpochDay()))
    }
}

// The rules that saving keeps, asked of a whole database that came from a file.
private fun Store.requireSensible(contents: Contents) {
    require(contents.tables.getValue("settings").size == 1 && dao.settings()?.setupFinished == true) {
        "The settings are not there"
    }
    // Reads every account, entry, plan and setting: a kind, type or date that is unknown fails here.
    val book = readBook()
    book.ledger.requireAllLoansHold()
    book.ledger.netWorth()
    requireGoalsHold()
    val accounts = savedAccounts()
    book.plans.planned.forEach {
        require(it.repeats in REPEAT_CODES) { "A plan repeats in an unknown way" }
        require(it.payments == null || it.payments > 0) { "A plan without a payment" }
        require(it.paidBefore >= 0) { "Fewer than no payments made" }
        it.event(accounts)
    }
    require(book.plans.settled.all { it.paidAmount == null || it.paidAmount > 0 && it.transactionId == null }) {
        "A bill paid in two ways"
    }
    val bills = book.plans.planned.map { it.id }.toSet()
    book.plans.billMoney.forEach { money ->
        require(money.plannedId in bills && money.amount > 0) { "Money set aside for no bill" }
        require(accounts[money.accountId]?.kind?.isMoney == true) { "Bill money in no account" }
    }
    val goals = book.plans.goals.map { it.id }.toSet()
    book.plans.goalMoves.forEach { move ->
        require(move.goalId in goals && move.amount > 0) { "Goal money without a goal" }
        val places = listOfNotNull(move.fromId, move.toId)
        require(places.isNotEmpty() && places.all { accounts[it]?.kind?.isMoney == true }) {
            "Goal money in no account"
        }
    }
    require(book.plans.goals.all { it.perPayday == null || it.wantedBy == null }) { "A goal with two plans" }
    require(book.plans.goalPaydays.all { it.goalId in goals }) { "A payday without a goal" }
    book.plans.budgets.forEach {
        require(it.categoryId == NO_BUDGET || accounts[it.categoryId]?.kind == AccountKind.EXPENSE) { "A budget without a category" }
        require((it.startsOn == null) == (it.endsOn == null)) { "A budget with half of its days" }
    }
}
