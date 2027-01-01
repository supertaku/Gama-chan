package com.supertaku.gamachan.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.abs

/** The real minus sign, as wide as a plus. */
const val MINUS = "−"

/**
 * Whether the amounts of the records are covered up. Every amount that is shown is written by [formatPesos] or
 * [compactPesos], so the choice is made here and nowhere else; MoneyShownTest looks for screens that go
 * around them. It is Compose state, so what shows an amount is drawn again when it changes. A text that a
 * screen remembers needs it as a key.
 */
var amountsHidden by mutableStateOf(false)

private const val COVERED = "•••"

/** Centavos as "1,250.50", or "1,250" when there are none, without a sign. Only for what an amount field starts with: it is never covered. */
fun plainAmount(centavos: Long): String {
    val value = abs(centavos)
    return if (value % 100 == 0L) String.format(Locale.US, "%,d", value / 100) else String.format(Locale.US, "%,d.%02d", value / 100, value % 100)
}

/**
 * Whole pesos in very little room, without a sign: "950", "1.2k", "12k" or "1.2M". For a calendar square,
 * where the exact amount is said elsewhere.
 */
fun compactPesos(centavos: Long): String {
    if (amountsHidden) return COVERED
    val pesos = (abs(centavos) + 50) / 100
    // One place after the point, rounded, and none when it is a zero.
    fun tenths(unit: Long): String {
        val tenths = (pesos * 10 + unit / 2) / unit
        return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    }
    return when {
        pesos < 1_000 -> "$pesos"
        pesos < 9_950 -> tenths(1_000) + "k"
        pesos < 999_500 -> "${(pesos + 500) / 1_000}k"
        pesos < 9_950_000 -> tenths(1_000_000) + "M"
        else -> "${(pesos + 500_000) / 1_000_000}M"
    }
}

/** The sign by itself, as on a coin. */
const val PESO = "₱"

private fun peso(centavos: Long): String = if (centavos < 0) "$MINUS$PESO" else PESO

/** Centavos as "₱1,250.50", "₱1,250" when it is whole, or "₱•••" while amounts are hidden. */
fun formatPesos(centavos: Long): String =
    if (amountsHidden) peso(centavos) + COVERED else formatTypedPesos(centavos)

/** For what is being typed into a form, which stays in view while amounts are hidden. Nowhere else. */
fun formatTypedPesos(centavos: Long): String =
    peso(centavos) + plainAmount(centavos).removeSuffix(".00")

/** A guess, to the nearest whole peso: centavos would say more than is known. */
fun aboutPesos(centavos: Long): String = formatPesos(Math.floorDiv(centavos + 50, 100L) * 100)

/** The whole pesos in an amount, rounded down, for "a day" and other guides. Less than a peso stays as it is. */
fun wholePesos(centavos: Long): Long = if (centavos >= 100) centavos - centavos % 100 else centavos

/** How many of something there are, as "1,250". Never for an amount of money: it is not covered. */
fun formatCount(count: Long): String = String.format(Locale.US, "%,d", count)
