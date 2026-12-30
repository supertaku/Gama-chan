package com.supertaku.gamachan.receipt

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Its own class, so that no library's file provider can be merged into this one. */
class CameraFileProvider : FileProvider()

// res/xml/camera_paths.xml names the same folder.
private const val FOLDER = "camera"
private const val PHOTO = "receipt.jpg"

/**
 * Where the phone's camera app writes the photo of a receipt: one file in a private folder of the cache, kept
 * only until it has been read.
 */
class CameraFiles(private val context: Context) {
    private val folder get() = File(context.cacheDir, FOLDER)

    val photo: File get() = File(folder, PHOTO)

    /** An empty place for a new photo, as an address the camera app can be given. */
    fun fresh(): Uri {
        clear()
        folder.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.camera", photo)
    }

    /** Takes away whatever is in the folder. Only ever this folder: a picture the owner chose is not in it. */
    fun clear() {
        folder.listFiles()?.forEach { it.delete() }
    }
}
