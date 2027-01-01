package com.supertaku.gamachan.settings

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.CategoryUse
import com.supertaku.gamachan.data.Settings
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addCategory
import com.supertaku.gamachan.data.changeCategory
import com.supertaku.gamachan.data.changeCushion
import com.supertaku.gamachan.data.changePayAccount
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.changeUsualPay
import com.supertaku.gamachan.data.demand
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.history.named
import com.supertaku.gamachan.plan.payDraft
import com.supertaku.gamachan.setup.PayChoice
import com.supertaku.gamachan.setup.PayDraft
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// What the settings have typed into them. Nothing is saved from any of these until Save.

/** The payday fields, filled in from what is saved. */
fun Settings.toPayDraft(): PayDraft = when (val schedule = paySchedule) {
    is PaySchedule.Irregular -> PayDraft(pay = PayChoice.IRREGULAR)
    is PaySchedule.Weekly -> PayDraft(pay = PayChoice.WEEKLY, weekday = schedule.day)
    is PaySchedule.Monthly -> PayDraft(pay = PayChoice.MONTHLY, monthDays = schedule.days)
}.copy(usualPay = usualPay?.let(::plainAmount).orEmpty())

/** The same, with the account pay goes into. */
fun Book.toPayDraft(): PayDraft = settings.toPayDraft().copy(payInto = payDraft(LocalDate.now()).accountId)

/** Throws [IllegalArgumentException] with a message to show. */
fun PayDraft.savePayday(store: Store, today: LocalDate = LocalDate.now()) {
    require(pay != PayChoice.MONTHLY || monthDays.isNotEmpty()) { "Tap at least one payday." }
    val usual = demandNotNull(parseCentavos(usualPay), Spot.USUAL_PAY) { "Type the amount like 1,250.50, or leave it empty." }
    // On a new phone the payday comes first. The salary then goes into the first account that is added.
    val none = store.accounts().none { it.kind.isMoney && !it.hidden }
    demand(none || payInto != null, Spot.ACCOUNT) { "Choose the account your salary goes into." }
    store.together {
        store.changeSchedule(paySchedule(), today)
        store.changeUsualPay(usual.takeIf { it > 0 })
        if (payInto != null) store.changePayAccount(payInto)
    }
}

/** Throws [IllegalArgumentException] with a message to show. A blank cushion is none. */
fun saveCushion(typed: String, store: Store) =
    store.changeCushion(requireNotNull(parseCentavos(typed)) { "Type the amount like 1,250.50." })

/** The cushion as the form starts with it. */
fun cushionText(cushion: Long): String = if (cushion == 0L) "" else plainAmount(cushion)

/** A day of the month as it is said, such as "15th". */
fun ordinal(day: Int): String = day.toString() + when {
    day in 11..13 -> "th"
    day % 10 == 1 -> "st"
    day % 10 == 2 -> "nd"
    day % 10 == 3 -> "rd"
    else -> "th"
}

/** The records and plans that would move if this category were deleted, and whether a budget would go. */
fun Book.useOf(category: AccountRow) = CategoryUse(
    entries = entries.count { entry -> entry.transaction.event.named().any { it.id == category.id } },
    bills = plans.planned.count { it.categoryId == category.id },
    budget = plans.budgets.any { it.categoryId == category.id },
)

/** A category as typed. */
data class CategoryDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val name: String = "",
    val income: Boolean = false,
    /** Kept out of usual spending, like bills. Only for spending. */
    val fixed: Boolean = false,
) : Serializable {

    fun save(store: Store) {
        if (id != 0L) return store.changeCategory(id, name, fixed)
        store.addCategory(if (income) AccountKind.INCOME else AccountKind.EXPENSE, name, fixed)
    }
}

fun AccountRow.toCategoryDraft() = CategoryDraft(id, name, kind == AccountKind.INCOME, neverFlexible)
