package com.supertaku.gamachan.files

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The files the owner picks with Android's file picker. */
interface Documents {
    /** Returns only once the file holds exactly [bytes]. Throws [IOException] or [SecurityException]. */
    fun write(uri: Uri, bytes: ByteArray)

    /** Up to [most] bytes, and one more if there is more than that. */
    fun read(uri: Uri, most: Int): ByteArray
}

class PickedDocuments(private val resolver: ContentResolver) : Documents {

    override fun write(uri: Uri, bytes: ByteArray) {
        open(uri).use {
            it.write(bytes)
            it.flush()
        }
        // Read back: a full disk, or an older and longer file that was not cut, shows here.
        if (!read(uri, bytes.size).contentEquals(bytes)) throw IOException("The file does not hold what was written")
    }

    // "wt" empties an existing file first. Plain "w" does not always, and not every app offers "wt".
    private fun open(uri: Uri): OutputStream {
        val emptied = try {
            resolver.openOutputStream(uri, "wt")
        } catch (e: Exception) {
            null
        }
        return emptied ?: resolver.openOutputStream(uri, "w") ?: throw IOException("The file cannot be written")
    }

    override fun read(uri: Uri, most: Int): ByteArray {
        val input = resolver.openInputStream(uri) ?: throw IOException("The file cannot be read")
        return input.use { it.readUpTo(most + 1) }
    }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val all = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (all.size() < limit) {
            val count = read(buffer, 0, minOf(buffer.size, limit - all.size()))
            if (count < 0) break
            all.write(buffer, 0, count)
        }
        return all.toByteArray()
    }
}
