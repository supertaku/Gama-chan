package com.supertaku.gamachan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Store
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val FORM = "form"

/**
 * What the tabs show and the form that is open. It outlives a rotation, so a save that is under way
 * is still known afterwards and cannot be started again.
 */
class AppViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as GamachanApplication

    /** Null while the database is being read. */
    val book: StateFlow<Book?> = app.store.book.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var form by mutableStateOf<Form?>(saved[FORM])
        private set

    /** Why the last save or delete was refused. */
    var message by mutableStateOf<String?>(null)
        private set

    private var busy = false

    fun open(next: Form) = show(next)

    fun close() {
        if (!busy) show(null)
    }

    /** What was typed. Ignored during the moment a save takes, so it cannot be lost. */
    fun change(next: Form) {
        if (!busy) {
            form = next
            saved[FORM] = next
        }
    }

    fun save() {
        when (val open = form) {
            is Form.Entry -> write { open.draft.save(it) }
            is Form.Account -> write { open.details.save(it) }
            is Form.View, null -> {}
        }
    }

    fun delete(id: Long) {
        if (form != null) write { it.delete(id) }
    }

    private fun show(next: Form?) {
        form = next
        saved[FORM] = next
        message = null
    }

    // [busy] is set before anything is started, so a second tap does nothing.
    private fun write(action: (Store) -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            // Started in the app's scope: it must finish even if the screen is closed.
            val refusal = app.saving.async {
                try {
                    action(app.store)
                    null
                } catch (e: IllegalArgumentException) {
                    e.message.orEmpty()
                }
            }.await()
            busy = false
            if (refusal == null) show(null) else message = refusal
        }
    }
}
