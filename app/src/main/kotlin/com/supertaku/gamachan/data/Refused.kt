package com.supertaku.gamachan.data

/** A field of a form that a refusal can be about. */
enum class Spot {
    AMOUNT, ACCOUNT, TO, CATEGORY, PERSON, NAME, CARD, PAYMENTS, MONTHLY, FIRST_PAYMENT, PAID, FEE, INTEREST, LOAN, DUE_DAY,
    TARGET, EACH_PAYDAY, STARTS, BUDGET, USUAL_PAY,
}

/**
 * Nothing was saved, because of what is in the field at [spot]. The form goes there and marks it. [quietly] says it
 * without amounts, for over a locked phone.
 */
class Refused(val spot: Spot, message: String, val quietly: String = message) : IllegalArgumentException(message)

/** `require` for what one field of a form is about. */
inline fun demand(ok: Boolean, spot: Spot, message: () -> String) {
    if (!ok) throw Refused(spot, message())
}

/** `requireNotNull` for what one field of a form is about. */
inline fun <T : Any> demandNotNull(value: T?, spot: Spot, message: () -> String): T =
    value ?: throw Refused(spot, message())
