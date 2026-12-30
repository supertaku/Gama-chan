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

/** Centavos as "₱1,250.50" or "−₱50.00". */
fun formatPesos(centavos: Long): String = (if (centavos < 0) "${MINUS}₱" else "₱") + plainAmount(centavos)
