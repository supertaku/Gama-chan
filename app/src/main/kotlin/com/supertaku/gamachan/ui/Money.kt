package com.supertaku.gamachan.ui

import java.util.Locale
import kotlin.math.abs

/** The real minus sign, as wide as a plus. */
const val MINUS = "−"

/** Centavos as "1,250.50", without a sign. Also what an amount field starts with. */
fun plainAmount(centavos: Long): String {
    val value = abs(centavos)
    return String.format(Locale.US, "%,d.%02d", value / 100, value % 100)
}

/**
 * Whole pesos in very little room, without a sign: "950", "1.2k", "12k" or "1.2M". For a calendar square,
 * where the exact amount is said elsewhere.
 */
fun compactPesos(centavos: Long): String {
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

/** Centavos as "₱1,250.50" or "−₱50.00". */
fun formatPesos(centavos: Long): String = (if (centavos < 0) "${MINUS}₱" else "₱") + plainAmount(centavos)
