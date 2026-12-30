package com.supertaku.gamachan.receipt

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.R
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picture that has been gone through: what was made of it, or null when it could not be read. */
class ReadPicture(val receipt: Receipt?)

/**
 * From the camera or a chosen picture to what the form is filled with. It belongs to the app rather than to a
 * screen, so that a trip to the camera, the lock in between or a rotation loses nothing. Nothing here is saved:
 * the photo is deleted once read, and its text is forgotten. All of it is called on the main thread.
 */
class ReceiptController(private val app: GamachanApplication) {
    var reader: ReceiptReader = MlKitReader(app)
    var today: () -> LocalDate = LocalDate::now
    private val camera = CameraFiles(app)

    var reading by mutableStateOf(false)
        private set

    /** Waits here until the screen has opened the form for it. */
    var done by mutableStateOf<ReadPicture?>(null)
        private set

    /** Something to say plainly, such as that there is no camera app. */
    @get:StringRes
    var problem by mutableStateOf<Int?>(null)
        private set

    /** The camera app is open, or was when Android closed this app behind it. */
    var awaitingPhoto = false
        private set

    private var job: Job? = null

    // Tells one reading from the next, so that a cancelled one changes nothing.
    private var turn = 0
    private var started = false

    /**
     * Once in the life of the app: clears what an earlier run left behind. Not when [photoExpected], which is
     * when Android closed the app while the camera was open, and the photo is about to be handed over.
     */
    fun start(photoExpected: Boolean) {
        if (started) return
        started = true
        if (photoExpected) awaitingPhoto = true else camera.clear()
    }

    /** Where the camera app is to write the photo. */
    fun newPhoto(): Uri {
        stop()
        awaitingPhoto = true
        return camera.fresh()
    }

    /** The camera app's answer. [taken] is false when the owner backed out. */
    fun photoTaken(taken: Boolean) {
        awaitingPhoto = false
        if (taken) read(Uri.fromFile(camera.photo)) else camera.clear()
    }

    /** The photo picker's answer. The picture stays as it is, wherever it is. */
    fun chosen(picture: Uri?) {
        if (picture != null) read(picture)
    }

    fun cancel() {
        stop()
        camera.clear()
    }

    fun noCamera() {
        awaitingPhoto = false
        camera.clear()
        problem = R.string.receipt_no_camera
    }

    fun noPicker() {
        problem = R.string.receipt_no_picker
    }

    fun problemSeen() {
        problem = null
    }

    /** The form is open. */
    fun opened() {
        done = null
    }

    private fun stop() {
        turn++
        job?.cancel()
        job = null
        reading = false
        done = null
    }

    private fun read(picture: Uri) {
        stop()
        problem = null
        val mine = turn
        val day = today()
        reading = true
        job = app.saving.launch(Dispatchers.Main) {
            val receipt = withContext(Dispatchers.Default) {
                try {
                    understand(reader.read(picture), day)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Not a picture, gone, or the reader gave up: all the same to the owner.
                    null
                } catch (e: OutOfMemoryError) {
                    null
                }
            }
            if (mine != turn) return@launch
            camera.clear()
            done = ReadPicture(receipt)
            reading = false
        }
    }
}
