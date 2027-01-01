package com.supertaku.gamachan.log

import com.supertaku.gamachan.budgets.choicesFor
import com.supertaku.gamachan.budgets.covers
import com.supertaku.gamachan.budgets.unclearFor
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.addedTo
import com.supertaku.gamachan.entry.countedAlready
import com.supertaku.gamachan.loans.leftOn
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.centavos
import com.supertaku.gamachan.plan.goalShares
import com.supertaku.gamachan.plan.takesGoals
import com.supertaku.gamachan.plan.typed
import com.supertaku.gamachan.plan.unusedFor
import com.supertaku.gamachan.receipt.PhotoRead
import com.supertaku.gamachan.receipt.afterChange
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

/** One of the numbers in a line that held several, and the note there is if it is the amount. */
data class AmountChoice(val amount: String, val note: String) : Serializable

/** One entry on the confirm card. What is missing is left empty in [draft] for the owner to choose. */
data class LogCard(
    val draft: EntryDraft,
    /** The account was not typed: it is a guess, and the card says so. */
    val accountSuggested: Boolean = false,
    val categorySuggested: Boolean = false,
    /** Only when the line held more than one number. */
    val amounts: List<AmountChoice> = emptyList(),
    /** The note with all of those numbers still in it. */
    val fullNote: String = "",
    /** The same as [accountSuggested], for where a transfer goes. */
    val toSuggested: Boolean = false,
    /** Words the owner made plain text. Nothing is guessed from them. */
    val plainWords: List<String> = emptyList(),
    /** The bill or payday the owner picked for this entry to confirm. Never filled in by the app. */
    val confirms: Confirms? = null,
    /** The line said paid or received, and it is offered as a repayment or a collection: the card says so. */
    val typeSuggested: Boolean = false,
    /** Set when the card was filled in from a photo of a receipt. */
    val photo: PhotoRead? = null,
    /** With pay: what goes to each goal, by goal id and as typed. Null when none is offered with this entry. */
    val goals: Map<Long, String>? = null,
    /** With pay for a payday: what is left of the last one and goes to Savings, as typed. */
    val unused: String? = null,
) : Serializable

/** What a typed text turns into. */
data class LogResult(val cards: List<LogCard>)

/**
 * What must still be chosen before the entry can be saved. A category is not one of them: spending without one is
 * simply in no budget. [DIRECTION] is what happened with a loan, and
 * [DATE] which of two days a photo's date means.
 */
enum class Missing { DIRECTION, AMOUNT, PERSON, ACCOUNT, PAYMENTS, DESTINATION, BUDGET, DATE }

/** Whether something is missing that cannot be picked on the card at a glance. */
fun LogCard.needsFields(accounts: List<AccountRow>): Boolean = missing(accounts).any {
    when (it) {
        Missing.ACCOUNT, Missing.PAYMENTS, Missing.DESTINATION, Missing.BUDGET -> false
        // The numbers to pick from are on it.
        Missing.AMOUNT -> amounts.isEmpty()
        // So are the days a receipt's date could be.
        Missing.DATE -> photo?.dateOpen != true
        Missing.DIRECTION, Missing.PERSON -> true
    }
}

private const val NOTE_LIMIT = 100

fun readLog(
    text: String,
    accounts: List<AccountRow>,
    entries: List<Entry>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    budgets: List<BudgetRow> = emptyList(),
    /** As [com.supertaku.gamachan.goals.goalsToAdd] gives them, for money that comes in. */
    goals: List<GoalRow> = emptyList(),
): LogResult = LogResult(
    readLines(text, accounts, today, plain, budgets, goals).map { card(it, accounts, entries, today, budgets, goals) },
)

/**
 * The words to highlight as they are typed, read by the same rules as the confirm card. A category is left
 * out when the entry it is in cannot use it.
 */
fun highlights(
    text: String,
    plain: List<Span>,
    accounts: List<AccountRow>,
    today: LocalDate,
    budgets: List<BudgetRow> = emptyList(),
    goals: List<GoalRow> = emptyList(),
): List<Mark> =
    readLines(text, accounts, today, plain, budgets, goals).flatMap { line ->
        val categories = EntryDraft(date = 0, type = typeOf(line)).categoryChoices(accounts)
        line.marks.filter { it.category == null || it.category in categories }
    }

internal fun typeOf(line: ReadLine): EntryType = when (line.action) {
    Action.TRANSFER, Action.WITHDRAW, Action.CASH_IN -> EntryType.TRANSFER
    Action.PAID ->
        if (line.accounts.any { it.account.kind.isCard }) EntryType.TRANSFER else EntryType.EXPENSE
    Action.INCOME -> EntryType.INCOME
    Action.REFUND -> EntryType.REFUND
    Action.LEND ->
        if (line.accounts.any { it.account.kind.isCard }) EntryType.CARD_FOR else EntryType.LEND
    Action.BORROW -> EntryType.BORROW
    Action.LOAN -> EntryType.LOAN
    Action.REPAY -> EntryType.REPAY
    Action.COLLECT -> EntryType.COLLECT
    Action.SPENT, null -> EntryType.EXPENSE
}

/**
 * "Paid" or "received" with someone on a loan named: paying them back, or them paying me, when something is
 * left that way. Null for anything else.
 */
private fun settling(
    line: ReadLine,
    type: EntryType,
    accounts: List<AccountRow>,
    entries: List<Entry>,
): EntryType? {
    val name = line.person?.name?.trim() ?: return null
    // Something bought, or a salary, is not a loan being paid.
    if (line.salary || line.categories.isNotEmpty() || splitWords(line.note).any { plainWord(it).startsWith("down") }) {
        return null
    }
    fun owing(kind: AccountKind) = accounts.any {
        it.kind == kind && it.name.trim().equals(name, ignoreCase = true) && leftOn(it, entries) > 0
    }
    val paid = line.action == Action.PAID && type == EntryType.EXPENSE
    return when {
        paid && !line.theyActed && owing(AccountKind.I_OWE) -> EntryType.REPAY
        (paid && line.theyActed || line.action == Action.INCOME) && owing(AccountKind.OWES_ME) -> EntryType.COLLECT
        else -> null
    }
}

// The note of a repayment or collection need not say again who it was.
private fun withoutName(note: String, name: String): String {
    val gone = splitWords(name).map(::plainWord).toSet() + setOf("kay", "si", "ni", "to", "from", "me", "ako", "ko")
    return splitWords(note).filterNot { plainWord(it) in gone }.joinToString(" ")
}

/**
 * What was bought, without the category or budget written after it: "Jollibee Food" is Jollibee, in Food. Only when it
 * is spelled as it is named, as a tap on a suggestion does: in "dog food" the word is part of what was bought.
 */
private fun ReadLine.item(note: String): String {
    val last = categories.lastOrNull() ?: return note
    val name = last.budget?.name?.ifEmpty { null } ?: last.category.name
    return note.removeSuffix(" $name").ifBlank { note }
}

private fun card(
    line: ReadLine,
    accounts: List<AccountRow>,
    entries: List<Entry>,
    today: LocalDate,
    budgets: List<BudgetRow>,
    goals: List<GoalRow>,
): LogCard {
    val read = typeOf(line)
    val settles = settling(line, read, accounts, entries)
    val type = settles ?: read
    val person = line.person?.takeIf { type.isLoan }
    val day = line.date ?: today
    fun said(note: String) = when {
        settles != null && person != null -> withoutName(note, person.name)
        else -> line.item(note)
    }.take(NOTE_LIMIT)
    val single = line.amounts.singleOrNull()
    var draft = EntryDraft(
        date = (line.date ?: today).toEpochDay(),
        type = type,
        amount = single?.let { plainAmount(it.centavos) }.orEmpty(),
        note = said(line.note),
        personId = person?.id,
        newName = if (person != null && person.id == null) person.name else "",
    )

    // Whether an account the money could come from was typed, whether or not it can be used.
    val typed: Boolean
    var toSuggested = false
    if (type == EntryType.TRANSFER) {
        val (from, to) = sides(line)
        draft = draft.copy(accountId = from, toId = to)
        typed = line.accounts.any { it.account.id != to }
        // Money withdrawn is now cash in hand, which needs no asking when there is one cash account.
        if (line.action == Action.WITHDRAW && to == null) {
            val cash = accounts.singleOrNull { it.kind == AccountKind.CASH }?.id?.takeIf { it != from }
            draft = draft.copy(toId = cash)
            toSuggested = cash != null
        }
    } else {
        // The account is the last part of a line, so of two the last one written is meant.
        val fits = draft.accountChoices(accounts)
        draft = draft.copy(accountId = line.accounts.lastOrNull { it.account in fits }?.account?.id)
        typed = line.accounts.isNotEmpty()
    }

    val categories = draft.categoryChoices(accounts)
    // The last one written is the one it goes to. "Dates Fun" is still Dates, as that is in Fun.
    val named = line.categories.filter { it.category in categories }
    val last = named.lastOrNull()
    val salary = categories.find { line.salary && it.isStarter("Salary") }
    draft = draft.copy(
        categoryId = last?.category?.id ?: salary?.id,
        budgetId = NO_BUDGET.takeIf { line.none }
            ?: named.lastOrNull { it.budget != null && it.category == last?.category }?.budget?.id
            // The category by its own name is the budget for all of it, where there is one.
            ?: budgets.find { it.categoryId == last?.category?.id && it.name.isEmpty() && it.covers(day) }?.id,
    )

    val amounts = if (line.amounts.size > 1) {
        line.amounts.map { AmountChoice(plainAmount(it.centavos), said(it.note)) }
    } else {
        emptyList()
    }
    val card = LogCard(
        draft,
        amounts = amounts,
        fullNote = draft.note,
        toSuggested = toSuggested,
        plainWords = line.plainWords,
        typeSuggested = settles != null,
    )
    if (type == EntryType.INCOME) {
        val sorted = card.guessed(accounts, entries, account = false, category = named.isEmpty())
        val pay = line.salary || accounts.any { it.id == sorted.draft.categoryId && it.isStarter("Salary") }
        // Money for no goal is there to be spent, so without an account it is one for spending.
        val places = accounts.filter { !it.kind.isMoney || it.forSpending }.takeIf { !pay && line.goal == null }
            ?.takeIf { rows -> rows.any { it.kind.isMoney && !it.hidden } } ?: accounts
        return sorted.addingTo(line.goal).guessed(places, entries, account = !typed, category = false)
    }
    return card.guessed(accounts, entries, account = !typed, category = named.isEmpty()).withUsualBudget(budgets, entries)
}

/** Money that came in for [goal], kept where the goal is unless an account was typed. */
private fun LogCard.addingTo(goal: GoalRow?): LogCard {
    if (goal == null) return this
    val next = draft.addedTo(goal, moves = false)
    return copy(draft = next, accountSuggested = draft.accountId == null && next.accountId != null)
}

// From and to of a transfer or card payment. A card can only be where the money goes.
private fun sides(line: ReadLine): Pair<Long?, Long?> {
    val named = line.accounts.distinctBy { it.account.id }
    val cards = named.filter { it.account.kind.isCard }
    val money = named.filter { it.account.kind.isMoney }
    if (line.action == Action.WITHDRAW) return withdrawal(money)
    if (line.action == Action.CASH_IN) return cashIn(money)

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

// Cash named is where it ends up. A word beside the bank, as in "sa BDO", says where it was taken out.
private fun withdrawal(money: List<NamedAccount>): Pair<Long?, Long?> {
    val cash = money.firstOrNull { it.account.kind == AccountKind.CASH && it.side != Side.FROM }
    val rest = money.filter { it != cash }
    val from = rest.firstOrNull { it.side == Side.FROM } ?: rest.firstOrNull()
    val to = cash ?: rest.firstOrNull { it != from && it.side == Side.TO }
    return from?.account?.id to to?.account?.id
}

// The e-wallet named is where it goes, unless a word such as "from" says otherwise.
private fun cashIn(money: List<NamedAccount>): Pair<Long?, Long?> {
    val open = money.filter { it.side != Side.FROM }
    val to = open.firstOrNull { it.side == Side.TO }
        ?: open.firstOrNull { it.account.kind == AccountKind.EWALLET }
        ?: open.firstOrNull { it.account.kind == AccountKind.BANK }
    val rest = money.filter { it != to }
    val from = rest.firstOrNull { it.side == Side.FROM } ?: rest.firstOrNull()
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

/** Fills an empty category and account from past entries or the only choice, and marks them as guesses. */
internal fun LogCard.guessed(
    accounts: List<AccountRow>,
    entries: List<Entry>,
    account: Boolean = true,
    category: Boolean = true,
): LogCard {
    var card = this
    val skip = plainWords.map(::plainWord).toSet()
    // What was bought is only a word: without a category typed it is in no budget.
    if (category && card.draft.type == EntryType.INCOME && card.draft.categoryId == null) {
        val choices = card.draft.categoryChoices(accounts)
        val guess = guessCategory(card.draft.type, card.draft.note, choices, entries, skip)
        if (guess != null) card = card.copy(draft = card.draft.copy(categoryId = guess), categorySuggested = true)
    }
    // A loan with nothing chosen yet has no account to guess.
    if (account && card.draft.accountId == null && card.draft.type.hasAccount) {
        val draft = card.draft
        val choices = draft.accountChoices(accounts).filter { it.id != draft.toId }
        // For a loan, what was usual with this person.
        val other = if (draft.type.isLoan) draft.personRow(accounts)?.id else draft.toId
        // With only one account that fits there is nothing to choose between.
        val guess = choices.singleOrNull()?.id
            ?: guessAccount(draft.type, draft.note, draft.categoryId, other, choices, entries, skip)
        if (guess != null) card = card.copy(draft = draft.copy(accountId = guess), accountSuggested = true)
    }
    if (card.draft.type == EntryType.TRANSFER && card.draft.toId == null) {
        // Never a card: that would be a card payment nobody typed.
        val only = card.draft.toChoices(accounts).singleOrNull()?.takeIf { it.kind.isMoney }
        if (only != null) card = card.copy(draft = card.draft.copy(toId = only.id), toSuggested = true)
    }
    return card
}

/** The budget that the same thing was put in last time, when it has to be said which. */
internal fun LogCard.withUsualBudget(budgets: List<BudgetRow>, entries: List<Entry>): LogCard {
    if (!budgets.unclearFor(draft)) return this
    val words = itemWords(draft.note).takeIf { it.isNotEmpty() } ?: return this
    val offered = budgets.choicesFor(draft).map { it.id } + NO_BUDGET
    val last = entries.filter { it.budgetId in offered && itemWords(it.note) == words }.maxByOrNull { it.transaction.id }
    return if (last == null) this else copy(draft = draft.copy(budgetId = last.budgetId))
}

/**
 * The card after the owner changed something. A guess made for another type or another destination is
 * made again, and whatever the owner has not chosen may then be guessed.
 */
fun LogCard.changed(next: EntryDraft, accounts: List<AccountRow>, entries: List<Entry>): LogCard =
    guessedAgain(next, accounts, entries).afterChange(this, accounts)

private fun LogCard.guessedAgain(next: EntryDraft, accounts: List<AccountRow>, entries: List<Entry>): LogCard {
    val card = copy(
        draft = next,
        accountSuggested = accountSuggested && next.accountId == draft.accountId,
        categorySuggested = categorySuggested && next.categoryId == draft.categoryId,
        toSuggested = toSuggested && next.toId == draft.toId,
        typeSuggested = typeSuggested && next.type == draft.type,
    )
    if (next.type == draft.type && next.toId == draft.toId && next.personName(accounts) == draft.personName(accounts)) {
        // Choosing where it comes from can leave one place for it to go.
        if (next.accountId == draft.accountId) return card
        return card.guessed(accounts, entries, account = false, category = false)
    }
    return card.copy(
        draft = next.copy(
            accountId = next.accountId.takeIf { !card.accountSuggested },
            categoryId = next.categoryId.takeIf { !card.categorySuggested },
            toId = next.toId.takeIf { !card.toSuggested },
        ),
        accountSuggested = false,
        categorySuggested = false,
        toSuggested = false,
    ).guessed(accounts, entries)
}

/** The card with the goals filled in when it is pay, or without them when it no longer is. */
fun LogCard.withGoals(book: Book, today: LocalDate): LogCard {
    val payday = (confirms as? Confirms.Pay)?.let { LocalDate.ofEpochDay(it.scheduled) }
    return when {
        !book.takesGoals(draft, confirms) -> if (goals == null) this else copy(goals = null, unused = null)
        goals != null -> this
        else -> {
            val shares = book.goalShares(today, payday).typed()
            copy(goals = shares, unused = book.unusedFor(draft, payday, shares.centavos(), today))
        }
    }
}

/** Whether it is asked what this money is added to. Pay is split over the goals in its own way. */
internal val LogCard.asksAddTo: Boolean get() = goals == null && confirms !is Confirms.Pay

/** The card once the owner says which number is the amount. */
fun LogCard.pick(choice: AmountChoice): LogCard {
    // The number leaves the note too, unless the owner has written another note since.
    val ours = draft.note == fullNote || amounts.any { it.note == draft.note }
    return copy(draft = draft.copy(amount = choice.amount, note = if (ours) choice.note else draft.note))
}

fun LogCard.missing(accounts: List<AccountRow>, budgets: List<BudgetRow> = emptyList()): List<Missing> = buildList {
    if (draft.type == EntryType.LOAN) add(Missing.DIRECTION)
    // "0" is left to the engine, which says why it is refused.
    if (draft.amount.isBlank()) add(Missing.AMOUNT)
    if (draft.type.isLoan) {
        // A repayment or collection needs a loan already there. A new loan needs only a name.
        val named = if (draft.type.addsPerson) {
            draft.personName(accounts).isNotEmpty()
        } else {
            draft.personRow(accounts) != null
        }
        if (!named) add(Missing.PERSON)
    }
    if (draft.type.hasAccount && draft.accountChoices(accounts).none { it.id == draft.accountId }) add(Missing.ACCOUNT)
    if (draft.paymentsMissing(accounts)) add(Missing.PAYMENTS)
    if (draft.type == EntryType.TRANSFER && draft.toChoices(accounts).none { it.id == draft.toId }) {
        add(Missing.DESTINATION)
    }
    // A bill counts in no budget.
    if (confirms !is Confirms.Bill && budgets.unclearFor(draft)) add(Missing.BUDGET)
    if (photo?.dateOpen == true) add(Missing.DATE)
}

/**
 * Saves every entry, or none of them, and says what was saved. Throws [IllegalArgumentException] with the
 * engine's message, and which entry it was when there are several.
 */
fun List<LogCard>.save(store: Store, today: LocalDate = LocalDate.now()): List<Change> = store.together {
    val saved = mapIndexed { index, card ->
        try {
            card.save(store, today)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException(if (size == 1) e.message else "Entry ${index + 1}: ${e.message}")
        }
    }
    // Once, after all of them: two may have been counted by the same correction. These come last.
    val book = store.snapshot()
    saved + store.lowerCorrections(mapNotNull { it.draft.countedAlready(book) }, today)
}

// A card tied to a bill or payday saves the entry and the mark together.
internal fun LogCard.save(store: Store, today: LocalDate): Change {
    val bill = (confirms as? Confirms.Bill)?.let { paid -> store.plans().planned.find { it.id == paid.plannedId } }
    val some = draft.copy(categoryId = draft.categoryId ?: bill?.categoryId).withSomeCategory(store)
    if (some != draft) return copy(draft = some).save(store, today)
    val target = confirms
    if (target == null && goals == null) return draft.saveEntry(store, today).single()
    val shares = goals.orEmpty().centavos()
    val left = requireNotNull(parseCentavos(unused.orEmpty())) { "Type each amount like 1,250.50." }
    // Already inside one change, so a person added here goes too if the save is refused.
    val event = draft.eventIn(store)
    val date = LocalDate.ofEpochDay(draft.date)
    val change = when (target) {
        is Confirms.Bill ->
            store.confirmPlanned(target.plannedId, LocalDate.ofEpochDay(target.due), date, event, draft.note, today)
        is Confirms.Pay ->
            store.confirmPayday(
                LocalDate.ofEpochDay(target.scheduled), date, event, draft.note, today, shares, unused = left,
            )
        // Irregular pay with no payday to confirm.
        null -> store.confirmPayday(null, date, event, draft.note, today, shares)
    }
    return requireNotNull(change) { "That one is already confirmed. Tap the choice again to take it off." }
}
