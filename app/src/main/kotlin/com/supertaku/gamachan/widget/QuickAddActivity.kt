package com.supertaku.gamachan.widget

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.AddButton
import com.supertaku.gamachan.AppViewModel
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.Door
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.MainActivity
import com.supertaku.gamachan.PLUS_INSET
import com.supertaku.gamachan.R
import com.supertaku.gamachan.Snack
import com.supertaku.gamachan.SnackFor
import com.supertaku.gamachan.count.OverspendingSheet
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.hasMoneyAccount
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.hideAmounts
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.lock.blankPreview
import com.supertaku.gamachan.log.ConfirmScreen
import com.supertaku.gamachan.log.LogBar
import com.supertaku.gamachan.moving
import com.supertaku.gamachan.remind.Reminders
import com.supertaku.gamachan.settings.isDark
import com.supertaku.gamachan.ui.DiscardDialog
import com.supertaku.gamachan.ui.LocalSheetBefore
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.ScreenSounds
import com.supertaku.gamachan.ui.Shade
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.amountsHidden
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.theme.GamachanTheme
import com.supertaku.gamachan.ui.theme.SettleEasing
import java.time.LocalDate
import kotlinx.coroutines.flow.onEach

/** What the typing bar over the home screen hands on to the app, which opens it once it is unlocked. */
sealed interface Asked {
    data class Open(val form: Form) : Asked

    data object TakePhoto : Asked

    data object ChoosePicture : Asked
}

/**
 * What the widget opens: a bar to type in, over the home screen, and "Saved" with Undo. A line that is not clear has
 * its card to check in between.
 * With the app lock on it saves without unlocking, so it shows only what was typed and the names of accounts,
 * categories and budgets. All else is in the app itself, which asks to be unlocked as ever.
 */
class QuickAddActivity : ComponentActivity() {
    private val app get() = application as GamachanApplication

    /** One of its own, so that nothing open in the app is touched. */
    private val model by viewModels<AppViewModel>()

    // The home screen is not covered any more while "Saved" is showing.
    private var letsThrough = false

    private val sounds by lazy { ScreenSounds(window, app.preferences) { app.sounds } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        blankPreview()
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        app.lock.look(this)
        setContent {
            val gates = remember { app.store.gate.onEach { amountsHidden = it.hideAmounts } }
            val gate by gates.collectAsState(initial = null)
            val open = gate ?: return@setContent
            GamachanTheme(app.preferences.isDark()) {
                CompositionLocalProvider(LocalSounds provides sounds, LocalSheetBefore provides true) {
                    if (open.setupFinished) {
                        Bar(locked = open.appLock && app.lock.phoneSecured)
                    } else {
                        LaunchedEffect(Unit) { openApp(null) }
                    }
                }
            }
        }
    }

    @Composable
    private fun Bar(locked: Boolean) {
        val book by model.book.collectAsState()
        LaunchedEffect(book) { book?.let { Reminders.schedule(applicationContext, it) } }
        // There is nothing to record with yet, so the app opens, where the first account is added.
        if (book?.hasMoneyAccount() == false) {
            LaunchedEffect(Unit) { openApp(Asked.Open(Form.Account(AccountDetails()))) }
            return
        }

        val form = model.form
        val snack = model.snack
        // Undone, or the few seconds are over: there is nothing left to show.
        var said by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(snack) {
            if (snack != null) {
                said = true
                letThrough()
            } else if (said) {
                finish()
            }
        }
        LaunchedEffect((snack as? Snack.Saved)?.number) {
            val saved = snack as? Snack.Saved ?: return@LaunchedEffect
            sounds.play(model.done?.sound ?: Sound.SAVED)
            // Which bill this may have been is a question for the app.
            if (locked) app.preferences.toAsk += saved.changes.filterIsInstance<Change>().filter { it.isNew }.map { it.id }
        }
        when {
            snack != null -> SnackFor(
                snack,
                onUndo = model::undo,
                onDismiss = model::dismiss,
                modifier = Modifier.navigationBarsPadding().padding(top = 24.dp, bottom = 24.dp),
                quiet = locked,
            )
            said -> Unit
            form is Form.Confirm -> book?.let {
                ConfirmScreen(
                    form = form,
                    book = it,
                    message = model.message?.let { if (locked) model.quietMessage else it },
                    onChange = model::change,
                    onSave = model::save,
                    onClose = {
                        model.close()
                        finish()
                    },
                    onFields = if (locked) { cards -> openApp(Asked.Open(cards.copy(elsewhere = true))) } else null,
                )
            }
            // Over a locked phone nothing of the records is shown, so the balance is typed in the app.
            form is Form.Overspending && locked -> LaunchedEffect(Unit) {
                val under = form.under
                openApp(Asked.Open(if (under is Form.Confirm) form.copy(under = under.copy(elsewhere = true)) else form))
            }
            form is Form.Overspending -> book?.let {
                OverspendingSheet(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
            }
            else -> Typing(book, locked)
        }
    }

    @Composable
    private fun Typing(book: Book?, locked: Boolean) {
        var asking by rememberSaveable { mutableStateOf(false) }
        var typing by remember { mutableStateOf(true) }
        var up by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { up = true }
        val shade = moving(up, 250, SettleEasing, "shade")
        val unfolded = moving(up, 500, SettleEasing, "unfolded")
        val close = { if (model.typed.text.isBlank()) finish() else asking = true }

        BackHandler(onBack = close)
        if (asking) {
            DiscardDialog(
                onDiscard = {
                    model.type("")
                    finish()
                },
                onKeep = { asking = false },
            )
        }
        val closing = stringResource(R.string.close)
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Shade, alpha = shade()) }
                    .clickable(remember { MutableInteractionSource() }, null, onClick = heard(Sound.CLOSE, close))
                    .semantics { contentDescription = closing }
                    .testTag("outside"),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 12.dp)
                    .testTag("quick_add"),
            ) {
                LogBar(
                    typed = model.typed,
                    book = book,
                    onType = model::type,
                    onToggle = model::toggle,
                    onSend = { model.read(quiet = locked); model.asking == null },
                    onLoan = {
                        // Forgotten here, or the line would still be there the next time.
                        model.type("")
                        openApp(Asked.Open(Form.Entry(EntryDraft(date = LocalDate.now().toEpochDay(), type = EntryType.LOAN), door = Door.LOAN)))
                    },
                    asking = model.asking,
                    onClose = ::finish,
                    unfolded = unfolded,
                    ready = typing,
                    onReady = { typing = false },
                    onTakePhoto = { openApp(Asked.TakePhoto) },
                    onChoosePicture = { openApp(Asked.ChoosePicture) },
                    // What was bought before is not for the home screen.
                    offersUsual = false,
                    namesOnly = locked,
                )
                AddButton(
                    open = true,
                    onClick = close,
                    // At the left end of the bar, where it is in the app.
                    moved = { wide, _, _ -> Offset(PLUS_INSET.toPx() - wide / 2f, 0f) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    /** Leaves only a strip for "Saved" at the bottom. A touch anywhere else closes it at once. */
    private fun letThrough() {
        if (letsThrough) return
        letsThrough = true
        window.addFlags(LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (letsThrough && event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            finish()
            return true
        }
        sounds.touched(event)
        return super.dispatchTouchEvent(event)
    }

    // Brought forward as its icon would, so whatever was open there is kept and the app lock stands as ever.
    private fun openApp(asked: Asked?) {
        if (asked != null) app.asked = asked
        startActivity(
            Intent.makeMainActivity(ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    override fun onStop() {
        super.onStop()
        // What was typed and not saved waits for the next tap on the widget. Nothing else is worth keeping.
        val typed = model.form != null || model.typed.text.isNotBlank()
        if (!isChangingConfigurations && !typed) finish()
    }
}
