package com.supertaku.gamachan.log

import com.supertaku.gamachan.budgets.open
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.setup.parseCentavos
import java.time.LocalDate

// Rules only: what comes next in the line being typed, and what is still missing when it is sent.

/** What to type next. */
enum class Step { START, AMOUNT, WHAT, USE, FROM, TO, ACCOUNT, READY }

data class Guide(
    val step: Step,
    val action: Action? = null,
    /** The account it goes by when none is typed. */
    val usual: AccountRow? = null,
    /** Something was typed that no line can start with. */
    val wrong: Boolean = false,
    /** It is a loan, which is added in Plan. */
    val loan: Boolean = false,
) {
    /** Which part this is, counted after the start, and of how many. Null where there is nothing to count. */
    val place: Pair<Int, Int>?
        get() = when (step) {
            Step.START, Step.READY -> null
            Step.AMOUNT -> 1 to if (action == Action.TRANSFER) 3 else 4
            Step.WHAT -> 2 to 4
            Step.USE -> 3 to 4
            Step.ACCOUNT -> 4 to 4
            Step.FROM -> 2 to 3
            Step.TO -> 3 to 3
        }
}

/** What comes next in the last line of [typed]. */
fun Book.guide(typed: Typed, today: LocalDate): Guide {
    val (start, _) = segments(typed.text).lastOrNull() ?: return Guide(Step.START)
    val line = typed.text.substring(start)
    if (line.any { it == '\n' || it == ';' }) return Guide(Step.START)
    val open = plans.budgets.open(today)
    val read = readLine(line, accounts, today, typed.plain, start, open, goalsToAdd())
    val action = read.action
        ?: return Guide(Step.START, wrong = !TRANSFER_WORD.startsWith(line.trim().lowercase()), loan = read.isLoan)

    // A word is over once there is a space after it.
    val over = line.last().isWhitespace()
    val end = typed.text.trimEnd().length
    val typing = !over && read.marks.any { it.meaning == Meaning.AMOUNT && it.span.end == end }
    if (read.amounts.isEmpty() || typing) return Guide(Step.AMOUNT, action)
    if (action == Action.TRANSFER) {
        val named = read.accounts.distinctBy { it.account.id }.size
        return Guide(if (named == 0) Step.FROM else if (named == 1) Step.TO else Step.READY, action)
    }
    val used = read.categories.isNotEmpty() || read.none || read.goal != null || read.salary
    val placed = read.accounts.isNotEmpty()
    if (!read.saysWhat || !over && !used && !placed) return Guide(Step.WHAT, action)
    if (placed) return Guide(Step.READY, action)
    if (!used && !(action == Action.REFUND && read.plus)) return Guide(Step.USE, action)
    val card = readLog(line, accounts, entries, today, budgets = open, goals = goalsToAdd()).cards.singleOrNull()
    return Guide(Step.ACCOUNT, action, accounts.find { it.id == card?.draft?.accountId })
}

private val ReadLine.isLoan: Boolean
    get() = splitWords(text).firstOrNull()?.let(::plainWord) in LOAN_WORDS

/** "Random" alone does not say what was bought. */
private val ReadLine.saysWhat: Boolean
    get() = note.isNotBlank() || categories.isNotEmpty() || goal != null || salary

/** What is missing from a line that was sent, which is then asked where it was typed. */
enum class Ask { START, LOAN, NO_ACCOUNT, AMOUNT, WHICH_AMOUNT, WHAT, ACCOUNT, FROM, TO }

/** [line] counts from 1, and is null when there is only one. */
data class Asking(val ask: Ask, val action: Action? = null, val line: Int? = null)

/** The first thing missing in [lines], of which [cards] were made. */
fun Book.asking(lines: List<ReadLine>, cards: List<LogCard>): Asking? {
    val at = lines.indices.firstOrNull { ask(lines[it], cards[it].draft) != null } ?: return null
    return Asking(checkNotNull(ask(lines[at], cards[at].draft)), lines[at].action, (at + 1).takeIf { lines.size > 1 })
}

private fun Book.ask(line: ReadLine, draft: EntryDraft): Ask? {
    val from = draft.accountChoices(accounts)
    return when {
        line.action == null ->
            if (line.isLoan) Ask.LOAN else Ask.START
        accounts.none { !it.hidden && (it.kind.isMoney || it.kind.isCard) } -> Ask.NO_ACCOUNT
        line.amounts.size > 1 -> Ask.WHICH_AMOUNT
        (parseCentavos(draft.amount) ?: 0L) <= 0L -> Ask.AMOUNT
        draft.type == EntryType.TRANSFER && from.none { it.id == draft.accountId } -> Ask.FROM
        draft.type == EntryType.TRANSFER && draft.toChoices(accounts).none { it.id == draft.toId } -> Ask.TO
        draft.type == EntryType.TRANSFER -> null
        !line.saysWhat -> Ask.WHAT
        from.none { it.id == draft.accountId } -> Ask.ACCOUNT
        else -> null
    }
}
