package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.mascot.remembered
import java.time.LocalDate

// What the store saves: settings, counting, setting up, and what Gama-chan remembers.

fun Store.setAppLock(on: Boolean) {
    database.runInTransaction { dao.save(row().copy(appLock = on)) }
}

fun Store.setSetupStep(step: Int?) {
    database.runInTransaction { dao.save(row().copy(setupStep = step)) }
}

fun Store.hideAmounts(hidden: Boolean) {
    database.runInTransaction { dao.save(row().copy(hideAmounts = hidden)) }
}

/** Notes that a good backup was made [on] this day. Only for a file that is fully written. */
fun Store.backedUp(on: LocalDate) {
    database.runInTransaction { dao.save(row().copy(lastBackupOn = on.toEpochDay())) }
}

/**
 * Makes each account in [real], by id, match what was counted or typed: a balance correction where it
 * differs, and none where it does not. What is owed is typed for a card. [afterGap] is true when balances
 * are typed again after days away, and false for a count of cash. All of it is saved, or none.
 */
fun Store.count(real: Map<Long, Long>, today: LocalDate = LocalDate.now(), afterGap: Boolean = false): List<Undoable> =
    database.runInTransaction<List<Undoable>> {
        val before = row()
        val accounts = savedAccounts()
        val changes = real.mapNotNull { (id, amount) ->
            val account = requireNotNull(accounts[id]) { "That account is not saved" }
            require(amount >= 0) { "A balance cannot be below zero." }
            val correction = load().correction(account, amount, today) ?: return@mapNotNull null
            Change(add(today, correction, today = today).id)
        }
        val cashCounted = real.keys.any { accounts[it]?.kind == AccountKind.CASH }
        // Read again: each entry added above moved the last id on.
        val row = row()
        dao.save(
            row.copy(
                coinsAskedOn = if (cashCounted) today.toEpochDay() else row.coinsAskedOn,
                gapAnsweredOn = if (afterGap) today.toEpochDay() else row.gapAnsweredOn,
            ),
        )
        changes + Marked(before.coinsAskedOn, before.gapAnsweredOn, coins = cashCounted && !afterGap)
    }

/** Turns down counting cash until another week has passed. */
fun Store.countAsked(today: LocalDate = LocalDate.now()) {
    database.runInTransaction { dao.save(row().copy(coinsAskedOn = today.toEpochDay())) }
}

/** Turns down typing balances again, and with it counting cash for a week. */
fun Store.skipGap(today: LocalDate = LocalDate.now()) {
    database.runInTransaction {
        dao.save(row().copy(coinsAskedOn = today.toEpochDay(), gapAnsweredOn = today.toEpochDay()))
    }
}

/** What to always keep out of safe to spend. Zero for nothing. */
fun Store.changeCushion(amount: Long) {
    database.runInTransaction {
        require(amount >= 0) { "The cushion cannot be below zero." }
        dao.save(row().copy(cushion = amount))
    }
}

/** What a payday normally brings, or null for not known. */
fun Store.changeUsualPay(amount: Long?) {
    database.runInTransaction {
        demand(amount == null || amount > 0, Spot.USUAL_PAY) { "Type an amount more than zero, or leave it empty." }
        dao.save(row().copy(usualPay = amount))
    }
}

/** Whether Gama-chan leaves his jokes out. */
fun Store.muteJokes(muted: Boolean) {
    database.runInTransaction { dao.save(row().copy(jokesMuted = muted)) }
}

/**
 * Has Gama-chan look at the money [today]: he may change size by one step, and notes since when it has been
 * short. Looking again the same day changes nothing unless the money did.
 */
fun Store.updateMascot(today: LocalDate = LocalDate.now()) {
    database.runInTransaction {
        val book = readBook()
        val next = book.remembered(today)
        if (!book.settings.setupFinished || next == book.settings.mascot) return@runInTransaction
        dao.save(
            row().copy(
                mascotSize = next.size,
                mascotSizedOn = next.sizedOn?.toEpochDay(),
                shortSince = next.shortSince?.toEpochDay(),
            ),
        )
    }
}

/** The account pay goes into from now on. */
fun Store.changePayAccount(id: Long) {
    database.runInTransaction {
        val account = dao.accounts().find { it.id == id }
        demand(account != null && account.kind.isMoney && !account.hidden, Spot.ACCOUNT) { "Choose the account your salary goes into." }
        dao.save(row().copy(payAccountId = id))
    }
}

/**
 * Saves everything first-run setup asked for, or nothing. Does nothing if setup is already finished,
 * so a second tap cannot add the accounts twice. [step] is the step of the setup that comes next, if any.
 */
fun Store.finishSetup(
    accounts: List<NewAccount>,
    paySchedule: PaySchedule,
    today: LocalDate,
    step: Int? = null,
    /** The name of a goal without an end to start with. */
    savings: String? = null,
    usualPay: Long? = null,
) {
    database.runInTransaction {
        if (row().setupFinished) return@runInTransaction
        STARTING_CATEGORIES.forEach {
            addAccount(it.kind, it.name, neverFlexible = it.neverFlexible, starter = it.name)
        }
        var payInto: Long? = null
        accounts.forEach {
            val account = addAccount(it.kind, it.name, forSpending = it.forSpending)
            if (it.balance != 0L) add(today, Event.OpeningBalance(account, it.balance), today = today)
            if (it.forPay) payInto = account.id
        }
        dao.save(
            row().copy(
                paySchedule = PayScheduleText.write(paySchedule),
                recordsSince = today.toEpochDay(),
                setupFinished = true,
                setupStep = step,
                usualPay = usualPay,
                payAccountId = payInto,
            ),
        )
        if (savings != null) saveGoal(GoalRow(name = savings, target = 0, accountId = placeForSavings()), today)
    }
}

// Kept out of spending it can only be for savings. A guess where there is one such account or one of any kind, and the
// owner sees it on the goal. Null where it could be more than one.
private fun Store.placeForSavings(): Long? {
    val money = dao.accounts().filter { it.kind.isMoney }
    return (money.filter { !it.forSpending }.singleOrNull() ?: money.singleOrNull())?.id
}
