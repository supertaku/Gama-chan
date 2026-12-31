package com.supertaku.gamachan.log

import com.supertaku.gamachan.budgets.BudgetState
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.open
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import java.time.LocalDate

// Rules only: what to offer while a line is typed. A line has up to five parts, in this order: a sign, the amount,
// what it was, a budget or category, and an account.

/** A name to tap in place of typing it: a budget, a category or an account. */
sealed interface Suggestion {
    val name: String

    /** How much of the end of the text is the beginning of this name. */
    val typed: Int

    data class Budget(val state: BudgetState, override val typed: Int) : Suggestion {
        override val name get() = state.name
    }

    /** A category with no budget. */
    data class Category(val category: AccountRow, override val typed: Int) : Suggestion {
        override val name get() = category.name
    }

    data class Account(val account: AccountRow, override val typed: Int) : Suggestion {
        override val name get() = account.name
    }
}

/** The text once [suggestion] is tapped, ready for the next word. */
fun String.with(suggestion: Suggestion): String {
    val before = dropLast(suggestion.typed)
    val gap = if (before.isEmpty() || before.last().isWhitespace()) "" else " "
    return "$before$gap${suggestion.name} "
}

/** A name is looked for in this many words at the end, as in "Food del" for "Food delivery". */
private const val LONGEST_NAME = 3

/**
 * What to offer for the last line of [typed]. A name that is begun comes first, and after a whole word the part that
 * is still to come: the budget or category once it is said what it was, and then the account.
 */
fun Book.suggestions(typed: Typed, today: LocalDate): List<Suggestion> {
    val (start, _) = segments(typed.text).lastOrNull() ?: return emptyList()
    val line = typed.text.substring(start)
    // The next line has been started, and nothing is in it yet.
    if (line.any { it == '\n' || it == ';' }) return emptyList()

    val read = readLine(line, accounts, today, typed.plain, start, plans.budgets.open(today))
    val draft = EntryDraft(date = today.toEpochDay(), type = typeOf(read))
    val named = read.accounts.map { it.account.id }.toSet()
    val places = (draft.accountChoices(accounts) + if (draft.type == EntryType.TRANSFER) draft.toChoices(accounts) else emptyList())
        .distinct().filter { it.id !in named }
    val uses = usesOf(draft, today)

    val begun = begun(line, uses + places.map { Suggestion.Account(it, 0) })
    val lastWord = typed.text.trimEnd().length
    val wholeWord = line.last().isWhitespace() || read.marks.any { it.span.end == lastWord && it.meaning in NAMES }
    if (!wholeWord || read.amounts.isEmpty()) return begun
    return (begun + toCome(read, draft, uses, places)).distinctBy { it.name.lowercase() }
}

private val NAMES = setOf(Meaning.CATEGORY, Meaning.ACCOUNT)

/** The budgets with what is left of them, and the categories that have none. */
private fun Book.usesOf(draft: EntryDraft, today: LocalDate): List<Suggestion> {
    val own = draft.categoryChoices(accounts)
    // Money in for something that is spent on is a refund, so those can be named after a + too.
    val spent = if (draft.type == EntryType.INCOME) draft.copy(type = EntryType.REFUND).categoryChoices(accounts) else emptyList()
    val all = own + spent
    val budgets = budgets(today).rows.filter { it.category in all }
    val without = all.filter { category -> budgets.none { it.category.id == category.id && it.budget.name.isEmpty() } }
    return budgets.map { Suggestion.Budget(it, 0) } + without.map { Suggestion.Category(it, 0) }
}

/** The names that the end of [line] is the beginning of. One typed in full is left out: it is understood already. */
private fun begun(line: String, names: List<Suggestion>): List<Suggestion> {
    val starts = line.indices.filter { (it == 0 || line[it - 1].isWhitespace()) && !line[it].isWhitespace() }
    return starts.takeLast(LONGEST_NAME).flatMap { start ->
        val part = line.substring(start)
        val said = part.trimEnd()
        // The first word is what was bought more often than not, so one letter of it says too little.
        val enough = said.length > 1 || start > 0 && line.take(start).any { it.isLetter() }
        if (!enough || said.none { it.isLetter() }) return@flatMap emptyList()
        names.filter { it.name.beginsWith(part) && !it.name.equals(said, ignoreCase = true) }.map { it.typedSoFar(part.length) }
    }.distinctBy { it.name.lowercase() }
}

/** Also by a later word: "deli" finds "Food delivery". */
private fun String.beginsWith(part: String): Boolean = startsWith(part, ignoreCase = true) ||
    part.trim().length > 1 && split(' ').drop(1).any { it.startsWith(part, ignoreCase = true) }

private fun Suggestion.typedSoFar(count: Int): Suggestion = when (this) {
    is Suggestion.Budget -> copy(typed = count)
    is Suggestion.Category -> copy(typed = count)
    is Suggestion.Account -> copy(typed = count)
}

/** The parts not said yet, the likeliest of each first. The account can be said without a category. */
private fun Book.toCome(
    read: ReadLine,
    draft: EntryDraft,
    uses: List<Suggestion>,
    places: List<AccountRow>,
): List<Suggestion> {
    val said = itemWords(read.note).isNotEmpty()
    val choices = draft.categoryChoices(accounts)
    val usual = guessCategory(draft.type, read.note, choices, entries)
    val use = if (said && read.categories.isEmpty() && !read.salary) {
        uses.filter { it.category in choices }.sortedBy { it.category?.id != usual }
    } else {
        emptyList()
    }
    val needed = if (draft.type == EntryType.TRANSFER) 2 else 1
    if (!draft.type.hasAccount || read.accounts.size >= needed || !said && read.categories.isEmpty() && !read.salary && needed == 1) {
        return use
    }
    val category = read.categories.lastOrNull()?.category?.id ?: usual
    val mostly = guessAccount(draft.type, read.note, category, null, places, entries)
    return use + places.sortedBy { it.id != mostly }.map { Suggestion.Account(it, 0) }
}

private val Suggestion.category: AccountRow?
    get() = when (this) {
        is Suggestion.Budget -> state.category
        is Suggestion.Category -> category
        is Suggestion.Account -> null
    }
