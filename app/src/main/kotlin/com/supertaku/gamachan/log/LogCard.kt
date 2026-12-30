package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

/** One of the numbers in a line that held several, and the note there is if it is the amount. */
data class AmountChoice(val amount: String, val note: String) : Serializable

/** One entry on the confirm card. What is missing is left empty in [draft] for the owner to choose. */
data class LogCard(
    val draft: EntryDraft,
    /** The account was not typed: it is a guess from past entries, and the card says so. */
    val accountSuggested: Boolean = false,
    val categorySuggested: Boolean = false,
    /** Only when the line held more than one number. */
    val amounts: List<AmountChoice> = emptyList(),
    /** The note with all of those numbers still in it. */
    val fullNote: String = "",
) : Serializable

/** What a typed text turns into. [utang] holds the lines that cannot be saved yet. */
data class LogResult(val cards: List<LogCard>, val utang: List<String>)

/** What must still be chosen before the entry can be saved. */
enum class Missing { AMOUNT, ACCOUNT, DESTINATION, CATEGORY }

private const val NOTE_LIMIT = 100

fun readLog(text: String, accounts: List<AccountRow>, entries: List<Entry>, today: LocalDate): LogResult {
    val (utang, rest) = readLines(text, accounts, today).partition { it.action == Action.UTANG }
    return LogResult(rest.map { card(it, accounts, entries, today) }, utang.map { it.text })
}

private fun card(line: ReadLine, accounts: List<AccountRow>, entries: List<Entry>, today: LocalDate): LogCard {
    val cardNamed = line.accounts.any { it.account.kind == AccountKind.CREDIT_CARD }
    val type = when {
        line.action == Action.TRANSFER || line.action == Action.PAID && cardNamed -> EntryType.TRANSFER
        line.action == Action.INCOME -> EntryType.INCOME
        else -> EntryType.EXPENSE
    }
    val single = line.amounts.singleOrNull()
    var draft = EntryDraft(
        date = (line.date ?: today).toEpochDay(),
        type = type,
        amount = single?.let { plainAmount(it.centavos) }.orEmpty(),
        note = line.note.take(NOTE_LIMIT),
    )

    // Whether an account the money could come from was typed, whether or not it can be used.
    val typed: Boolean
    if (type == EntryType.TRANSFER) {
        val (from, to) = sides(line)
        draft = draft.copy(accountId = from, toId = to)
        typed = line.accounts.any { it.account.id != to }
    } else {
        // Two accounts for one expense cannot both be right, so neither is taken.
        val only = line.accounts.map { it.account.id }.distinct().singleOrNull()
        draft = draft.copy(accountId = only?.takeIf { id -> draft.accountChoices(accounts).any { it.id == id } })
        typed = line.accounts.isNotEmpty()
    }

    val categories = draft.categoryChoices(accounts)
    val named = line.categories.map { it.id }.filter { id -> categories.any { it.id == id } }.distinct()
    val salary = categories.find { line.salary && it.name.equals("Salary", ignoreCase = true) }
    draft = draft.copy(categoryId = if (named.isNotEmpty()) named.singleOrNull() else salary?.id)

    val amounts = if (line.amounts.size > 1) {
        line.amounts.map { AmountChoice(plainAmount(it.centavos), it.note.take(NOTE_LIMIT)) }
    } else {
        emptyList()
    }
    // Two categories named is a question for the owner, not something to guess over.
    return LogCard(draft, amounts = amounts, fullNote = draft.note)
        .guessed(accounts, entries, account = !typed, category = named.isEmpty())
}

// From and to of a transfer or card payment. A card can only be where the money goes.
private fun sides(line: ReadLine): Pair<Long?, Long?> {
    val named = line.accounts.distinctBy { it.account.id }
    val cards = named.filter { it.account.kind == AccountKind.CREDIT_CARD }
    val money = named.filter { it.account.kind.isMoney }

    // Money cannot be moved out of a card. Turning it round would be a card payment nobody typed, so
    // where it comes from is left to the owner. "Paid" with a card's name is a payment whatever the order.
    val card = cards.firstOrNull()
    if (line.action == Action.TRANSFER && card != null && comesFromCard(card, named)) {
        val to = named.firstOrNull { it != card && it.side == Side.TO } ?: money.firstOrNull()
        return null to to?.account?.id
    }

    var to = cards.firstOrNull() ?: money.firstOrNull { it.side == Side.TO }
    var from = money.firstOrNull { it.side == Side.FROM && it != to }
    // With no word to say which is which, the first written is where it comes from.
    if (from == null) from = money.firstOrNull { it != to }
    if (to == null) to = money.firstOrNull { it != from }
    return from?.account?.id to to?.account?.id
}

// By the word on the card, else by the word on the other account, else by which is written first.
private fun comesFromCard(card: NamedAccount, named: List<NamedAccount>): Boolean {
    val money = named.filter { it.account.kind.isMoney }
    return when (card.side) {
        Side.TO -> false
        Side.FROM -> true
        null -> money.any { it.side == Side.TO } ||
            money.none { it.side == Side.FROM } && money.isNotEmpty() && named.indexOf(card) < named.indexOf(money.first())
    }
}

/** Fills an empty category and account from past entries, and marks them as guesses. */
private fun LogCard.guessed(
    accounts: List<AccountRow>,
    entries: List<Entry>,
    account: Boolean = true,
    category: Boolean = true,
): LogCard {
    var card = this
    if (category && card.draft.categoryId == null) {
        val guess = guessCategory(card.draft.type, card.draft.note, card.draft.categoryChoices(accounts), entries)
        if (guess != null) card = card.copy(draft = card.draft.copy(categoryId = guess), categorySuggested = true)
    }
    val draft = card.draft
    if (account && draft.accountId == null) {
        val choices = draft.accountChoices(accounts).filter { it.id != draft.toId }
        val guess = guessAccount(draft.type, draft.note, draft.categoryId, draft.toId, choices, entries)
        if (guess != null) card = card.copy(draft = draft.copy(accountId = guess), accountSuggested = true)
    }
    return card
}

/**
 * The card after the owner changed something. A guess made for another type or another destination is
 * made again, and whatever the owner has not chosen may then be guessed.
 */
fun LogCard.changed(next: EntryDraft, accounts: List<AccountRow>, entries: List<Entry>): LogCard {
    val card = copy(
        draft = next,
        accountSuggested = accountSuggested && next.accountId == draft.accountId,
        categorySuggested = categorySuggested && next.categoryId == draft.categoryId,
    )
    if (next.type == draft.type && next.toId == draft.toId) return card
    return card.copy(
        draft = next.copy(
            accountId = next.accountId.takeIf { !card.accountSuggested },
            categoryId = next.categoryId.takeIf { !card.categorySuggested },
        ),
        accountSuggested = false,
        categorySuggested = false,
    ).guessed(accounts, entries)
}

/** The card once the owner says which number is the amount. */
fun LogCard.pick(choice: AmountChoice): LogCard {
    // The number leaves the note too, unless the owner has written another note since.
    val ours = draft.note == fullNote || amounts.any { it.note == draft.note }
    return copy(draft = draft.copy(amount = choice.amount, note = if (ours) choice.note else draft.note))
}

fun LogCard.missing(accounts: List<AccountRow>): List<Missing> = buildList {
    // "0" is left to the engine, which says why it is refused.
    if (draft.amount.isBlank()) add(Missing.AMOUNT)
    if (draft.accountChoices(accounts).none { it.id == draft.accountId }) add(Missing.ACCOUNT)
    if (draft.type == EntryType.TRANSFER && draft.toChoices(accounts).none { it.id == draft.toId }) {
        add(Missing.DESTINATION)
    }
    if (draft.categoryChoices(accounts).isNotEmpty() && draft.categoryId == null) add(Missing.CATEGORY)
}

/**
 * Saves every entry, or none of them. Throws [IllegalArgumentException] with the engine's message, and
 * which entry it was when there are several.
 */
fun List<LogCard>.save(store: Store, today: LocalDate = LocalDate.now()) = store.together {
    forEachIndexed { index, card ->
        try {
            card.draft.save(store, today)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException(if (size == 1) e.message else "Entry ${index + 1}: ${e.message}")
        }
    }
}
