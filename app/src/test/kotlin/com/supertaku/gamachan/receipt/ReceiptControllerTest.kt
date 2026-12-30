package com.supertaku.gamachan.receipt

import java.lang.reflect.Proxy
import androidx.core.content.FileProvider
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.R
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What happens to the photo, and what waits for the screen. The reader is made up. */
@RunWith(RobolectricTestRunner::class)
class ReceiptControllerTest {

    private val app: GamachanApplication = ApplicationProvider.getApplicationContext()
    private val receipts get() = app.receipts
    private val photo get() = File(app.cacheDir, "camera/receipt.jpg")
    private val chosen get() = File(app.filesDir, "mine.jpg")
    private val lines = listOf(
        PrintedText("ACME MART", 200f, 20f, 200f, 30f),
        PrintedText("TOTAL 125.00", 200f, 80f, 200f, 30f),
    )

    @Before
    fun setUp() {
        receipts.today = { LocalDate.of(2026, 12, 30) }
    }

    // Android's file provider remembers the folder from the first time, and every test has another.
    @Before
    fun forgetFolders() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(null) as MutableMap<String, Any>
        cache.clear()
        if (File.separatorChar == '/') return
        // It looks for "/" between folders, so on Windows it finds no file at all and is stood in for.
        val strategy = Class.forName("androidx.core.content.FileProvider\$PathStrategy")
        cache["${app.packageName}.camera"] = Proxy.newProxyInstance(strategy.classLoader, arrayOf(strategy)) { _, _, file ->
            Uri.parse("content://${app.packageName}.camera/camera/${(file.single() as File).name}")
        }
    }

    // As the camera app would leave it.
    private fun writePhoto() {
        photo.parentFile?.mkdirs()
        photo.writeText("picture")
    }

    private fun await() {
        val end = System.currentTimeMillis() + 10_000
        while (receipts.reading) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
            check(System.currentTimeMillis() < end) { "Still reading" }
        }
    }

    @Test
    fun theCameraIsGivenAPlaceInThePrivateFolderAndAPhotoIsReadThenDeleted() {
        val address = receipts.newPhoto()
        assertEquals("content", address.scheme)
        assertEquals("${app.packageName}.camera", address.authority)
        assertTrue(receipts.awaitingPhoto)
        writePhoto()

        var seen: Uri? = null
        receipts.reader = ReceiptReader {
            seen = it
            lines
        }
        receipts.photoTaken(true)
        assertTrue(receipts.reading)
        await()

        assertEquals(Uri.fromFile(photo), seen)
        assertFalse(photo.exists())
        assertFalse(receipts.awaitingPhoto)
        assertEquals(listOf(125_00L), receipts.done?.receipt?.amounts)
        receipts.opened()
        assertNull(receipts.done)
    }

    @Test
    fun aPhotoThatCannotBeReadIsDeletedToo() {
        writePhoto()
        receipts.reader = ReceiptReader { throw IOException("not a picture") }
        receipts.photoTaken(true)
        await()

        assertFalse(photo.exists())
        assertNotNull(receipts.done)
        assertNull(receipts.done?.receipt)
    }

    @Test
    fun backingOutOfTheCameraLeavesNothing() {
        writePhoto()
        receipts.photoTaken(false)

        assertFalse(photo.exists())
        assertFalse(receipts.reading)
        assertNull(receipts.done)
    }

    @Test
    fun cancellingDeletesThePhotoAndNothingFollows() {
        writePhoto()
        val answer = CompletableDeferred<List<PrintedText>>()
        receipts.reader = ReceiptReader { answer.await() }
        receipts.photoTaken(true)
        receipts.cancel()
        answer.complete(lines)
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }

        assertFalse(photo.exists())
        assertFalse(receipts.reading)
        assertNull(receipts.done)
    }

    @Test
    fun aChosenPictureIsNeverTouched() {
        chosen.writeText("picture")
        receipts.reader = ReceiptReader { lines }
        receipts.chosen(Uri.fromFile(chosen))
        await()
        receipts.cancel()

        assertEquals("picture", chosen.readText())
    }

    @Test
    fun leftoversAreClearedWhenTheAppStarts() {
        writePhoto()
        receipts.start(photoExpected = false)
        assertFalse(photo.exists())
    }

    @Test
    fun aPhotoStillOwedByTheCameraIsKeptOverARestart() {
        writePhoto()
        receipts.start(photoExpected = true)
        assertTrue(photo.exists())
        assertTrue(receipts.awaitingPhoto)
    }

    @Test
    fun aPhoneWithNoCameraAppIsSaidSo() {
        receipts.noCamera()
        assertEquals(R.string.receipt_no_camera, receipts.problem)
        receipts.problemSeen()
        assertNull(receipts.problem)
    }
}
