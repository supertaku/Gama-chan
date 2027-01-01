package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.mascot.MascotMemory
import java.time.LocalDate

data class Settings(
    val paySchedule: PaySchedule,
    val cushion: Long,
    /** The day records started, for `Budget.recordsSince`. Null until setup is finished. */
    val recordsSince: LocalDate?,
    val setupFinished: Boolean,
    /** The day the pay schedule was last changed, or null if it never was. */
    val scheduleSince: LocalDate? = null,
    /** Gama-chan makes no jokes. */
    val jokesMuted: Boolean = false,
    val mascot: MascotMemory = MascotMemory(),
    /** The day cash was last counted or the offer turned down. Null before the first. */
    val coinsAskedOn: LocalDate? = null,
    /** The day balances were last typed again after days away, or that offer skipped. */
    val gapAnsweredOn: LocalDate? = null,
    /** The day of the last good backup. Null before the first. */
    val lastBackupOn: LocalDate? = null,
    /** The app asks for a fingerprint or the phone's screen lock before it shows anything. */
    val appLock: Boolean = false,
    /** Every amount of the records is covered up. */
    val hideAmounts: Boolean = false,
    /** The owner's own names for what the app adds by itself. One not in here has its usual name. */
    val names: Map<OwnName, String> = emptyMap(),
    /** Not null while Home offers the steps for setting up. The number was once the step that was reached. */
    val setupStep: Int? = null,
    /** What a payday normally brings, or null when the owner has not said. */
    val usualPay: Long? = null,
    /** The account pay goes into, or null when the owner has not said. */
    val payAccountId: Long? = null,
) {
    /**
     * Paydays are asked about only after this day. Those before it are in the opening balances, or belong to
     * a schedule that is no longer used. Null until setup is finished.
     */
    val paydaysSince: LocalDate?
        get() = recordsSince?.let { first -> scheduleSince?.takeIf { it > first } ?: first }
}

/** The settings needed before any screen is drawn. */
data class Gate(
    val setupFinished: Boolean,
    val lastBackupOn: LocalDate?,
    val appLock: Boolean,
    val hideAmounts: Boolean,
)

/** An account to make in setup. [balance] is what is in it, or what is owed on a card. */
data class NewAccount(
    val name: String,
    val kind: AccountKind,
    val balance: Long,
    val forSpending: Boolean,
    /** Pay goes into it. */
    val forPay: Boolean = false,
)
