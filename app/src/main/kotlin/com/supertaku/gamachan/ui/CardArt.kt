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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.theme.LocalMotion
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

/** Both ends of the rim as they are, and its middle as long as the purse needs. */
private fun DrawScope.rim(rim: ImageBitmap) {
    val scale = DRAWN_FOR.toPx() / DRAWN_WIDE
    val end = (RIM_END * scale).roundToInt()
    val high = (rim.height * scale).roundToInt()
    val wide = size.width.roundToInt()
    // Silver below its outer edge too, which is soft, or a hair of leather shows around the corners.
    clipRect(bottom = 15.dp.toPx()) {
        drawRoundRect(RimEdge, size = size, cornerRadius = CornerRadius(CORNER.toPx()), style = Stroke(1.6.dp.toPx()))
    }
    fun part(from: Int, width: Int, to: Int, room: Int) = drawImage(
        rim, IntOffset(from, 0), IntSize(width, rim.height), IntOffset(to, 0), IntSize(room, high),
        filterQuality = FilterQuality.Medium,
    )
    part(0, RIM_END, 0, end)
    part(RIM_END, rim.width - 2 * RIM_END, end, wide - 2 * end)
    part(rim.width - RIM_END, RIM_END, wide - end, end)
}

private const val DRAWN_WIDE = 1320
private const val RIM_END = 100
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
