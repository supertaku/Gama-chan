package com.supertaku.gamachan.receipt

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Enough for the small print of a long receipt, at about 20 MB of memory.
private const val MOST_PIXELS = 5_000_000L
private const val LONGEST_SIDE = 4_096

/** The size a picture is read at: its own, unless that is more than the reader needs. */
internal fun scaledSize(width: Int, height: Int): Pair<Int, Int> {
    val byArea = sqrt(MOST_PIXELS.toDouble() / (width.toLong() * height))
    val bySide = LONGEST_SIDE.toDouble() / max(width, height)
    val scale = min(1.0, min(byArea, bySide))
    return max(1, (width * scale).toInt()) to max(1, (height * scale).toInt())
}

/**
 * The picture, turned the way it was taken and no larger than needed. [ImageDecoder] turns a photo as its
 * camera noted, and scales while decoding, so a huge photo is never held in full.
 */
internal fun decodeUpright(resolver: ContentResolver, picture: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, picture)) { decoder, info, _ ->
        val (width, height) = scaledSize(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
        // The text reader cannot look into a picture held by the graphics chip.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
