package com.supertaku.gamachan.home

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.supertaku.gamachan.Answer
import com.supertaku.gamachan.R
import com.supertaku.gamachan.count.BackCard
import com.supertaku.gamachan.count.CoinCountCard
import com.supertaku.gamachan.count.backAfterGap
import com.supertaku.gamachan.count.coinCountOffered
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.hasMoneyAccount
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.files.BackupLine
import com.supertaku.gamachan.files.backupDue
import com.supertaku.gamachan.history.EntryRow
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.history.describe
import com.supertaku.gamachan.history.signed
import com.supertaku.gamachan.mascot.DayMascot
import com.supertaku.gamachan.mascot.isQuiet
import com.supertaku.gamachan.plan.BillOffers
import com.supertaku.gamachan.plan.ComingRows
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.PayRow
import com.supertaku.gamachan.plan.Unasked
import com.supertaku.gamachan.plan.Unconnected
import com.supertaku.gamachan.plan.expectedPay
import com.supertaku.gamachan.plan.latePaydays
import com.supertaku.gamachan.plan.listed
import com.supertaku.gamachan.plan.paydayTomorrow
import com.supertaku.gamachan.plan.unconnected
import com.supertaku.gamachan.ui.Button
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.amountsHidden
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.longDay
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.playedByPress
import com.supertaku.gamachan.ui.rise
import java.time.LocalDate

/** The first tab: Gama-chan, what is safe to spend, what is due next, and what was recorded today. */
@Composable
fun HomeScreen(
    /** Null while the database is being read. */
    book: Book?,
    /** An entry from the widget that may have paid a bill. */
    unasked: Unasked?,
    onTie: (Long, Confirms) -> Unit,
    onNotTied: (Long) -> Unit,
    onSettings: () -> Unit,
    /** Covers up every amount, or shows them again. */
    onHide: (Boolean) -> Unit,
    onAddPayDate: () -> Unit,
    onPayday: (Payday) -> Unit,
    onDue: (Due) -> Unit,
    onOpen: (Entry) -> Unit,
    /** What Gama-chan has to say to the last save, if he has not yet. */
    answer: Answer?,
    /** A coin is on its way to Gama-chan, who has to be in view for it. */
    coming: Boolean,
    onAnswered: (Int) -> Unit,
    /** The bar for typing entries is open. */
    typing: Boolean,
    /** What Gama-chan noticed and when he said it last, by key. */
    noticed: () -> Map<String, Long>,
    onNoticed: (String, LocalDate) -> Unit,
    onCount: () -> Unit,
    onSkipCount: () -> Unit,
    onRetype: () -> Unit,
    onSkipGap: () -> Unit,
    onBackUp: () -> Unit,
    /** Opens the steps for setting up, or never offers them again. */
    onSteps: () -> Unit,
    onNoSteps: () -> Unit,
    /** Opens the form of something that has no account, to pick one. */
    onPickAccount: (Unconnected) -> Unit,
    /** The app lock is on, but the phone has no screen lock to ask with. */
    lockPaused: Boolean,
    /** Left free before the first row and after the last, for the phone's bar and the tabs. */
    top: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val today = currentDay()
    val scroll = rememberScrollState()
    LaunchedEffect(coming) { if (coming) scroll.scrollTo(0) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .testTag("screen_Home")
            .padding(start = 20.dp, top = top, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val home = remember(book, today) { book?.home(today) }
        val back = remember(book, today) { book?.backAfterGap(today) == true }
        // Over the card below, on which its shadow falls. Gama-chan sits right on the purse.
        Column(Modifier.zIndex(1f)) {
            Header(today, onSettings, onHide)
            // Said here, so that nobody goes on thinking the app is locked.
            if (lockPaused) {
                Text(
                    stringResource(R.string.lock_paused),
                    Modifier.testTag("lock_paused"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (book != null && home != null) {
                DayMascot(book, home, today, answer, onAnswered, back, typing, noticed, onNoticed, Modifier.zIndex(1f))
                SafeToSpendCard(home, today, onAddPayDate, Modifier.rise(0))
            }
        }
        if (book != null && home != null) {
            val steps = book.settings.setupStep != null
            if (back) {
                BackCard(onRetype, onSkipGap, Modifier.rise(1))
            } else if (unasked != null) {
                UnaskedCard(unasked, book, today, onTie, onNotTied, Modifier.rise(1))
            } else if (steps) {
                StepsCard(onSteps, onNoSteps, Modifier.rise(1))
            }
            // Never put off: without an account it gets nothing on payday.
            val loose = remember(book, today) { book.unconnected(today) }
            if (loose.isNotEmpty() && !steps && book.hasMoneyAccount()) NoAccountCard(loose, { onPickAccount(loose.first()) }, Modifier.rise(1))
            Contents(book, home, today, onPayday, onDue, onOpen)
            // One offer at a time: the line about a backup waits for these cards.
            if (!back && unasked == null && !steps) {
                if (remember(book, today) { book.coinCountOffered(today) }) {
                    CoinCountCard(onCount, onSkipCount, Modifier.rise(2))
                } else if (remember(book, today) { book.backupDue(today) }) {
                    BackupLine(never = book.settings.lastBackupOn == null, onBackUp, Modifier.rise(2))
                }
            }
        }
    }
}

/** The app is still new: where setting it up is explained. */
@Composable
private fun StepsCard(onGo: () -> Unit, onNo: () -> Unit, modifier: Modifier) {
    FloatingCard(modifier.testTag("setup_steps")) {
        CardHeading(stringResource(R.string.steps_title))
        Text(stringResource(R.string.steps_note), Modifier.padding(bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onGo, Modifier.heightIn(min = 48.dp).testTag("steps_go")) {
                Text(stringResource(R.string.steps_go))
            }
            TextButton(onNo, Modifier.heightIn(min = 48.dp).testTag("steps_no"), sound = Sound.CLOSE) {
                Text(stringResource(R.string.steps_no))
            }
        }
    }
}

/** A bill, an installment or a goal is without an account. Goes on to the next one until each has its own. */
@Composable
private fun NoAccountCard(loose: List<Unconnected>, onPick: () -> Unit, modifier: Modifier) {
    FloatingCard(modifier.testTag("no_account")) {
        CardHeading(stringResource(R.string.no_account))
        Text(
            pluralStringResource(R.plurals.no_account_note, loose.size, listed(loose.map { it.name })),
            Modifier.padding(bottom = 10.dp),
        )
        Button(onPick, Modifier.heightIn(min = 48.dp).testTag("no_account_pick")) {
            Text(stringResource(R.string.no_account_pick, loose.first().name))
        }
    }
}

/** Asks about an entry that was saved from the widget while the app was locked. */
@Composable
private fun UnaskedCard(
    unasked: Unasked,
    book: Book,
    today: LocalDate,
    onTie: (Long, Confirms) -> Unit,
    onNotTied: (Long) -> Unit,
    modifier: Modifier,
) {
    val resources = LocalResources.current
    val id = unasked.entry.transaction.id
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val words = describe(resources, unasked.entry, names, today)
    FloatingCard(modifier.testTag("unasked")) {
        CardHeading(stringResource(R.string.unasked_title))
        Text(stringResource(R.string.unasked_note, words.title, words.amount), Modifier.padding(bottom = 10.dp))
        BillOffers(unasked.draft, null, book, "unasked_", titled = false) { if (it != null) onTie(id, it) }
        TextButton({ onNotTied(id) }, Modifier.heightIn(min = 48.dp).testTag("unasked_no")) {
            Text(stringResource(R.string.unasked_no))
        }
    }
}

@Composable
private fun Contents(
    book: Book,
    home: Home,
    today: LocalDate,
    onPayday: (Payday) -> Unit,
    onDue: (Due) -> Unit,
    onOpen: (Entry) -> Unit,
) {
    val looks = remember(book) { book.looks() }
    if (remember(book, today) { book.isQuiet(today) }) FirstThings(Modifier.rise(1))

    FloatingCard(Modifier.rise(1)) {
        CardHeading(stringResource(R.string.next_due))
        // Pay that has come, or should have, is confirmed first.
        remember(book, today) { book.latePaydays(today) }.forEach { late ->
            val note = stringResource(if (late.date == today) R.string.pay_due_today else R.string.pay_late)
            PayRow(late, note, book.expectedPay(), today, "home_payday_${late.scheduled.toEpochDay()}") { onPayday(late) }
        }
        remember(book, today) { book.paydayTomorrow(today) }?.let { next ->
            PayRow(next, stringResource(R.string.pay_tomorrow), book.expectedPay(), today, "home_payday_tomorrow") { onPayday(next) }
        }
        ComingRows(home.dues, looks, today, onDue, inDays = true)
    }

    FloatingCard(Modifier.rise(2)) {
        val resources = LocalResources.current
        val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
        CardHeading(stringResource(R.string.today), home.total?.signed(), "today_total")
        if (home.entries.isEmpty()) {
            val none = if (book.done.isEmpty()) R.string.today_first else R.string.today_empty
            Text(stringResource(none), Modifier.padding(bottom = 8.dp).testTag("today_empty"))
        }
        home.entries.forEach { entry ->
            val id = entry.transaction.id
            key(id) {
                EntryRow(entry, describe(resources, entry, names, today), looks, "today_$id") { onOpen(entry) }
            }
        }
    }
}

@Composable
private fun Header(today: LocalDate, onSettings: () -> Unit, onHide: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            longDay(today),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        val sounds = LocalSounds.current
        val eye = remember { MutableInteractionSource() }
        val hidden = amountsHidden
        IconButton(
            {
                sounds.play(Sound.EYE)
                onHide(!hidden)
            },
            Modifier.offset(x = 10.dp).size(48.dp).testTag("hide_amounts"),
            interactionSource = eye,
        ) {
            LiveIcon(
                if (hidden) LiveIcons.EyeShut else LiveIcons.Eye,
                playedByPress(eye),
                MaterialTheme.colorScheme.onSurfaceVariant,
                description = stringResource(if (hidden) R.string.amounts_show else R.string.amounts_hide),
            )
        }
        val touch = remember { MutableInteractionSource() }
        IconButton(
            {
                sounds.play(Sound.SETTINGS)
                onSettings()
            },
            // The icon, not the round button, lines up with the cards.
            Modifier.offset(x = 10.dp).size(48.dp).testTag("settings"),
            interactionSource = touch,
        ) {
            LiveIcon(
                LiveIcons.Settings,
                playedByPress(touch),
                MaterialTheme.colorScheme.onSurfaceVariant,
                description = stringResource(R.string.settings),
            )
        }
    }
}

/** What to pay for first, while Gama-chan is quiet: safe to spend has stayed below zero for two paydays. */
@Composable
private fun FirstThings(modifier: Modifier) {
    FloatingCard(modifier.testTag("first_things")) {
        CardHeading(stringResource(R.string.first_title))
        stringArrayResource(R.array.first_things).forEach {
            Text(it, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
