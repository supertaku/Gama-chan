package com.supertaku.gamachan.receipt

import android.content.Context
import android.graphics.Point
import android.net.Uri
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.hypot
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Google's ML Kit, with its model inside the app, so that nothing is downloaded and nothing leaves the phone.
 * AndroidManifest.xml takes away what the library would need to send anything itself, and [KeptToItself] its way to
 * other apps.
 */
class MlKitReader(private val context: Context) : ReceiptReader {
    // Once in the life of the app, and only when a picture is first read. The library would start itself with the
    // app otherwise, with a context that reaches other apps.
    private val started by lazy { MlKit.initialize(KeptToItself(context)) }

    override suspend fun read(picture: Uri): List<PrintedText> {
        started
        val bitmap = decodeUpright(context.contentResolver, picture)
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { waiting ->
            // It cannot be stopped half way. A cancelled answer is simply dropped.
            reader.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { found -> waiting.resume(found.printed()) }
                .addOnFailureListener { waiting.resumeWithException(it) }
                .addOnCompleteListener {
                    reader.close()
                    bitmap.recycle()
                }
        }
    }
}

private fun Text.printed(): List<PrintedText> = textBlocks.flatMap { it.lines }.mapNotNull { line ->
    // Clockwise from the top left of the line itself, so a tilted line keeps its true height.
    val corners = line.cornerPoints
    if (corners != null && corners.size == 4) {
        val (topLeft, topRight, bottomRight, bottomLeft) = corners
        fun across(a: Point, b: Point) = hypot((b.x - a.x).toFloat(), (b.y - a.y).toFloat())
        val run = (topRight.x - topLeft.x).toFloat()
        PrintedText(
            text = line.text,
            x = (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4f,
            y = (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4f,
            width = across(topLeft, topRight),
            height = across(topLeft, bottomLeft),
            slope = if (run > 0f) (topRight.y - topLeft.y) / run else 0f,
        )
    } else {
        line.boundingBox?.let { box ->
            PrintedText(
                text = line.text,
                x = box.exactCenterX(),
                y = box.exactCenterY(),
                width = box.width().toFloat(),
                height = box.height().toFloat(),
            )
        }
    }
}
