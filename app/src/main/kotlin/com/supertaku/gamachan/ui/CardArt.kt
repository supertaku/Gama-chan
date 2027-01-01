package com.supertaku.gamachan.ui

import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The pictures of one bank's card: stacked, wide as on the account's own page, and the leather of its purse. Each card
 * has a second one that runs on further at the bottom, for large letters. They are made in Blender by the scripts in
 * `art/cards`.
 */
@Immutable
class CardArt(
    @DrawableRes val card: Int,
    @DrawableRes val cardTall: Int,
    @DrawableRes val page: Int,
    @DrawableRes val pageTall: Int,
    @DrawableRes val purse: Int,
    /** What is seen until the picture is read, a moment later. */
    val base: Color,
    /** The mark of the bank is printed in this colour. When null, the picture has it already. */
    val ink: Color? = null,
)

private val arts = mapOf(
    Bank.GCASH to CardArt(
        R.drawable.card_gcash, R.drawable.card_gcash_tall, R.drawable.page_gcash, R.drawable.page_gcash_tall,
        R.drawable.purse_gcash, Color(0xFF0C2F95),
    ),
    Bank.GOTYME to CardArt(
        R.drawable.card_gotyme, R.drawable.card_gotyme_tall, R.drawable.page_gotyme, R.drawable.page_gotyme_tall,
        R.drawable.purse_gotyme, Color(0xFF2B2A37),
    ),
    Bank.MARIBANK to CardArt(
        R.drawable.card_maribank, R.drawable.card_maribank_tall, R.drawable.page_maribank, R.drawable.page_maribank_tall,
        R.drawable.purse_maribank, Color(0xFFAA420B),
    ),
    Bank.MAYA to CardArt(
        R.drawable.card_maya, R.drawable.card_maya_tall, R.drawable.page_maya, R.drawable.page_maya_tall,
        R.drawable.purse_maya, Color(0xFF151816), ink = Bank.MAYA.thread,
    ),
    Bank.UNIONBANK to CardArt(
        R.drawable.card_unionbank, R.drawable.card_unionbank_tall, R.drawable.page_unionbank,
        R.drawable.page_unionbank_tall, R.drawable.purse_unionbank, Color(0xFF9A2E14),
    ),
)

/** Null for a bank whose card has not been made. Those keep their plain leather. */
val Bank.art: CardArt? get() = arts[this]

/** The height of each card for its width, when nothing makes it taller. */
internal const val STACKED_SHAPE = 832f / 1320f
private const val WIDE_SHAPE = 555f / 1320f

/** How wide on the phone the width of a picture was drawn for. Leather, rim and stitches keep that size. */
private val DRAWN_FOR = 371.dp

/** As large as the pictures of all that one screen shows. */
private val pictures = object : LruCache<Int, ImageBitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: Int, value: ImageBitmap) = value.width * value.height * 4
}

private class Shown(ready: ImageBitmap?) {
    var picture by mutableStateOf(ready)
    val strength = Animatable(if (ready == null) 0f else 1f)
}

/** Read away from the screen's own thread, as it takes a few frames, and then faded in. */
@Composable
private fun shown(@DrawableRes id: Int?): Shown {
    val resources = LocalResources.current
    val motion = LocalMotion.current
    val shown = remember(id) { Shown(id?.let(pictures::get)) }
    LaunchedEffect(shown) {
        if (id == null || shown.picture != null) return@LaunchedEffect
        shown.picture = withContext(Dispatchers.Default) { ImageBitmap.imageResource(resources, id) }
            .also { pictures.put(id, it) }
        if (motion) shown.strength.animateTo(1f, tween(160)) else shown.strength.snapTo(1f)
    }
    return shown
}

/** The stacked card of a bank. */
@Composable
internal fun Modifier.stackedCard(art: CardArt): Modifier = card(art.base, art.card, art.cardTall, STACKED_SHAPE)

/** The card at the top of an account's own page. */
@Composable
internal fun Modifier.wideCard(art: CardArt): Modifier = card(art.base, art.page, art.pageTall, WIDE_SHAPE)

@Composable
private fun Modifier.card(base: Color, @DrawableRes usual: Int, @DrawableRes tall: Int, shape: Float): Modifier {
    var id by remember(usual) { mutableStateOf<Int?>(null) }
    val shown = shown(id)
    return onSizeChanged { id = if (it.height > it.width * shape + 1) tall else usual }
        .background(base)
        .drawBehind { shown.picture?.let { fromTop(it, shown.strength.value) } }
}

/** Gama-chan's own card, which has room for more below. */
@Composable
internal fun Modifier.idCard(): Modifier = card(Color(0xFF0A543D), R.drawable.id_gama, R.drawable.id_gama, 1f)

/** As wide as there is room, and cut off at the bottom. Nothing is stretched. */
private fun DrawScope.fromTop(picture: ImageBitmap, strength: Float) {
    val scale = size.width / picture.width
    val high = (picture.height * scale).roundToInt()
    val wide = size.width.roundToInt()
    val lowest = picture.height - LAST_ROW
    val until = (lowest * scale).roundToInt()
    // With the very largest letters there is more card than picture. Its last row, which is plain by then, goes on.
    if (high < size.height) {
        drawImage(
            picture,
            IntOffset(0, lowest),
            IntSize(picture.width, 1),
            IntOffset(0, until),
            IntSize(wide, ceil(size.height).toInt() - until),
            strength,
        )
        drawImage(
            picture,
            IntOffset.Zero,
            IntSize(picture.width, lowest),
            IntOffset.Zero,
            IntSize(wide, until),
            strength,
            filterQuality = FilterQuality.Medium,
        )
    } else {
        drawImage(picture, dstSize = IntSize(wide, high), alpha = strength, filterQuality = FilterQuality.Medium)
    }
}

/** Counted from the bottom: above the round corners and the edge. */
private const val LAST_ROW = 90

/** The leather of a bank's purse, its design at the lower right, under a silver rim. Clip to the purse before this. */
@Composable
internal fun Modifier.leather(art: CardArt): Modifier {
    val shown = shown(art.purse)
    val rim = ImageBitmap.imageResource(R.drawable.purse_rim)
    return background(art.base).drawBehind {
        shown.picture?.let { leather ->
            val scale = maxOf(DRAWN_FOR.toPx() / leather.width, size.width / leather.width, size.height / leather.height)
            val all = IntSize((leather.width * scale).roundToInt(), (leather.height * scale).roundToInt())
            drawImage(
                leather,
                dstOffset = IntOffset(size.width.roundToInt() - all.width, size.height.roundToInt() - all.height),
                dstSize = all,
                alpha = shown.strength.value,
                filterQuality = FilterQuality.Medium,
            )
        }
        rim(rim)
    }
}

/** The middle of the leather without a colour, from 0 for black to 1 for white. */
private const val LEATHER_TONE = 0.668f

/** Leather in any [color]. Where there is more to cover than the picture, it goes on upside down, so no edge shows. */
@Composable
internal fun Modifier.leather(color: Color): Modifier {
    val shown = shown(R.drawable.leather)
    val tint = remember(color) {
        fun part(of: Float) = (of / LEATHER_TONE).coerceAtMost(1f)
        ColorFilter.tint(Color(part(color.red), part(color.green), part(color.blue)), BlendMode.Modulate)
    }
    return background(color).drawBehind {
        val picture = shown.picture ?: return@drawBehind
        val scale = maxOf(DRAWN_FOR.toPx(), size.width) / picture.width
        val all = IntSize((picture.width * scale).roundToInt(), (picture.height * scale).roundToInt())
        clipRect {
            repeat(ceil(size.height / all.height).toInt()) { turn ->
                withTransform({
                    translate(top = (turn * all.height).toFloat())
                    if (turn % 2 == 1) scale(1f, -1f, Offset(0f, all.height / 2f))
                }) {
                    drawImage(
                        picture,
                        dstSize = all,
                        alpha = shown.strength.value,
                        colorFilter = tint,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }
        }
    }
}

/** The leather of a purse in any [color], under the silver rim that every purse has. Clip to the purse before this. */
@Composable
internal fun Modifier.purseLeather(color: Color): Modifier {
    val rim = ImageBitmap.imageResource(R.drawable.purse_rim)
    return leather(color).drawBehind { rim(rim) }
}

/** The leather of the safe to spend card, under its thicker rim. Clip to the card before this. */
@Composable
internal fun Modifier.safeLeather(color: Color): Modifier {
    val rim = ImageBitmap.imageResource(R.drawable.safe_rim)
    return leather(color).drawBehind { rim(rim, SAFE_RIM_END, 30.dp, 20.dp) }
}

/** Both ends of the rim as they are, and its middle as long as the purse needs. */
private fun DrawScope.rim(rim: ImageBitmap, kept: Int = RIM_END, corner: Dp = CORNER, edge: Dp = 15.dp) {
    val scale = DRAWN_FOR.toPx() / DRAWN_WIDE
    val end = (kept * scale).roundToInt()
    val high = (rim.height * scale).roundToInt()
    val wide = size.width.roundToInt()
    // Silver below its outer edge too, which is soft, or a hair of leather shows around the corners.
    clipRect(bottom = edge.toPx()) {
        drawRoundRect(RimEdge, size = size, cornerRadius = CornerRadius(corner.toPx()), style = Stroke(1.6.dp.toPx()))
    }
    fun part(from: Int, width: Int, to: Int, room: Int) = drawImage(
        rim, IntOffset(from, 0), IntSize(width, rim.height), IntOffset(to, 0), IntSize(room, high),
        filterQuality = FilterQuality.Medium,
    )
    part(0, kept, 0, end)
    part(kept, rim.width - 2 * kept, end, wide - 2 * end)
    part(rim.width - kept, kept, wide - end, end)
}

private const val DRAWN_WIDE = 1320
private const val RIM_END = 100
private const val SAFE_RIM_END = 140
private val RimEdge = Color(0xFF9CA8A3)

/** A seam of real thread along the middle of this, with a whole stitch at both ends. */
@Composable
internal fun Modifier.sewn(color: Color): Modifier {
    val stitch = ImageBitmap.imageResource(R.drawable.purse_stitch)
    val tint = remember(color) { ColorFilter.tint(color, BlendMode.Modulate) }
    return drawBehind {
        // The thread itself. The picture has room around it for its shadow.
        val thread = 5.4.dp.toPx()
        val whole = IntSize(8.dp.roundToPx(), 4.dp.roundToPx())
        val count = ((size.width + 2.dp.toPx()) / (thread + 2.dp.toPx())).toInt().coerceAtLeast(2)
        val apart = (size.width - thread) / (count - 1)
        val top = ((size.height - whole.height) / 2).roundToInt()
        repeat(count) {
            val left = (it * apart - 1.3.dp.toPx()).roundToInt()
            drawImage(
                stitch,
                dstOffset = IntOffset(left, top),
                dstSize = whole,
                colorFilter = tint,
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}

/**
 * A seam all around this, [inset] from its edge, as on a wallet. [corner] is how round this is. With [open] it leaves
 * out the top, where a rim is.
 */
@Composable
internal fun Modifier.sewnAround(color: Color, corner: Dp, inset: Dp = 7.dp, open: Boolean = false): Modifier {
    val stitch = ImageBitmap.imageResource(R.drawable.purse_stitch)
    val tint = remember(color) { ColorFilter.tint(color, BlendMode.Modulate) }
    return drawWithCache {
        val off = inset.toPx()
        val round = (corner - inset).toPx()
        val around = Path().apply {
            if (open) {
                val right = size.width - off
                val low = size.height - off
                moveTo(off, corner.toPx())
                lineTo(off, low - round)
                arcTo(Rect(off, low - 2 * round, off + 2 * round, low), 180f, -90f, false)
                lineTo(right - round, low)
                arcTo(Rect(right - 2 * round, low - 2 * round, right, low), 90f, -90f, false)
                lineTo(right, corner.toPx())
            } else {
                addRoundRect(RoundRect(Rect(Offset.Zero, size).deflate(off), CornerRadius(round)))
            }
        }
        val along = PathMeasure().apply { setPath(around, false) }
        val whole = IntSize(8.dp.roundToPx(), 4.dp.roundToPx())
        val count = (along.length / 7.4.dp.toPx()).toInt().coerceAtLeast(2)
        val apart = along.length / if (open) count - 1 else count
        val places = List(count) {
            val at = (it * apart).coerceAtMost(along.length - 0.01f)
            val way = along.getTangent(at)
            along.getPosition(at) to Math.toDegrees(atan2(way.y, way.x).toDouble()).toFloat()
        }
        onDrawBehind {
            places.forEach { (at, turn) ->
                withTransform({
                    translate(at.x - whole.width / 2f, at.y - whole.height / 2f)
                    rotate(turn, Offset(whole.width / 2f, whole.height / 2f))
                }) { drawImage(stitch, dstSize = whole, colorFilter = tint, filterQuality = FilterQuality.Medium) }
            }
        }
    }
}

/** The gold coin, as a picture to draw with [coin]. */
@Composable
internal fun coinPicture(): ImageBitmap = ImageBitmap.imageResource(R.drawable.coin)

/** Draws [picture] [across] wide, with its upper left corner at [at]. */
internal fun DrawScope.coin(picture: ImageBitmap, across: Float, at: Offset = Offset.Zero, alpha: Float = 1f) {
    translate(at.x, at.y) {
        drawImage(
            picture,
            dstSize = IntSize(across.roundToInt(), across.roundToInt()),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** The bank's mark as it is printed on its card. Only looks, so it is not read out. */
@Composable
internal fun PrintedMark(bank: Bank, ink: Color, alignment: Alignment, modifier: Modifier = Modifier) {
    Image(
        painterResource(bank.mark),
        contentDescription = null,
        modifier.size(66.dp, 46.dp),
        alignment = alignment,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(ink),
    )
}
