package com.supertaku.gamachan.receipt

import android.net.Uri

/**
 * A piece of text found in a picture, and where. [x] and [y] are its middle, and [width] and [height] its size
 * along its own lines, all in pixels. [slope] is how far it drops for each pixel to the right: 0 when level.
 */
data class PrintedText(
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val slope: Float = 0f,
)

/**
 * Reads the text in a picture. The real one is [MlKitReader]; tests give made-up text instead. What is read is
 * only ever held in memory, and is never written to the log.
 */
fun interface ReceiptReader {
    /** Throws when the picture cannot be opened or read. */
    suspend fun read(picture: Uri): List<PrintedText>
}
