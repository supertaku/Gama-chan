package com.supertaku.gamachan.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import com.supertaku.gamachan.ui.theme.AppFont
import com.supertaku.gamachan.ui.theme.CategoryLook
import kotlin.math.min

/**
 * The banks and e-wallets that the app knows the mark of, each with the names an account of it may have. The marks
 * belong to the banks. Philtrust has none, for want of a picture that is large enough.
 */
enum class Bank(@DrawableRes val mark: Int, vararg val names: String) {
    BDO(R.drawable.bank_bdo, "bdo", "banco de oro"),
    BPI(R.drawable.bank_bpi, "bpi", "bank of the philippine islands"),
    METROBANK(R.drawable.bank_metrobank, "metrobank", "mbtc"),
    LANDBANK(R.drawable.bank_landbank, "landbank", "lbp"),
    PNB(R.drawable.bank_pnb, "pnb", "philippine national bank"),
    SECURITY_BANK(R.drawable.bank_securitybank, "security bank", "securitybank"),
    UNION_DIGITAL(R.drawable.bank_uniondigital, "uniondigital"),
    UNIONBANK(R.drawable.bank_unionbank, "unionbank"),
    DISKARTECH(R.drawable.bank_diskartech, "diskartech"),
    RCBC(R.drawable.bank_rcbc, "rcbc"),
    CHINABANK(R.drawable.bank_chinabank, "chinabank", "cbc"),
    KOMO(R.drawable.bank_komo, "komo"),
    EASTWEST(R.drawable.bank_eastwest, "eastwest", "ewb"),
    DBP(R.drawable.bank_dbp, "dbp", "development bank"),
    PSBANK(R.drawable.bank_psbank, "psbank", "philippine savings bank"),
    AUB(R.drawable.bank_aub, "aub", "asia united bank"),
    BANK_OF_COMMERCE(R.drawable.bank_bankcom, "bank of commerce", "bankcom"),
    PBCOM(R.drawable.bank_pbcom, "pbcom"),
    MAYBANK(R.drawable.bank_maybank, "maybank"),
    HSBC(R.drawable.bank_hsbc, "hsbc"),
    CITI(R.drawable.bank_citi, "citi", "citibank"),
    MARIBANK(R.drawable.bank_maribank, "maribank", "seabank"),
    GOTYME(R.drawable.bank_gotyme, "gotyme"),
    TONIK(R.drawable.bank_tonik, "tonik"),
    UNO(R.drawable.bank_uno, "uno"),
    OFBANK(R.drawable.bank_ofbank, "ofbank", "overseas filipino bank"),
    CIMB(R.drawable.bank_cimb, "cimb"),
    GCASH(R.drawable.bank_gcash, "gcash"),
    MAYA(R.drawable.bank_maya, "maya", "paymaya"),
    GRABPAY(R.drawable.bank_grabpay, "grab", "grabpay"),
    SHOPEEPAY(R.drawable.bank_shopeepay, "shopee", "shopeepay", "spaylater"),
    COINS_PH(R.drawable.bank_coinsph, "coinsph", "coins ph"),
    PALAWANPAY(R.drawable.bank_palawanpay, "palawan", "palawanpay"),
    ;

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

/** The mark of the bank that [name] names, as the tile of a row, or [other] when it names none. */
@Composable
fun BankTile(name: String, look: CategoryLook, other: @Composable () -> Unit) {
    val bank = remember(name) { Bank.of(name) }
    if (bank == null) {
        other()
    } else {
        Box(Modifier.size(46.dp).background(look.tile(), TileShape), contentAlignment = Alignment.Center) {
            Image(
                painterResource(bank.mark),
                contentDescription = null,
                Modifier.size(30.dp),
                colorFilter = ColorFilter.tint(look.onTile()),
            )
        }
    }
}
