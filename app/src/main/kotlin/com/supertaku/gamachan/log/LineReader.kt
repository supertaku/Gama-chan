package com.supertaku.gamachan.log

import com.supertaku.gamachan.budgets.RANDOM
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.isCategory
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// Rules only: nothing here saves anything, and nothing here knows about screens.

/** What a line is, by how it starts: a minus, a plus, or Transfer. [REFUND] is a plus that comes back onto a card. */
enum class Action { SPENT, INCOME, TRANSFER, REFUND }

/** The side of a transfer a word such as "from" or "sa" put an account on. */
enum class Side { FROM, TO }

data class NamedAccount(val account: AccountRow, val side: Side?)

/** A number that could be the amount, and the note there is if it is the one. */
data class Amount(val centavos: Long, val note: String)

/** A run of the typed text, from [start] up to but not [end]. */
data class Span(val start: Int, val end: Int) : Serializable

/** What some words were understood as. */
enum class Meaning { AMOUNT, DATE, ACTION, ACCOUNT, CATEGORY, GOAL }

/** A category that was named, by itself or through one of its budgets. */
data class NamedCategory(val category: AccountRow, val budget: BudgetRow? = null)

/** Words that were understood, to be highlighted where they were typed. [category] is the one named. */
data class Mark(val span: Span, val meaning: Meaning, val category: AccountRow? = null)

data class ReadLine(
    val text: String,
    /** Null when it starts with none of the three. */
    val action: Action?,
    /** Null when the line names no day. */
    val date: LocalDate?,
    /** More than one means the owner has to say which. */
    val amounts: List<Amount>,
    /** Cash, bank, e-wallet and cards named, in the order written. */
    val accounts: List<NamedAccount>,
    /** Expense and income categories named, and budgets, in the order written. Their words stay in the note. */
    val categories: List<NamedCategory>,
    val note: String,
    /** The line said salary or sweldo, and is income. */
    val salary: Boolean,
    /** In the order written. No two overlap. */
    val marks: List<Mark>,
    /** The words the owner made plain text. They are in the note and mean nothing. */
    val plainWords: List<String>,
    /** For money that came in, the goal it is for. Its name leaves the note, unless there is nothing else in it. */
    val goal: GoalRow? = null,
    /** A plus was typed. What comes in is in no budget, so a category of spending is then only a word. */
    val plus: Boolean = false,
    /** "Random" was typed for the budget of something bought. */
    val none: Boolean = false,
)

/** One entry to a line, or separated by ";". [plain] is where the owner made words plain text. */
fun readLines(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    budgets: List<BudgetRow> = emptyList(),
    goals: List<GoalRow> = emptyList(),
): List<ReadLine> = segments(text).map { (start, line) -> readLine(line, accounts, today, plain, start, budgets, goals) }

private val PARTS = Regex("[^\n;]+")

/** The parts of what was typed that are one entry each, and where each starts. */
internal fun segments(text: String): List<Pair<Int, String>> = PARTS.findAll(text)
    .mapNotNull { part ->
        val line = part.value.trim()
        if (line.isEmpty()) null else part.range.first + part.value.indexOf(line) to line
    }
    .toList()

// Commas part two words, except inside a number such as 1,250.
private val BREAKS = Regex("""\s+|(?<!\d),|,(?!\d{3}(?!\d))""")

// The words of one entry, and where each is in it. A + or - at the very start or right before a number is a
// word of its own, so "-Jollibee" is "-" and "Jollibee". The one in "7-eleven" stays.
private fun placedWords(text: String): List<Pair<Span, String>> = buildList {
    var from = 0
    fun addUpTo(end: Int) {
        if (end <= from) return
        val word = text.substring(from, end)
        val sign = word.length > 1 && word[0] in SIGNS && (isEmpty() || amountOf(word.substring(1)) != null)
        if (sign) add(Span(from, from + 1) to word.take(1))
        val start = if (sign) from + 1 else from
        add(Span(start, end) to text.substring(start, end))
    }
    BREAKS.findAll(text).forEach { gap ->
        addUpTo(gap.range.first)
        from = gap.range.last + 1
    }
    addUpTo(text.length)
}

private const val MINUS = "-\u2212\u2013"
private const val SIGNS = "+$MINUS"

/** Where every word of the typed text is. */
internal fun wordSpans(text: String): List<Span> = segments(text).flatMap { (start, line) ->
    placedWords(line).map { (span, _) -> Span(start + span.start, start + span.end) }
}

/** Small letters and digits only, so that "G-Cash," and "gcash" are the same word. */
internal fun plainWord(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

internal fun splitWords(text: String): List<String> = placedWords(text).map { it.second }

private class Word(val raw: String, val span: Span, /** The owner made it plain text. */ val asText: Boolean) {
    val plain = plainWord(raw)

    /** Taken as an amount, date, action or account, so not part of the note. */
    var used = false

    /** Still to be read. */
    val free get() = !used && !asText
}

private fun mark(words: List<Word>, place: IntRange, meaning: Meaning, category: AccountRow? = null) =
    Mark(Span(words[place.first].span.start, words[place.last].span.end), meaning, category)

/** [start] is where [text] begins in what was typed, which the marks and [plain] count from. */
fun readLine(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    start: Int = 0,
    budgets: List<BudgetRow> = emptyList(),
    goals: List<GoalRow> = emptyList(),
): ReadLine {
    val words = placedWords(text).map { (place, raw) ->
        val span = Span(start + place.start, start + place.end)
        Word(raw, span, asText = plain.any { it.start < span.end && span.start < it.end })
    }
    val marks = mutableListOf<Mark>()

    // Names before amounts, so that a number in one is never an amount.
    val named = takeAccounts(words, accounts, marks)
    val found = findCategories(words, accounts, budgets)
    val date = takeDate(words, today, marks)
    val card = named.any { it.account.kind.isCard }
    val action = takeStart(words, card, marks)
    val salary = action == Action.INCOME && takeWords(words, SALARY_WORDS, marks)
    val goal = if (action == Action.INCOME) findGoal(words, goals) else null
    // Taken before the amounts, as a name may have a number in it.
    goal?.second?.let { place ->
        marks += mark(words, place, Meaning.GOAL)
        place.forEach { words[it].used = true }
    }
    // A refund that is said to be one can go back into the budget it was spent from.
    val refund = action == Action.REFUND && words.any { it.used && it.plain in REFUND_WORDS }
    val plus = action in MONEY_IN && !refund
    val categories = found.filter { (named, place) ->
        (!plus || named.category.kind == AccountKind.INCOME) && (goal == null || place.none { it in goal.second })
    }
    val none = action == Action.SPENT && takeNone(words, categories.map { it.second }, marks)
    val (amounts, note) = takeAmounts(words, marks, started = action != null)

    // Last, so that a word which is also something else, such as "salary", is marked once.
    // The longest first, so that a budget called "Food delivery" is not marked as Food.
    categories.sortedByDescending { it.second.count() }.forEach { (named, place) ->
        val category = mark(words, place, Meaning.CATEGORY, named.category)
        if (marks.none { it.span.start < category.span.end && category.span.start < it.span.end }) marks += category
    }

    return ReadLine(
        text = text,
        action = action,
        date = date,
        amounts = amounts,
        accounts = named,
        categories = categories.map { it.first },
        note = note.ifBlank { goal?.first?.name.orEmpty() },
        salary = salary,
        marks = marks.sortedBy { it.span.start },
        plainWords = words.filter { it.asText }.map { it.raw },
        goal = goal?.first,
        plus = plus,
        none = none,
    )
}

/**
 * Every place a category or a budget is named, the one that ends last at the end. Of two that end together the longer
 * one is last, as "Food delivery" says more than "delivery", and a category before a budget of the same name.
 */
private fun findCategories(
    words: List<Word>,
    accounts: List<AccountRow>,
    budgets: List<BudgetRow>,
): List<Pair<NamedCategory, IntRange>> {
    val categories = accounts.filter { it.kind.isCategory && !it.hidden && !(it.isRandom && it.name == RANDOM) }
    val named = budgets.filter { it.name.isNotEmpty() }.mapNotNull { budget ->
        categories.find { it.id == budget.categoryId }?.let { NamedCategory(it, budget) to budget.name }
    } + categories.map { NamedCategory(it) to it.name }
    return named.flatMap { (what, name) -> places(words, name).map { what to it } }
        .sortedWith(compareBy({ it.second.last }, { it.second.count() }))
}

/**
 * Whether "Random" is said where a budget goes: after what was bought, and not as part of a name. In "random snacks" it
 * is only a word.
 */
private fun takeNone(words: List<Word>, named: List<IntRange>, marks: MutableList<Mark>): Boolean {
    val at = words.indices.lastOrNull { index ->
        words[index].free && words[index].plain == RANDOM_WORD && named.none { index in it } &&
            words.drop(index + 1).none { it.free && it.plain.any(Char::isLetter) }
    }
    if (at == null || at == 0) return false
    marks += mark(words, at..at, Meaning.CATEGORY)
    words[at].used = true
    return true
}

private const val RANDOM_WORD = "random"

/** The goal named last, and where. Of two that end together the longer one. */
private fun findGoal(words: List<Word>, goals: List<GoalRow>): Pair<GoalRow, IntRange>? =
    goals.flatMap { goal -> places(words, goal.name).map { goal to it } }
        .maxWithOrNull(compareBy({ it.second.last }, { it.second.count() }))

/**
 * How the line starts says what it is, whatever the other words say: a minus is money out, a plus is money in, and
 * Transfer moves it. A [card] holds no money, so what comes in there takes off what is owed on it. Null when it starts
 * in no other way.
 */
private fun takeStart(words: List<Word>, card: Boolean, marks: MutableList<Mark>): Action? {
    val first = words.firstOrNull()?.takeIf { it.free } ?: return null
    val sign = first.raw.length == 1 && first.raw[0] in SIGNS
    if (!sign && first.plain != TRANSFER_WORD) return null
    first.used = true
    marks += mark(words, 0..0, Meaning.ACTION)
    if (!sign) return Action.TRANSFER

    // "Expenses" and "income" leave the note: they are no part of what was bought.
    words.lastOrNull { it.free && (it.plain in EXPENSE_NAMES || it.plain in INCOME_NAMES) }?.also {
        it.used = true
        marks += Mark(it.span, Meaning.ACTION)
    }
    return when {
        first.raw != "+" -> Action.SPENT
        takeWords(words, REFUND_WORDS, marks) || card -> Action.REFUND
        else -> Action.INCOME
    }
}

private val MONEY_IN = setOf(Action.INCOME, Action.REFUND)

/** Takes every one of [these] out of the note, and says whether there was any. */
private fun takeWords(words: List<Word>, these: Set<String>, marks: MutableList<Mark>): Boolean {
    val at = words.indices.filter { words[it].free && words[it].plain in these }
    at.forEach {
        words[it].used = true
        marks += mark(words, it..it, Meaning.ACTION)
    }
    return at.isNotEmpty()
}

/** Where [name] is written among the words that are still free. */
private fun places(words: List<Word>, name: String): List<IntRange> {
    val wanted = splitWords(name).map(::plainWord).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return emptyList()
    return (0..words.size - wanted.size)
        .filter { start -> wanted.indices.all { words[start + it].free && words[start + it].plain == wanted[it] } }
        .map { it until it + wanted.size }
}

// The longest name first, so that "MariBank Credit" is never read as "MariBank".
private fun takeAccounts(
    words: List<Word>,
    accounts: List<AccountRow>,
    marks: MutableList<Mark>,
): List<NamedAccount> {
    val found = mutableListOf<Pair<IntRange, AccountRow>>()
    accounts
        .filter { (it.kind.isMoney || it.kind.isCard) && !it.hidden }
        .sortedWith(
            compareByDescending<AccountRow> { splitWords(it.name).size }
                .thenByDescending { plainWord(it.name).length },
        )
        .forEach { account ->
            places(words, account.name).forEach { place ->
                // An earlier place of the same name may overlap this one.
                if (place.all { words[it].free }) {
                    place.forEach { words[it].used = true }
                    marks += mark(words, place, Meaning.ACCOUNT)
                    found += place to account
                }
            }
        }

    return found.sortedBy { it.first.first }.map { (place, account) ->
        var side: Side? = null
        var before = place.first - 1
        while (before >= 0 && words[before].free && words[before].plain in ACCOUNT_WORDS) {
            // "galing sa" is from, so "from" wins over "sa".
            if (words[before].plain in FROM_WORDS) side = Side.FROM
            if (words[before].plain in TO_WORDS && side == null) side = Side.TO
            words[before].used = true
            before--
        }
        NamedAccount(account, side)
    }
}

/** The first day named. A weekday or a date such as "Sep 5" means the latest one, never the future. */
private fun takeDate(words: List<Word>, today: LocalDate, marks: MutableList<Mark>): LocalDate? {
    for (index in words.indices) {
        val word = words[index]
        if (!word.free) continue
        var length = 1
        val date = when (word.plain) {
            "today", "kanina" -> today
            "yesterday", "kahapon" -> today.minusDays(1)
            in WEEKDAYS -> today.with(TemporalAdjusters.previousOrSame(WEEKDAYS.getValue(word.plain)))
            in MONTHS -> {
                length = 2
                // Without a day after it, "may" is only the Tagalog word.
                val next = words.getOrNull(index + 1)?.takeIf { it.free }
                val day = next?.let { DAY_OF_MONTH.matchEntire(it.raw) }?.groupValues?.get(1)?.toInt()
                day?.let { latest(MONTHS.getValue(word.plain), it, today) }
            }
            else -> null
        } ?: continue

        repeat(length) { words[index + it].used = true }
        marks += mark(words, index until index + length, Meaning.DATE)
        val before = words.getOrNull(index - 1)
        if (before != null && before.free && before.plain in DATE_WORDS) before.used = true
        return date
    }
    return null
}

// Goes back years for Feb 29. Null if the month never has that day.
private fun latest(month: Int, day: Int, today: LocalDate): LocalDate? = (today.year downTo today.year - 8)
    .filter { YearMonth.of(it, month).isValidDay(day) }
    .map { LocalDate.of(it, month, day) }
    .firstOrNull { it <= today }

// "7-eleven", "1.5L" and "3pm" are words, not amounts.
private fun amountOf(raw: String): Long? {
    val typed = raw.trimStart('(', '"', '\'').trimEnd('.', ',', '!', '?', ':', ')', '"', '\'')
    val (number, thousands) = AMOUNT.matchEntire(typed)?.destructured ?: return null
    val centavos = parseCentavos(number) ?: return null
    return if (thousands.isEmpty()) centavos else centavos * 1_000
}

/**
 * The possible amounts, and the note. A number right after the start is the amount, and any other then is only part of
 * what it was. With one amount it is not in the note; with several, all stay.
 */
private fun takeAmounts(words: List<Word>, marks: MutableList<Mark>, started: Boolean): Pair<List<Amount>, String> {
    val found = words.indices.mapNotNull { index ->
        val word = words[index]
        if (!word.free) null else amountOf(word.raw)?.let { index to it }
    }
    val second = words.indexOfFirst { !it.used && it.raw.lowercase() !in CURRENCY }
    val numbers = found.filter { started && it.first == second }.ifEmpty { found }

    // A number, with a "P" before it or "pesos" after it.
    fun whole(index: Int): IntRange {
        val before = words.getOrNull(index - 1)
        val after = words.getOrNull(index + 1)
        val first = if (before != null && before.free && before.raw.lowercase() in CURRENCY) index - 1 else index
        val last = if (after != null && after.free && after.plain in PESOS) index + 1 else index
        return first..last
    }

    // A word the owner made plain text is kept, even at an end of the note.
    fun Word.atEdge() = !asText && (plain.isEmpty() || plain in NOTE_EDGES)

    fun note(without: IntRange): String = words
        .filterIndexed { index, word -> !word.used && index !in without }
        .dropWhile { it.atEdge() }
        .dropLastWhile { it.atEdge() }
        .joinToString(" ") { it.raw }
        .trimEnd('.', ',', ':')

    val amounts = numbers.map { (index, centavos) ->
        val place = whole(index)
        marks += mark(words, place, Meaning.AMOUNT)
        Amount(centavos, note(place))
    }
    return amounts to (amounts.singleOrNull()?.note ?: note(IntRange.EMPTY))
}
