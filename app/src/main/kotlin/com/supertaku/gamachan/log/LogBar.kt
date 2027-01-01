package com.supertaku.gamachan.log

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.leftText
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.history.category
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.DropdownMenuItem
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.PESO
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.floatingBar
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.playedByPress
import com.supertaku.gamachan.ui.playedWhen
import com.supertaku.gamachan.ui.popIn
import kotlinx.coroutines.flow.first

private val ButtonShape = RoundedCornerShape(16.dp)

/**
 * "Log anything": type an entry and send it to be saved, or checked when it is not clear. The + that opened it stands at its left end as the
 * × that closes it, and the camera fills in a form from a receipt. Enter starts a new line, for another entry.
 *
 * Over the field it says what to type next, or what is missing from a line that was sent. A row above the bar offers
 * names to tap in place of typing them: the three ways a line can start, a budget or a goal, and then an account. Once
 * the line is whole it has the words that were understood, each to be tapped to make it plain text. They are
 * highlighted in the field too.
 */
@Composable
fun LogBar(
    typed: Typed,
    /** Null while the database is being read. */
    book: Book?,
    onType: (String) -> Unit,
    onToggle: (Span) -> Unit,
    /** Says whether the line went out. If not, [asking] says what is missing, and the bar stays as it is. */
    onSend: () -> Boolean,
    onLoan: () -> Unit,
    asking: Asking? = null,
    /** The keyboard was put away with nothing typed. */
    onClose: () -> Unit = {},
    /** How far the bar has unfolded from under the +, from 0 to 1. */
    unfolded: () -> Float = { 1f },
    /** It was just opened: take the cursor and bring the keyboard up. */
    ready: Boolean = false,
    onReady: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onChoosePicture: () -> Unit = {},
    /** Usual entries are offered while nothing is typed. */
    offersUsual: Boolean = true,
    /** Over a locked phone: a suggestion says nothing of how much there is. */
    namesOnly: Boolean = false,
) {
    val typingField = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val inFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ready, inFront) {
        if (!ready) return@LaunchedEffect
        // The field can take the cursor only once it has been laid out. The bar is let unfold a little first.
        withFrameNanos {}
        snapshotFlow { unfolded() }.first { it > 0.6f }
        typingField.requestFocus()
        // The keyboard comes up only for the window in front, so this runs again when it is.
        if (inFront) {
            keyboard?.show()
            onReady()
        }
    }

    val focus = LocalFocusManager.current
    val sounds = LocalSounds.current
    var focused by remember { mutableStateOf(false) }

    // Closing the keyboard closes the bar, unless there is something in it still to be sent.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var keyboardWasUp by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardUp) {
        if (keyboardWasUp && !keyboardUp && focused) {
            focus.clearFocus()
            if (typed.text.isBlank()) onClose()
        }
        keyboardWasUp = keyboardUp
    }

    val today = currentDay()
    val usual = remember(book, today) {
        // One with a hidden category is not offered: that is what hiding it means.
        val hidden = book?.accounts.orEmpty().filter { it.hidden }.map { it.id }.toSet()
        val open = book?.goalsToAdd().orEmpty().map { it.id }
        val amounts = book?.entries.orEmpty().associate { it.transaction.id to (it.transaction.event as? Event.Income)?.amount }
        // All of it, or it was pay that was split.
        val addedTo = book?.plans?.goalMoves.orEmpty()
            .filter { it.goalId in open && it.transactionId != null && amounts[it.transactionId] == it.amount }
            .associate { checkNotNull(it.transactionId) to it.goalId }
        usualEntries(book?.entries.orEmpty().filter { it.transaction.event.category()?.id !in hidden }, today, addedTo)
            .mapNotNull { draft -> book?.lineFor(draft, today)?.let { draft to it } }
    }
    // Its own, as only this knows where the cursor is. A text changed elsewhere has the cursor at its end.
    var field by remember { mutableStateOf(TextFieldValue(typed.text, TextRange(typed.text.length))) }
    val shown = if (field.text == typed.text) field else TextFieldValue(typed.text, TextRange(typed.text.length))
    val guide = remember(typed, book, today) { book?.guide(typed, today) ?: Guide(Step.START) }
    // Spaces after the cursor are not words: what comes next is still offered.
    val understood = understood(typed, book, atEnd = shown.text.drop(shown.selection.end).isBlank(), places = asking?.ask in PLACES)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (guide.step == Step.START && book != null) {
            ChipRow {
                if (asking?.ask == Ask.LOAN || asking == null && guide.loan) {
                    StartChip(null, stringResource(R.string.loan_new), "start_loan", 0) {
                        focus.clearFocus()
                        onLoan()
                    }
                }
                StartChips(typed, guide, onType)
                if (offersUsual && typed.text.isBlank()) usual.forEachIndexed { index, (draft, line) ->
                    val (short, whole) = usualLabel(draft, book.accounts)
                    Box(
                        Modifier
                            .popIn(index + STARTS.size)
                            .floating(CircleShape)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                sounds.play(Sound.CHOOSE)
                                onType(line)
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp)
                            .semantics { contentDescription = whole }
                            .testTag("usual_$index"),
                        contentAlignment = Alignment.Center,
                    ) { Text(short, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall) }
                }
            }
        } else if (understood.offers.isNotEmpty() || guide.step == Step.READY) {
            WordRow(understood, typed, book, onType, onToggle, namesOnly, words = guide.step == Step.READY)
        }
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .unfolds(unfolded)
                .floatingBar(RoundedCornerShape(22.dp))
                .fillMaxWidth(),
        ) {
            GuideLine(guide, asking, Modifier)
            Row(
                Modifier
                    .fillMaxWidth()
                    // The × stands in the room at its start.
                    .padding(start = 60.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Empty, it shows an example. A screen reader says what it is for.
                val label = stringResource(R.string.log_label)
                BasicTextField(
                    value = shown,
                    onValueChange = { next ->
                        field = next
                        if (next.text != typed.text) onType(next.text)
                    },
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = understood.highlight(),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(typingField)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { if (typed.text.isEmpty()) contentDescription = label }
                        .testTag("log_bar"),
                    decorationBox = { field ->
                        Box(
                            Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (typed.text.isEmpty()) {
                                Text(
                                    stringResource(R.string.log_example),
                                    Modifier.clearAndSetSemantics {},
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            field()
                        }
                    },
                )
                ReceiptButton(onOpen = { focus.clearFocus() }, onTakePhoto, onChoosePicture)
                val ready = book != null && typed.text.isNotBlank()
                FilledIconButton(
                    onClick = {
                        sounds.play(Sound.SEND)
                        if (onSend()) focus.clearFocus()
                    },
                    enabled = ready,
                    shape = ButtonShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.outlineVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.size(48.dp).testTag("log_send"),
                ) {
                    // It jumps when there is something to send.
                    LiveIcon(
                        LiveIcons.Send,
                        playedWhen(ready),
                        LocalContentColor.current,
                        description = stringResource(R.string.log_send),
                    )
                }
            }
        }
    }
}

/** What an account is the answer to. */
private val PLACES = setOf(Ask.ACCOUNT, Ask.FROM, Ask.TO)

/** The ways a line can start: the sign on the button, what it means, and what a tap types. */
private val STARTS = listOf(
    Triple("\u2212", R.string.start_out, "- "),
    Triple("+", R.string.start_in, "+ "),
    Triple(null, R.string.type_transfer, "Transfer "),
)

/** The three starts. What was typed without one is kept after it. */
@Composable
internal fun StartChips(typed: Typed, guide: Guide, onType: (String) -> Unit) {
    STARTS.forEachIndexed { index, (sign, name, text) ->
        StartChip(sign, stringResource(name), "start_${text.trim()}", index) {
            val line = typed.text.substringAfterLast('\n').substringAfterLast(';')
            val rest = line.trim().takeIf { guide.wrong }?.plus(" ").orEmpty()
            onType(typed.text.dropLast(line.length) + text + rest)
        }
    }
}

@Composable
private fun StartChip(sign: String?, name: String, tag: String, turn: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .popIn(turn)
            .floating(CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button, onClick = heard(Sound.CHOOSE, onClick))
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = MaterialTheme.colorScheme.onPrimary
        if (sign != null) Text(sign, style = MaterialTheme.typography.titleMedium, color = ink)
        Text(name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1)
    }
}

/** What to type next and how far along the line is, or from Gama-chan what is missing. */
@Composable
private fun GuideLine(guide: Guide, asking: Asking?, modifier: Modifier) {
    val wrong = asking != null || guide.wrong
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, top = 8.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (wrong) Image(painterResource(R.drawable.gama_careful_normal_still), null, Modifier.size(44.dp))
        Text(
            asking?.let { askText(it) } ?: guideText(guide),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }.testTag("log_guide"),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        val place = guide.place
        if (!wrong && place != null) {
            Text(
                stringResource(R.string.guide_place, place.first, place.second),
                Modifier.testTag("log_place"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun guideText(guide: Guide): String = when (guide.step) {
    Step.START -> stringResource(if (guide.loan) R.string.ask_loan else if (guide.wrong) R.string.ask_start else R.string.next_start)
    Step.AMOUNT -> stringResource(R.string.next_amount)
    Step.WHAT -> stringResource(R.string.next_what)
    Step.USE -> stringResource(if (guide.action != Action.INCOME) R.string.next_budget else R.string.next_goal)
    Step.FROM -> stringResource(R.string.next_from)
    Step.TO -> stringResource(R.string.next_to)
    Step.ACCOUNT -> guide.usual?.let { stringResource(R.string.next_account_usual, it.name) } ?: stringResource(R.string.next_account)
    Step.READY -> stringResource(R.string.next_ready)
}

/** What is asked of a line that was sent with something missing. */
@Composable
internal fun askText(asking: Asking): String {
    val start = when (asking.action) {
        Action.TRANSFER -> stringResource(R.string.type_transfer)
        Action.SPENT, null -> "-"
        Action.INCOME, Action.REFUND -> "+"
    }
    val text = when (asking.ask) {
        Ask.START -> stringResource(R.string.ask_start)
        Ask.LOAN -> stringResource(R.string.ask_loan)
        Ask.NO_ACCOUNT -> stringResource(R.string.ask_no_account)
        Ask.AMOUNT -> stringResource(R.string.ask_amount, start)
        Ask.WHICH_AMOUNT -> stringResource(R.string.ask_which_amount, start)
        Ask.WHAT -> stringResource(R.string.ask_what)
        Ask.ACCOUNT -> stringResource(R.string.ask_account)
        Ask.FROM -> stringResource(R.string.ask_from)
        Ask.TO -> stringResource(R.string.ask_to)
    }
    return asking.line?.let { stringResource(R.string.ask_line, it, text) } ?: text
}

/** What is made of a text while it is typed: the words that were read, and the names that could come next. */
internal class Understood(private val marks: List<Mark>, plain: List<Span>, val offers: List<Suggestion>) {
    /** The understood words, and the plain ones so that they can be read again. */
    val words: List<Pair<Span, Meaning?>> =
        (marks.map { it.span to it.meaning } + plain.map { it to null }).sortedBy { it.first.start }

    val any: Boolean get() = words.isNotEmpty() || offers.isNotEmpty()

    @Composable
    fun highlight(): VisualTransformation = Highlight(
        marks.map { it.span },
        SpanStyle(
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            background = MaterialTheme.colorScheme.primaryContainer,
            textDecoration = TextDecoration.Underline,
        ),
    )
}

/** Names are offered only with the cursor [atEnd], and with [places] only accounts: that is what was asked. */
@Composable
internal fun understood(typed: Typed, book: Book?, atEnd: Boolean, places: Boolean = false): Understood {
    val today = currentDay()
    return remember(typed, book, today, atEnd, places) {
        Understood(
            highlights(
                typed.text,
                typed.plain,
                book?.accounts.orEmpty(),
                today,
                book?.plans?.budgets.orEmpty(),
                book?.goalsToAdd().orEmpty(),
            ),
            typed.plain,
            if (atEnd) book?.suggestions(typed, today, places).orEmpty() else emptyList(),
        )
    }
}

/**
 * The names to tap in place of typing them, then the words that were understood, each to be made plain text. On a
 * card they start at its edge and lie flat.
 */
@Composable
internal fun WordRow(
    understood: Understood,
    typed: Typed,
    book: Book?,
    onType: (String) -> Unit,
    onToggle: (Span) -> Unit,
    namesOnly: Boolean = false,
    onCard: Boolean = false,
    /** Whether the words that were understood come after the names. */
    words: Boolean = true,
) {
    val scroll = rememberScrollState()
    // What fits next is at the start of the row.
    LaunchedEffect(understood.offers) { scroll.scrollTo(0) }
    ChipRow(scroll, onCard) {
        understood.offers.forEach { offer ->
            key(offer.name) {
                OfferChip(offer, book, namesOnly, flat = onCard) { onType(typed.text.with(offer)) }
            }
        }
        if (words) understood.words.forEachIndexed { index, (span, meaning) ->
            key(span.start) {
                WordChip(typed.text.substring(span.start, span.end), meaning, "word_$index") { onToggle(span) }
            }
        }
    }
}

/** The camera, which asks where the picture of the receipt is to come from. */
@Composable
private fun ReceiptButton(onOpen: () -> Unit, onTakePhoto: () -> Unit, onChoosePicture: () -> Unit) {
    var offering by remember { mutableStateOf(false) }
    val sounds = LocalSounds.current
    Box {
        val touch = remember { MutableInteractionSource() }
        IconButton(
            onClick = {
                sounds.play(Sound.CAMERA)
                onOpen()
                offering = true
            },
            modifier = Modifier.size(48.dp).testTag("log_camera"),
            interactionSource = touch,
        ) {
            LiveIcon(
                LiveIcons.Camera,
                playedByPress(touch),
                MaterialTheme.colorScheme.onSurfaceVariant,
                description = stringResource(R.string.receipt_add),
            )
        }
        DropdownMenu(expanded = offering, onDismissRequest = { offering = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.receipt_take_photo)) },
                onClick = {
                    offering = false
                    onTakePhoto()
                },
                modifier = Modifier.testTag("take_photo"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.receipt_choose)) },
                onClick = {
                    offering = false
                    onChoosePicture()
                },
                modifier = Modifier.testTag("choose_picture"),
            )
        }
    }
}

/** One row, scrolled sideways, so the bar never grows by more than this. */
@Composable
internal fun ChipRow(
    scroll: ScrollState = rememberScrollState(),
    onCard: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    // In the middle when they all fit, unless there is a card to line up with.
    Box(Modifier.fillMaxWidth(), contentAlignment = if (onCard) Alignment.CenterStart else Alignment.Center) {
        Row(
            Modifier
                .horizontalScroll(scroll)
                .testTag("chip_row")
                .padding(horizontal = if (onCard) 0.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** A name to tap, with what is left of the budget or in the account. An outline tells it from a word already read. */
@Composable
private fun OfferChip(offer: Suggestion, book: Book?, namesOnly: Boolean, flat: Boolean, onClick: () -> Unit) {
    val note = when {
        namesOnly -> null
        offer is Suggestion.Budget -> leftText(offer.state.left)
        offer is Suggestion.Category -> stringResource(R.string.budget_chip_none)
        offer is Suggestion.None -> offer.left?.let { leftText(it) } ?: stringResource(R.string.if_none)
        offer is Suggestion.Goal -> stringResource(R.string.goal_saved, formatPesos(offer.state.saved))
        else -> null
    }
    val shape = CircleShape
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .popIn()
            // On a card there is nothing to float over, so a line is around it.
            .then(if (flat) Modifier.border(1.5.dp, colors.primary, shape) else Modifier.floating(shape))
            .clip(shape)
            .clickable(role = Role.Button, onClick = heard(Sound.CHOOSE, onClick))
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("offer_name_${offer.name}"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(offer.name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** A word and what it was read as, in words. [meaning] is null when the owner made it plain text. */
@Composable
private fun WordChip(text: String, meaning: Meaning?, tag: String, onClick: () -> Unit) {
    val name = stringResource(
        when (meaning) {
            Meaning.AMOUNT -> R.string.meaning_amount
            Meaning.DATE -> R.string.meaning_date
            Meaning.ACTION -> R.string.meaning_action
            Meaning.ACCOUNT -> R.string.meaning_account
            Meaning.CATEGORY -> R.string.meaning_category
            Meaning.GOAL -> R.string.meaning_goal
            null -> R.string.meaning_text
        },
    )
    val state = stringResource(if (meaning == null) R.string.word_plain else R.string.word_read)
    PillChip(
        stringResource(R.string.word_chip, text, name),
        selected = meaning != null,
        onClick = onClick,
        modifier = Modifier.popIn().testTag(tag).semantics { stateDescription = state },
        color = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** Rises and spreads out to both sides from under the +. */
@Composable
private fun Modifier.unfolds(progress: () -> Float): Modifier {
    val shape = remember { Path() }
    return graphicsLayer {
        translationY = 46.dp.toPx() * (1f - progress())
        alpha = (progress() * 2.5f).coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.drawWithContent {
        val shown = progress()
        if (shown >= 1f) {
            drawContent()
            return@drawWithContent
        }
        // Past its edges at the end, where its shadow is.
        val beyond = -60.dp.toPx()
        val folded = (size.width - 60.dp.toPx()) / 2
        val side = folded + (beyond - folded) * shown
        val upright = beyond * shown
        shape.rewind()
        shape.addRoundRect(
            RoundRect(side, upright, size.width - side, size.height - upright, CornerRadius(22.dp.toPx())),
        )
        clipPath(shape) { this@drawWithContent.drawContent() }
    }
}

/** "Coffee 80", and in full for a screen reader: "Coffee ₱80, Cash". */
@Composable
private fun usualLabel(draft: EntryDraft, accounts: List<AccountRow>): Pair<String, String> {
    fun find(id: Long?) = accounts.find { it.id == id }

    val to = find(draft.toId)
    val account = if (draft.type == EntryType.TRANSFER) {
        stringResource(R.string.usual_transfer, find(draft.accountId)?.name.orEmpty(), to?.name.orEmpty())
    } else {
        find(draft.accountId)?.name.orEmpty()
    }
    val kind = stringResource(
        if (to?.kind?.isCard == true && draft.type == EntryType.TRANSFER) {
            R.string.kind_card_payment
        } else {
            draft.type.label
        },
    )
    val name = draft.note.ifBlank { find(draft.categoryId)?.name ?: kind }
    // Money in would otherwise look like money spent.
    val what = if (draft.type == EntryType.INCOME || draft.type == EntryType.REFUND) {
        stringResource(R.string.usual_typed, kind, name)
    } else {
        name
    }
    val shown = what.capitalized()
    val amount = formatPesos(parseCentavos(draft.amount) ?: 0)
    return "$shown ${amount.removePrefix(PESO)}" to stringResource(R.string.usual_entry, shown, amount, account)
}

/** Tinted and underlined, so that it is not by colour alone. */
private data class Highlight(val spans: List<Span>, val style: SpanStyle) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(
        buildAnnotatedString {
            append(text)
            spans.filter { it.end <= text.length }.forEach { addStyle(style, it.start, it.end) }
        },
        OffsetMapping.Identity,
    )
}
