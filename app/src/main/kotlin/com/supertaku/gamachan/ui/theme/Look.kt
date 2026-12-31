package com.supertaku.gamachan.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R

// Everything about the look that Material's theme has no place for.

/** What differs between light and dark. Light cards have a soft shadow, dark ones a thin outline. */
@Immutable
data class Look(
    /** The safe to spend card, and the payday card in Upcoming. Text on it is white. */
    val hero: Color,
    val cardEdge: Color,
    val cardShadows: List<Shadow>,
    /** For what floats over the content: the tab bar, the log bar and the "Saved" line. */
    val barEdge: Color,
    val barShadows: List<Shadow>,
)

internal val LightLook = Look(
    hero = Pine,
    cardEdge = Color.Transparent,
    cardShadows = listOf(
        Shadow(radius = 30.dp, color = Color(0x1407211A), offset = DpOffset(0.dp, 12.dp)),
        Shadow(radius = 2.dp, color = Color(0x0D07211A), offset = DpOffset(0.dp, 1.dp)),
    ),
    barEdge = Color(0x0D07211A),
    barShadows = listOf(
        Shadow(radius = 36.dp, color = Color(0x2E07211A), offset = DpOffset(0.dp, 16.dp)),
        Shadow(radius = 8.dp, color = Color(0x1407211A), offset = DpOffset(0.dp, 3.dp)),
    ),
)

internal val DarkLook = Look(
    hero = Color(0xFF0E4C39),
    cardEdge = Color(0xFF1F2D27),
    cardShadows = emptyList(),
    barEdge = Color(0xFF2C3F36),
    barShadows = listOf(Shadow(radius = 36.dp, color = Color(0x8C000000), offset = DpOffset(0.dp, 16.dp))),
)

val LocalLook = staticCompositionLocalOf { LightLook }

/** The metal rim of a purse. */
val Silver = Color(0xFFC9D3D0)

/** Decoration, and the date of a payday. */
val Gold = Color(0xFFE2BE6A)
val OnGold = Color(0xFF4A360B)

/** The colour and icon of a category, found by its name, or of a record without one. A category the owner made gets [OTHER]. */
enum class CategoryLook(val color: Color, @DrawableRes val icon: Int) {
    FOOD(Color(0xFFE08A2E), R.drawable.ic_category_food),
    TRANSPORT(Color(0xFF3B82C4), R.drawable.ic_category_transport),
    BILLS(Color(0xFF7C62C9), R.drawable.ic_category_bills),
    HOME(Color(0xFF8E7454), R.drawable.ic_home),
    FAMILY(Color(0xFFD8607F), R.drawable.ic_category_family),
    HEALTH(Color(0xFF2AA198), R.drawable.ic_category_health),
    SHOPPING(Color(0xFFC2569E), R.drawable.ic_category_shopping),
    FUN(Color(0xFFC99A12), R.drawable.ic_category_fun),
    SALARY(Color(0xFFB98A1E), R.drawable.ic_category_salary),
    MOVED(Color(0xFF2B7A8C), R.drawable.ic_category_moved),
    LOAN(Color(0xFFB4657F), R.drawable.ic_category_loan),
    BALANCE(Color(0xFF5B6F8F), R.drawable.ic_category_balance),
    OTHER(Color(0xFF6B7A73), R.drawable.ic_category_other),
    ;

    companion object {
        private val categories = entries - setOf(MOVED, LOAN, BALANCE)

        fun of(category: String?): CategoryLook =
            categories.find { it.name.equals(category?.trim(), ignoreCase = true) } ?: OTHER
    }
}

private val PURSES = listOf(Color(0xFF2F7345), Color(0xFF2B5C8A), Color(0xFF8A3B46), Color(0xFF9A5420))

/** The starting categories take the first ids, so this is the one of the first account. */
private const val FIRST_ACCOUNT = 10L

/** An account's purse colour. It comes from the id, which never changes, so neither does the colour. */
fun purseColor(accountId: Long): Color = PURSES[(accountId - FIRST_ACCOUNT).mod(PURSES.size)]

/** The colour of a card's date and of who owes me, and of whom I owe. */
val CardLook = CategoryLook.TRANSPORT
val OwedToMeLook = CategoryLook.TRANSPORT
val IOweLook = CategoryLook.FAMILY

/** The colour and icon of a goal, found by a word in its name. Any other is a star. */
fun goalLook(name: String): CategoryLook {
    val said = name.lowercase().split(Regex("[^a-z]+")).toSet()
    return GOAL_WORDS.entries.find { (_, words) -> words.any { it in said } }?.key ?: CategoryLook.FUN
}

private val GOAL_WORDS = mapOf(
    CategoryLook.HEALTH to listOf("emergency", "health", "medical", "hospital", "gamot"),
    CategoryLook.HOME to listOf("house", "home", "bahay", "condo", "rent"),
    CategoryLook.TRANSPORT to listOf("car", "motor", "bike", "kotse"),
    CategoryLook.SHOPPING to listOf("phone", "laptop", "shoes", "gadget"),
    CategoryLook.FAMILY to listOf("wedding", "family", "baby", "gift", "kasal"),
)
