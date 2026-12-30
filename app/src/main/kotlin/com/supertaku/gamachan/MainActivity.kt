package com.supertaku.gamachan

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.files.FileKind
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.files.FilesScreen
import com.supertaku.gamachan.files.ToSave
import com.supertaku.gamachan.lock.LockPurpose
import com.supertaku.gamachan.lock.LockScreen
import com.supertaku.gamachan.lock.blankPreview
import com.supertaku.gamachan.setup.SetupDraft
import com.supertaku.gamachan.setup.SetupScreen
import com.supertaku.gamachan.ui.amountsHidden
import com.supertaku.gamachan.ui.theme.GamachanTheme
import java.time.LocalDate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

// Saved over a restart of the app: whether the camera app still owes a photo. Nothing of the photo itself.
private const val AWAITING_PHOTO = "awaiting_photo"

class MainActivity : ComponentActivity() {
    private val app get() = application as GamachanApplication

    // Android's own file picker. Registered here, not in a screen, so that an answer finds its way back even
    // after the lock or a rotation has taken the screen down.
    private val openBackup = registerForActivityResult(OpenDocument()) { app.files.opened(it) }
    private val saveBackup = saver(FileKind.BACKUP)
    private val saveCsv = saver(FileKind.CSV)
    private val saveJson = saver(FileKind.JSON)

    // The phone's camera app and Android's photo picker, for a receipt. Neither needs a permission.
    // Registered here for the same reason as the file picker.
    private val takePhoto = registerForActivityResult(TakePicture()) { app.receipts.photoTaken(it) }
    private val choosePicture = registerForActivityResult(PickVisualMedia()) { app.receipts.chosen(it) }

    // The phone's screen lock on a screen of its own, for when its fingerprint question cannot be shown.
    private val confirmLock = registerForActivityResult(StartActivityForResult()) {
        app.lock.answered(it.resultCode == RESULT_OK)
    }

    private fun saver(kind: FileKind) =
        registerForActivityResult(CreateDocument(kind.mime)) { app.files.saveTo(kind, it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        blankPreview()
        // No password typed here is offered to a password manager.
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        app.lock.look(this)
        app.receipts.start(photoExpected = savedInstanceState?.getBoolean(AWAITING_PHOTO) == true)
        setContent {
            GamachanTheme {
                // Kept here, above the loading step, so it is restored at once after a rotation.
                var draft by rememberSaveable { mutableStateOf(SetupDraft()) }
                // Whether amounts are hidden is noted before anything that shows one is drawn.
                val gates = remember { app.store.gate.onEach { amountsHidden = it.hideAmounts } }
                // Null while the database is being read, so setup does not flash on every start.
                val gate by gates.collectAsState(initial = null)

                val files = app.files
                val restores = files.restores
                LaunchedEffect(restores) {
                    ViewModelProvider(this@MainActivity)[AppViewModel::class.java].follow(restores)
                }
                // Keeps what a screen remembers while another is over it. After a restore it starts over.
                val screens = rememberSaveableStateHolder()

                val open = gate
                val lock = app.lock
                // With the lock off the app is open, so turning it on does not shut the owner out at once.
                LaunchedEffect(open?.appLock, lock.unlocked) {
                    if (open != null && !open.appLock) lock.open()
                }
                when {
                    open == null -> Surface(Modifier.fillMaxSize()) {}
                    // Before everything else: while locked nothing of the records is even built.
                    lock.locks(open.appLock) -> LockScreen(
                        asking = lock.asking != null,
                        onUnlock = { askLock(LockPurpose.UNLOCK) },
                    )
                    files.page != null -> {
                        // No log bar here: a press of the widget is let go rather than kept for later.
                        SideEffect { app.quickAdd = false }
                        FilesScreen(
                            files,
                            open.lastBackupOn,
                            onChooseSave = ::chooseSave,
                            onChooseOpen = ::chooseOpen,
                        )
                    }
                    !open.setupFinished -> {
                        SideEffect { app.quickAdd = false }
                        SetupScreen(
                            draft = draft,
                            onChange = { draft = it },
                            onFinish = {
                                val typed = draft
                                app.saving.launch {
                                    app.store.finishSetup(typed.newAccounts(), typed.paySchedule(), LocalDate.now())
                                }
                            },
                            onRestore = { files.show(FilesPage.RESTORE) },
                        )
                    }
                    else -> screens.SaveableStateProvider("app-$restores") {
                        GamachanApp(
                            onLock = ::setLock,
                            lockPaused = open.appLock && !lock.phoneSecured,
                            onTakePhoto = ::takeReceiptPhoto,
                            onChoosePicture = ::chooseReceiptPicture,
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(AWAITING_PHOTO, app.receipts.awaitingPhoto)
    }

    override fun onStart() {
        super.onStart()
        app.lock.back()
        app.lock.look(this)
    }

    override fun onStop() {
        app.lock.left()
        super.onStop()
    }

    private fun askLock(purpose: LockPurpose) {
        app.lock.ask(this, purpose, getString(purpose.title)) { screen ->
            try {
                confirmLock.launch(screen)
            } catch (e: ActivityNotFoundException) {
                app.lock.answered(false)
            }
        }
    }

    // Turning the lock on or off asks first. Without a screen lock there is nothing to ask with: the lock
    // cannot be turned on, and one left on can be turned off.
    private fun setLock(on: Boolean) {
        app.lock.look(this)
        when {
            app.lock.phoneSecured -> askLock(if (on) LockPurpose.TURN_ON else LockPurpose.TURN_OFF)
            !on -> app.lock.turnOff()
        }
    }

    private fun chooseSave(file: ToSave) = when (file.kind) {
        FileKind.BACKUP -> pick(saveBackup, file.name)
        FileKind.CSV -> pick(saveCsv, file.name)
        FileKind.JSON -> pick(saveJson, file.name)
    }

    // Backup files have no kind that Android knows, so every file is shown.
    private fun chooseOpen() = pick(openBackup, arrayOf("*/*"))

    private fun takeReceiptPhoto() {
        try {
            takePhoto.launch(app.receipts.newPhoto())
        } catch (e: ActivityNotFoundException) {
            app.receipts.noCamera()
        }
    }

    private fun chooseReceiptPicture() {
        try {
            choosePicture.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (e: ActivityNotFoundException) {
            app.receipts.noPicker()
        }
    }

    private fun <T> pick(launcher: ActivityResultLauncher<T>, input: T) {
        try {
            launcher.launch(input)
        } catch (e: ActivityNotFoundException) {
            app.files.noPicker()
        }
    }
}
