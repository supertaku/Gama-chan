package com.supertaku.gamachan

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.accounts.AccountScreen
import com.supertaku.gamachan.accounts.AccountsScreen
import com.supertaku.gamachan.accounts.toDetails
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryScreen
import com.supertaku.gamachan.entry.ViewEntryScreen
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.history.HistoryFilter
import com.supertaku.gamachan.history.HistoryScreen
import com.supertaku.gamachan.log.ConfirmScreen
import com.supertaku.gamachan.log.LogBar
import com.supertaku.gamachan.ui.DiscardDialog
import java.time.LocalDate

enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    Home(R.string.tab_home, R.drawable.ic_home),
    Accounts(R.string.tab_accounts, R.drawable.ic_accounts),
    Plan(R.string.tab_plan, R.drawable.ic_plan),
    History(R.string.tab_history, R.drawable.ic_history),
}

@Composable
fun GamachanApp() {
    val activity = LocalActivity.current as ComponentActivity
    val model = remember(activity) { ViewModelProvider(activity)[AppViewModel::class.java] }
    val book by model.book.collectAsState()

    // Kept up here so they are still there after a form is closed.
    var selected by rememberSaveable { mutableStateOf(Tab.Home) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter()) }
    val historyScroll = rememberLazyListState()

    when (val form = model.form) {
        null -> Tabs(
            selected,
            onSelect = { selected = it },
            unsaved = model.line.isNotBlank(),
            onDiscard = { model.type("") },
            logBar = {
                LogBar(
                    line = model.line,
                    utangOnly = model.utangOnly,
                    ready = book != null,
                    onType = model::type,
                    onSend = { model.read() },
                    onForm = { model.open(Form.Entry(EntryDraft(date = LocalDate.now().toEpochDay()))) },
                )
            },
        ) { modifier ->
            val saved = book
            when {
                selected == Tab.Accounts && saved != null -> AccountsScreen(
                    book = saved,
                    onOpen = { model.open(Form.Account(it.toDetails())) },
                    onAdd = { model.open(Form.Account(AccountDetails())) },
                    modifier = modifier,
                )
                selected == Tab.History && saved != null -> HistoryScreen(
                    book = saved,
                    filter = filter,
                    onFilter = { filter = it },
                    scroll = historyScroll,
                    onOpen = { entry ->
                        val draft = entry.toDraft()
                        model.open(if (draft == null) Form.View(entry.transaction.id) else Form.Entry(draft))
                    },
                    modifier = modifier,
                )
                else -> EmptyTab(selected, modifier)
            }
        }
        is Form.Entry -> book?.let {
            EntryScreen(
                draft = form.draft,
                accounts = it.accounts,
                message = model.message,
                onChange = { draft -> model.change(form.copy(draft = draft)) },
                onSave = model::save,
                onDelete = model::delete,
                onClose = model::close,
                unsaved = form.draft != form.start,
            )
        }
        is Form.Confirm -> book?.let {
            ConfirmScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onClose = model::close,
            )
        }
        is Form.View -> book?.let {
            ViewEntryScreen(form.id, it, model.message, onDelete = model::delete, onClose = model::close)
        }
        is Form.Account -> AccountScreen(
            details = form.details,
            message = model.message,
            onChange = { model.change(Form.Account(it)) },
            onSave = model::save,
            onClose = model::close,
        )
    }
}

/** The four tabs, with the log bar within reach of a thumb on all of them. */
@Composable
private fun Tabs(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    /** Something is typed in the log bar, so leaving the app asks first. */
    unsaved: Boolean,
    onDiscard: () -> Unit,
    logBar: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    // Back from another tab returns to Home; back on Home leaves the app.
    BackHandler(enabled = selected != Tab.Home) { onSelect(Tab.Home) }
    BackHandler(enabled = selected == Tab.Home && unsaved) { asking = true }
    if (asking) {
        DiscardDialog(
            onDiscard = {
                asking = false
                onDiscard()
            },
            onKeep = { asking = false },
        )
    }

    Scaffold(
        bottomBar = {
            // With the keyboard up, the bar sits right on it and the tabs make way.
            val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            Column(Modifier.imePadding()) {
                logBar()
                if (!keyboardUp) {
                    NavigationBar {
                        Tab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = tab == selected,
                                onClick = { onSelect(tab) },
                                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                                label = { Text(stringResource(tab.label)) },
                                // Material's default label colour is too faint at this size in light mode.
                                colors = NavigationBarItemDefaults.colors(
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        content(Modifier.padding(innerPadding))
    }
}

/** Home and Plan get their content in a later task. */
@Composable
private fun EmptyTab(tab: Tab, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .testTag("screen_${tab.name}")
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = stringResource(tab.label),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
    }
}
