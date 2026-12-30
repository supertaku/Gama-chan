package com.supertaku.gamachan.settings

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.setup.PayChoice
import com.supertaku.gamachan.setup.SetupDraft
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// What the settings have typed into them. Nothing is saved from any of these until Save.

/** The payday fields of first-run setup, filled in from what is saved. */
fun PaySchedule.toSetupDraft(): SetupDraft = when (this) {
    is PaySchedule.Irregular -> SetupDraft(pay = PayChoice.IRREGULAR)
    is PaySchedule.Weekly -> SetupDraft(pay = PayChoice.WEEKLY, weekday = day)
    is PaySchedule.Monthly -> {
        val only = days.singleOrNull()
        if (only == null) {
            SetupDraft(pay = PayChoice.TWICE_A_MONTH)
        } else {
            SetupDraft(pay = PayChoice.MONTHLY, monthDay = only.toString())
        }
    }
}

/** Throws [IllegalArgumentException] with a message to show. */
fun SetupDraft.savePayday(store: Store, today: LocalDate = LocalDate.now()) {
    require(payProblem() == null) { "Type your payday, from 1 to 31." }
    store.changeSchedule(paySchedule(), today)
}

/** Throws [IllegalArgumentException] with a message to show. A blank cushion is none. */
fun saveCushion(typed: String, store: Store) =
    store.changeCushion(requireNotNull(parseCentavos(typed)) { "Type the amount like 1,250.50." })

/** The cushion as the form starts with it. */
fun cushionText(cushion: Long): String = if (cushion == 0L) "" else plainAmount(cushion)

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
