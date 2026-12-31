package com.supertaku.gamachan

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.files.FileKind
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.files.FilesScreen
import com.supertaku.gamachan.files.ToSave
import com.supertaku.gamachan.guide.GuideScreen
import com.supertaku.gamachan.lock.LockPurpose
import com.supertaku.gamachan.lock.LockScreen
import com.supertaku.gamachan.lock.blankPreview
import com.supertaku.gamachan.settings.Shaking
import com.supertaku.gamachan.settings.Theme
import com.supertaku.gamachan.setup.SetupDraft
import com.supertaku.gamachan.setup.SetupScreen
import com.supertaku.gamachan.ui.LocalDay
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.Sounds
import com.supertaku.gamachan.ui.amountsHidden
import com.supertaku.gamachan.ui.feel
import com.supertaku.gamachan.ui.theme.GamachanTheme
import com.supertaku.gamachan.ui.theme.NightPage
import com.supertaku.gamachan.ui.theme.Page
import com.supertaku.gamachan.ui.theme.ThemeChange
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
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

    private val shaking by lazy { Shaking(this) { if (app.preferences.shake) turnTheme() } }

    private fun saver(kind: FileKind) =
        registerForActivityResult(CreateDocument(kind.mime)) { app.files.saveTo(kind, it) }

    /** The day that is on screen. */
    private var day by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        blankPreview()
        // No password typed here is offered to a password manager.
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if (app.preferences.sounds) app.sounds
        app.lock.look(this)
        app.receipts.start(photoExpected = savedInstanceState?.getBoolean(AWAITING_PHOTO) == true)
        setContent {
            val dark = isDark()
            LaunchedEffect(dark) { followBars(dark) }
            LaunchedEffect(day) {
                while (day == LocalDate.now()) delay(untilTomorrow())
                day = LocalDate.now()
            }
            ThemeChange(dark) { shown ->
                GamachanTheme(shown) {
                    CompositionLocalProvider(LocalSounds provides sounds, LocalDay provides day) {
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
                            // Once by itself, also before the first accounts, and from Settings at any time.
                            files.page == null && (app.guide || !app.preferences.guideSeen) -> {
                                val leave = {
                                    app.preferences.guideSeen = true
                                    app.guide = false
                                }
                                // The widget, which one page of it offers to add, always goes straight to typing.
                                LaunchedEffect(app.quickAdd) {
                                    if (app.quickAdd) if (open.setupFinished) leave() else app.quickAdd = false
                                }
                                GuideScreen(leave)
                            }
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
        }
    }

    // Felt, and heard unless the owner has turned the sounds off.
    private val sounds = Sounds { sound ->
        window.decorView.feel(sound.touch)
        if (app.preferences.sounds) app.sounds.play(sound)
    }

    /** What the owner chose, or what the phone is set to. */
    @Composable
    private fun isDark(): Boolean = when (app.preferences.theme) {
        Theme.PHONE -> isSystemInDarkTheme()
        Theme.LIGHT -> false
        Theme.DARK -> true
    }

    // The phone's own bars and what shows behind the app follow the app, not the phone.
    private fun followBars(dark: Boolean) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(bars, bars)
        window.setBackgroundDrawable((if (dark) NightPage else Page).toArgb().toDrawable())
    }

    // At least a second, so that a clock a little behind is not asked over and over.
    private fun untilTomorrow(): Long {
        val now = LocalDateTime.now()
        return Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis().coerceAtLeast(1_000)
    }

    // A shake turns whatever is on screen now into the other.
    private fun turnTheme() {
        val phone = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = when (app.preferences.theme) {
            Theme.PHONE -> phone
            Theme.LIGHT -> false
            Theme.DARK -> true
        }
        sounds.play(Sound.THEME)
        // Back at the phone's own look, the app follows the phone again.
        app.preferences.theme = if (dark != phone) Theme.PHONE else if (dark) Theme.LIGHT else Theme.DARK
    }

    override fun onResume() {
        super.onResume()
        shaking.start()
    }

    override fun onPause() {
        shaking.stop()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(AWAITING_PHOTO, app.receipts.awaitingPhoto)
    }

    override fun onStart() {
        super.onStart()
        // The app may have been left open since yesterday.
        day = LocalDate.now()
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
