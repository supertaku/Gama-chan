package com.supertaku.gamachan.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.theme.AppFont
import com.supertaku.gamachan.ui.theme.CardLook
import com.supertaku.gamachan.ui.theme.purseColor
import kotlin.math.min

/**
 * The banks and e-wallets that the app knows the mark of, each with the names an account of it may have. The marks
 * belong to the banks. Philtrust has none, for want of a picture that is large enough.
 *
 * [leather] is the colour of the bank, deep enough for white text on it, and [thread] its second one. Both were taken
 * from the icon of the bank's own app in December 2026, but for those of Metrobank, DBP and PSBank, whose icons do
 * not show the colour of their logo.
 */
enum class Bank(@DrawableRes val mark: Int, leather: Long, thread: Long, vararg val names: String) {
    BDO(R.drawable.bank_bdo, 0xFF0B2972, 0xFFFFB20C, "bdo", "banco de oro"),
    BPI(R.drawable.bank_bpi, 0xFF8F0E14, 0xFFDCB91C, "bpi", "bank of the philippine islands"),
    METROBANK(R.drawable.bank_metrobank, 0xFF2A3E93, 0xFFB9A2F2, "metrobank", "mbtc"),
    LANDBANK(R.drawable.bank_landbank, 0xFF0B6B22, 0xFFB6E63A, "landbank", "lbp"),
    PNB(R.drawable.bank_pnb, 0xFF10357F, 0xFFFDB913, "pnb", "philippine national bank"),
    SECURITY_BANK(R.drawable.bank_securitybank, 0xFF314057, 0xFF93D509, "security bank", "securitybank"),
    UNION_DIGITAL(R.drawable.bank_uniondigital, 0xFF483575, 0xFFB9A3EC, "uniondigital"),
    UNIONBANK(R.drawable.bank_unionbank, 0xFFA84F00, 0xFFFFC48A, "unionbank"),
    DISKARTECH(R.drawable.bank_diskartech, 0xFF05667A, 0xFFFDD98A, "diskartech"),
    RCBC(R.drawable.bank_rcbc, 0xFF0F5C9A, 0xFF7FD3F7, "rcbc"),
    CHINABANK(R.drawable.bank_chinabank, 0xFFA80F12, 0xFFFFC9C4, "chinabank", "cbc"),
    KOMO(R.drawable.bank_komo, 0xFF7E1650, 0xFFF59AC8, "komo"),
    EASTWEST(R.drawable.bank_eastwest, 0xFF5A1D87, 0xFFD1E317, "eastwest", "ewb"),
    DBP(R.drawable.bank_dbp, 0xFF123A7A, 0xFFE3B23C, "dbp", "development bank"),
    PSBANK(R.drawable.bank_psbank, 0xFF0855A5, 0xFFFF8A78, "psbank", "philippine savings bank"),
    AUB(R.drawable.bank_aub, 0xFFA3151C, 0xFFE8C766, "aub", "asia united bank"),
    BANK_OF_COMMERCE(R.drawable.bank_bankcom, 0xFF10106B, 0xFFE9C73E, "bank of commerce", "bankcom"),
    PBCOM(R.drawable.bank_pbcom, 0xFF4A4B4E, 0xFFD9D9DC, "pbcom"),
    MAYBANK(R.drawable.bank_maybank, 0xFF26210F, 0xFFFFC600, "maybank"),
    HSBC(R.drawable.bank_hsbc, 0xFF9E000C, 0xFFF2C9C9, "hsbc"),
    CITI(R.drawable.bank_citi, 0xFF004887, 0xFFFF8A92, "citi", "citibank"),
    MARIBANK(R.drawable.bank_maribank, 0xFFA84300, 0xFFFFC79A, "maribank", "seabank"),
    GOTYME(R.drawable.bank_gotyme, 0xFF0A5F66, 0xFF5FF3F7, "gotyme"),
    TONIK(R.drawable.bank_tonik, 0xFF5238C4, 0xFFC9BCFF, "tonik"),
    UNO(R.drawable.bank_uno, 0xFF1B1440, 0xFFD95BE0, "uno"),
    OFBANK(R.drawable.bank_ofbank, 0xFF2740A8, 0xFFFEC34A, "ofbank", "overseas filipino bank"),
    CIMB(R.drawable.bank_cimb, 0xFFA8080C, 0xFFFFC2BC, "cimb"),
    GCASH(R.drawable.bank_gcash, 0xFF0A56B0, 0xFF9CCBFF, "gcash", "gcredit", "ggives"),
    MAYA(R.drawable.bank_maya, 0xFF14171A, 0xFF30F7A1, "maya", "paymaya"),
    GRABPAY(R.drawable.bank_grabpay, 0xFF00702F, 0xFF9BE8B5, "grab", "grabpay"),
    SHOPEEPAY(R.drawable.bank_shopeepay, 0xFFB5341A, 0xFFFFC9B8, "shopee", "shopeepay", "spaylater"),
    COINS_PH(R.drawable.bank_coinsph, 0xFF0B4FB8, 0xFFA8CBFF, "coinsph", "coins ph"),
    PALAWANPAY(R.drawable.bank_palawanpay, 0xFF045A2B, 0xFFE7C919, "palawan", "palawanpay"),
    ;

    val leather = Color(leather)
    val thread = Color(thread)

    companion object {
        /** The bank that an account called [name] is with, or null. */
        fun of(name: String): Bank? {
            val words = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
            // Names of one word are also known when they are written as two, such as "Union Bank" and "Go Tyme".
            val said = words.toSet() + words.zipWithNext { a, b -> a + b }
            val all = words.joinToString(" ", " ", " ")
            return entries.firstOrNull { bank -> bank.names.any { if (' ' in it) " $it " in all else it in said } }
        }
    }
}

/** The colour of a purse and of its seam, and its [bank] when that has a card of its own, made in pictures. */
@Immutable
data class PurseLook(val leather: Color, val thread: Color, val bank: Bank? = null) {
    val art: CardArt? get() = bank?.art
}

private val Leather = PurseLook(Color(0xFF6B4423), Color(0xFFE0B98A))

/** An account in the colours of its bank. Cash is plain leather, and any other keeps one of the app's own colours. */
fun purseLook(account: AccountRow): PurseLook {
    val bank = Bank.of(account.name)
    return when {
        bank != null -> PurseLook(bank.leather, bank.thread, bank.takeIf { it.art != null })
        account.kind == AccountKind.CASH -> Leather
        else -> PurseLook(purseColor(account.id), Color.White.copy(alpha = 0.34f))
    }
}

/** What stands in for a bank without a mark: the first letters of its first two words. */
fun initials(name: String): String =
    name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }

/**
 * The bank's mark, or the account's initials, as if pressed into the leather of a purse: darker than the purse, with
 * light caught by its lower edge. Only looks, so it is not read out.
 */
@Composable
fun BankMark(name: String, modifier: Modifier = Modifier) {
    val bank = remember(name) { Bank.of(name) }
    val picture = bank?.let { painterResource(it.mark) }
    val measurer = rememberTextMeasurer()
    Spacer(
        modifier.size(66.dp, 46.dp).drawWithCache {
            val letters = if (picture == null) {
                measurer.measure(
                    initials(name),
                    TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp / fontScale),
                    maxLines = 1,
                )
            } else {
                null
            }
            val own = picture?.intrinsicSize ?: Size(letters!!.size.width.toFloat(), letters.size.height.toFloat())
            // Marks of one wide word are drawn no heavier than the round ones.
            val scale = if (picture == null) 1f else min(size.width / own.width, size.height / own.height)
            val drawn = Size(own.width * scale, own.height * scale)
            val at = Offset(size.width - drawn.width, if (picture == null) -6.dp.toPx() else 0f)

            fun DrawScope.stamp(color: Color, down: Float, blend: BlendMode) = translate(at.x, at.y + down) {
                if (picture != null) {
                    with(picture) { draw(drawn, colorFilter = ColorFilter.tint(color)) }
                } else {
                    drawText(letters!!, color, blendMode = blend)
                }
            }

            // The mark itself is taken out of its own light copy, which leaves the lower edge.
            val edge = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record { stamp(Color.White, 1.25.dp.toPx(), BlendMode.SrcOver) }
            }
            val body = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record { stamp(Color.Black, 0f, BlendMode.SrcOver) }
            }
            val cut = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                blendMode = BlendMode.DstOut
                record { drawLayer(body) }
            }
            val rim = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = 0.34f
                record {
                    drawLayer(edge)
                    drawLayer(cut)
                }
            }
            val pressed = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = 0.24f
                record { drawLayer(body) }
            }
            onDrawBehind {
                drawLayer(pressed)
                drawLayer(rim)
            }
        },
    )
}

/** A credit card or pay later account as the tile of a row: the mark of its bank in the bank's colour. */
@Composable
fun BankTile(account: AccountRow) {
    val bank = remember(account.name) { Bank.of(account.name) }
    if (bank == null) {
        LiveTile(LiveIcons.Accounts, CardLook)
    } else {
        Box(Modifier.size(46.dp).background(bank.leather, TileShape), contentAlignment = Alignment.Center) {
            Image(
                painterResource(bank.mark),
                contentDescription = null,
                Modifier.size(30.dp),
                colorFilter = ColorFilter.tint(Color.White),
            )
        }
    }
}
