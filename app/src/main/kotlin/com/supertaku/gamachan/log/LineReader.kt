package com.supertaku.gamachan.log

import com.supertaku.gamachan.budgets.NONE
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

/** What a line asks for. [LOAN] is a loan whose direction the words do not settle: the owner says which. */
enum class Action { SPENT, INCOME, TRANSFER, PAID, LEND, BORROW, LOAN, REPAY, COLLECT, REFUND, WITHDRAW, CASH_IN }

/** Who a line is about. [id] is a saved person of that name, or null for someone not saved yet. */
data class NamedPerson(val name: String, val id: Long? = null)

/** The side of a transfer a word such as "from" or "sa" put an account on. */
enum class Side { FROM, TO }

data class NamedAccount(val account: AccountRow, val side: Side?)

/** A number that could be the amount, and the note there is if it is the one. */
data class Amount(val centavos: Long, val note: String)

/** A run of the typed text, from [start] up to but not [end]. */
data class Span(val start: Int, val end: Int) : Serializable

/** What some words were understood as. */
enum class Meaning { AMOUNT, DATE, ACTION, ACCOUNT, CATEGORY, GOAL, PERSON }

/** A category that was named, by itself or through one of its budgets. */
data class NamedCategory(val category: AccountRow, val budget: BudgetRow? = null)

/** Words that were understood, to be highlighted where they were typed. [category] is the one named. */
data class Mark(val span: Span, val meaning: Meaning, val category: AccountRow? = null)

data class ReadLine(
    val text: String,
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
    /** On a loan line, who it is with. On a paid or income line, a saved person it names. */
    val person: NamedPerson? = null,
    /** The words say the other side did it, as in "Ben paid" or "binayaran ako ni Ben". */
    val theyActed: Boolean = false,
    /** For money that came in, the goal it is for. Its name leaves the note, unless there is nothing else in it. */
    val goal: GoalRow? = null,
    /** A plus was typed. What comes in is in no budget, so a category of spending is then only a word. */
    val plus: Boolean = false,
    /** "None" was typed for the budget of something bought. */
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

    // "cash in" and "cash out" before the accounts, or their "cash" would be taken as the Cash account.
    val cashIn = takeCash(words, accounts, marks, way = "in")
    val cashOut = !cashIn && takeCash(words, accounts, marks, way = "out")
    // Names before amounts, so that a number in one is never an amount.
    val named = takeAccounts(words, accounts, marks)
    val found = findCategories(words, accounts, budgets)
    val date = takeDate(words, today, marks)
    val card = named.any { it.account.kind.isCard }
    val signed = takeSign(words, card, marks)
    val (action, salary) = takeSigned(words, marks, signed, card) { takeAction(words, card, cashIn, cashOut, marks) }
    val who = takeWho(words, accounts, action, marks).signed(signed, action)
    val goal = if (who.action == Action.INCOME) findGoal(words, goals) else null
    // Taken before the amounts, as a name may have a number in it.
    goal?.second?.let { place ->
        marks += mark(words, place, Meaning.GOAL)
        place.forEach { words[it].used = true }
    }
    val plus = signed in MONEY_IN
    val comesIn = plus || who.action == Action.INCOME
    val categories = found.filter { (named, place) ->
        (!comesIn || named.category.kind == AccountKind.INCOME) && (goal == null || place.none { it in goal.second })
    }
    val none = when (who.action) {
        null, Action.SPENT, Action.REFUND -> !plus && takeNone(words, categories.map { it.second }, marks)
        Action.PAID -> !card && takeNone(words, categories.map { it.second }, marks)
        else -> false
    }
    val (amounts, note) = takeAmounts(words, marks, loan = who.action in LOAN_ACTIONS)

    // Last, so that a word which is also the action, such as "salary", is marked once.
    // The longest first, so that a budget called "Food delivery" is not marked as Food.
    categories.sortedByDescending { it.second.count() }.forEach { (named, place) ->
        val category = mark(words, place, Meaning.CATEGORY, named.category)
        if (marks.none { it.span.start < category.span.end && category.span.start < it.span.end }) marks += category
    }

    return ReadLine(
        text = text,
        action = who.action,
        date = date,
        amounts = amounts,
        accounts = named,
        categories = categories.map { it.first },
        note = note.ifBlank { goal?.first?.name.orEmpty() },
        salary = salary,
        marks = marks.sortedBy { it.span.start },
        plainWords = words.filter { it.asText }.map { it.raw },
        person = who.person,
        theyActed = who.theyActed,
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
    val categories = accounts.filter { it.kind.isCategory && !it.hidden && !(it.isRandom && it.name == NONE) }
    val named = budgets.filter { it.name.isNotEmpty() }.mapNotNull { budget ->
        categories.find { it.id == budget.categoryId }?.let { NamedCategory(it, budget) to budget.name }
    } + categories.map { NamedCategory(it) to it.name }
    return named.flatMap { (what, name) -> places(words, name).map { what to it } }
        .sortedWith(compareBy({ it.second.last }, { it.second.count() }))
}

/** Whether "None" is said where a budget goes: after the sign and amount, and not as part of a name. */
private fun takeNone(words: List<Word>, named: List<IntRange>, marks: MutableList<Mark>): Boolean {
    val at = words.indices.lastOrNull { index -> words[index].free && words[index].plain == NONE_WORD && named.none { index in it } }
    if (at == null || at == 0) return false
    marks += mark(words, at..at, Meaning.CATEGORY)
    words[at].used = true
    return true
}

private const val NONE_WORD = "none"

/** The goal named last, and where. Of two that end together the longer one. */
private fun findGoal(words: List<Word>, goals: List<GoalRow>): Pair<GoalRow, IntRange>? =
    goals.flatMap { goal -> places(words, goal.name).map { goal to it } }
        .maxWithOrNull(compareBy({ it.second.last }, { it.second.count() }))

/**
 * What a + or - means, whatever the other words say: a plus is money in and a minus is money out. A [card] holds no
 * money, so what comes in there takes off what is owed on it. Null without a sign.
 */
private fun takeSign(
    words: List<Word>,
    card: Boolean,
    marks: MutableList<Mark>,
): Action? {
    val at = words.indices.firstOrNull { index ->
        val word = words[index]
        val next = words.getOrNull(index + 1)
        word.free && word.raw.length == 1 && word.raw[0] in SIGNS && next != null &&
            (index == 0 || next.span.start == word.span.end)
    } ?: return null
    val plus = words[at].raw == "+"
    words[at].used = true
    marks += mark(words, at..at, Meaning.ACTION)

    // "Expenses" and "income" leave the note: they are no part of what was bought.
    words.lastOrNull { it.free && (it.plain in EXPENSE_NAMES || it.plain in INCOME_NAMES) }?.also {
        it.used = true
        marks += Mark(it.span, Meaning.ACTION)
    }
    return if (!plus) Action.SPENT else if (card) Action.REFUND else Action.INCOME
}

/** What can only be money in, and what can only be money out. The others move money, or may be either. */
private val MONEY_IN = setOf(Action.INCOME, Action.REFUND)
private val MONEY_OUT = setOf(Action.SPENT, Action.PAID)

/**
 * The action the words say, unless it goes against the sign: "- 5000 salary Ana" is pay for Ana, and "+ 500 paid" is
 * money that came in. Words that are no action then stay in the note.
 */
private fun takeSigned(
    words: List<Word>,
    marks: MutableList<Mark>,
    signed: Action?,
    card: Boolean,
    read: () -> Pair<Action?, Boolean>,
): Pair<Action?, Boolean> {
    val used = words.map { it.used }
    val marked = marks.toList()
    val (said, salary) = read()
    if (said == null) return signed to salary
    // Paying a card with its name moves money between accounts of the owner.
    val against = signed == Action.SPENT && said in MONEY_IN ||
        signed in MONEY_IN && said in MONEY_OUT && !(card && said == Action.PAID)
    if (!against) return said to salary
    // "+ 500 paid by Ana" is Ana paying, so that word did say something.
    if (said != Action.PAID) {
        words.forEachIndexed { index, word -> word.used = used[index] }
        marks.clear()
        marks += marked
    }
    return signed to false
}

/** With a sign, a loan goes the way the sign says: in is borrowed or paid back to me, and out is lent or paid back. */
private fun Who.signed(sign: Action?, said: Action?): Who {
    val inward = when (sign) {
        null -> return this
        Action.SPENT -> false
        else -> true
    }
    val way = when {
        said == Action.LEND || said == Action.BORROW -> if (inward) Action.BORROW else Action.LEND
        action == Action.REPAY || action == Action.COLLECT -> if (inward) Action.COLLECT else Action.REPAY
        else -> action
    }
    return Who(way, person, theyActed && inward)
}

/** Where [name] is written among the words that are still free. */
private fun places(words: List<Word>, name: String): List<IntRange> {
    val wanted = splitWords(name).map(::plainWord).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return emptyList()
    return (0..words.size - wanted.size)
        .filter { start -> wanted.indices.all { words[start + it].free && words[start + it].plain == wanted[it] } }
        .map { it until it + wanted.size }
}

/**
 * "cash in" or "cash-in": money put into an e-wallet or bank. "cash out": money taken out of one. [way] is
 * "in" or "out". The two words also turn up in ordinary lines, so they count only at the start or with such
 * an account named, and never beside "paid", "withdraw" and the like. A "cash out fee" is money spent.
 */
private fun takeCash(words: List<Word>, accounts: List<AccountRow>, marks: MutableList<Mark>, way: String): Boolean {
    // "withdraw cash in BDO" takes money out.
    val others = PAID_WORDS + SPENT_WORDS + WITHDRAW_WORDS + REFUND_WORDS + RECEIVED_WORDS + SALARY_WORDS
    if (words.any { it.free && it.plain in others }) return false

    fun named() = accounts.any {
        (it.kind == AccountKind.BANK || it.kind == AccountKind.EWALLET) && places(words, it.name).isNotEmpty()
    }
    val one = words.indexOfFirst { it.free && it.plain == "cash$way" }
    val two = (0 until words.size - 1).firstOrNull {
        words[it].free && words[it].plain == "cash" && words[it + 1].free && words[it + 1].plain == way
    }
    val place = when {
        one >= 0 -> one..one
        two != null && (two == 0 || named()) -> two..two + 1
        else -> return false
    }
    // "cash out fee 15" is the fee itself.
    if (way == "out" && words.getOrNull(place.last + 1)?.plain in FEE_WORDS) return false
    place.forEach { words[it].used = true }
    marks += mark(words, place, Meaning.ACTION)
    return true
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

/** The action, and whether it was a salary. Only the words of that action leave the note. */
private fun takeAction(
    words: List<Word>,
    card: Boolean,
    cashIn: Boolean,
    cashOut: Boolean,
    marks: MutableList<Mark>,
): Pair<Action?, Boolean> {
    fun any(set: Set<String>) = words.any { it.free && it.plain in set }
    fun highlight(set: Set<String>) = words.indices.filter { words[it].free && words[it].plain in set }
        .onEach { marks += mark(words, it..it, Meaning.ACTION) }
    fun take(set: Set<String>) = highlight(set).forEach { words[it].used = true }

    // "down payment", "down-payment" or "downpayment".
    val downPayment = words.indices.any { index ->
        val word = words[index]
        word.free && (
            word.plain == "downpayment" ||
                word.plain == "down" && words.getOrNull(index + 1)?.let { it.free && it.plain == "payment" } == true
            )
    }
    val paid = if (card && !downPayment) PAID_WORDS + PAY_WORDS else PAID_WORDS
    val paidBack = words.indices.filter { index ->
        words[index].free && words[index].plain == "paid" &&
            words.getOrNull(index + 1)?.let { it.free && it.plain == "back" } == true
    }
    val lends = any(LEND_WORDS)
    val borrows = any(BORROW_WORDS)

    return when {
        lends || borrows -> {
            take(LOAN_WORDS)
            val way = if (lends && borrows) Action.LOAN else if (lends) Action.LEND else Action.BORROW
            way to false
        }
        !card && any(COLLECT_WORDS) -> Action.COLLECT.also { take(COLLECT_WORDS + EITHER_WORDS) } to false
        !card && (any(REPAY_WORDS) || paidBack.isNotEmpty()) -> {
            paidBack.forEach {
                marks += mark(words, it..it + 1, Meaning.ACTION)
                words[it].used = true
                words[it + 1].used = true
            }
            take(REPAY_WORDS + PAID_WORDS + EITHER_WORDS)
            Action.REPAY to false
        }
        any(EITHER_WORDS) && !(card && any(paid)) -> {
            if (any(PAID_WORDS + PAY_WORDS)) {
                take(EITHER_WORDS + PAID_WORDS + PAY_WORDS)
                Action.REPAY to false
            } else {
                take(EITHER_WORDS)
                Action.LOAN to false
            }
        }
        cashIn -> Action.CASH_IN.also { take(TRANSFER_WORDS) } to false
        cashOut -> Action.WITHDRAW.also { take(TRANSFER_WORDS) } to false
        any(TRANSFER_WORDS) -> Action.TRANSFER.also { take(TRANSFER_WORDS) } to false
        any(WITHDRAW_WORDS) -> Action.WITHDRAW.also { take(WITHDRAW_WORDS) } to false
        any(REFUND_WORDS) -> Action.REFUND.also { take(REFUND_WORDS + RECEIVED_WORDS) } to false
        any(RECEIVED_WORDS) -> {
            val salary = any(SALARY_WORDS)
            take(RECEIVED_WORDS + SALARY_WORDS)
            Action.INCOME to salary
        }
        // Bought on the card, not paid to it.
        card && downPayment && any(paid) -> Action.SPENT.also { take(paid) } to false
        any(paid) || card && any(REPAY_WORDS) ->
            Action.PAID.also { take(if (card) paid + REPAY_WORDS + UTANG else paid) } to false
        any(SPENT_WORDS) -> Action.SPENT.also { take(SPENT_WORDS) } to false
        any(SALARY_WORDS) -> Action.INCOME.also { take(SALARY_WORDS) } to true
        else -> null to false
    }
}

private val LOAN_ACTIONS = setOf(Action.LEND, Action.BORROW, Action.LOAN, Action.REPAY, Action.COLLECT)

private class Who(val action: Action?, val person: NamedPerson? = null, val theyActed: Boolean = false)

private class Found(val person: NamedPerson, val place: IntRange)

/**
 * Who the line is about, and for a loan which way it goes when the words leave no doubt. A loan line's person
 * leaves the note. A paid or income line is only looked at for people already saved, and stays as it is.
 */
private fun takeWho(words: List<Word>, accounts: List<AccountRow>, action: Action?, marks: MutableList<Mark>): Who {
    val loan = action in LOAN_ACTIONS
    if (!loan && action != Action.PAID && action != Action.INCOME) return Who(action)

    val acting = LOAN_WORDS + REPAY_WORDS + COLLECT_WORDS + PAID_WORDS + PAY_WORDS + RECEIVED_WORDS
    val at = words.indexOfFirst { !it.asText && it.plain in acting }
    fun has(set: Set<String>) = words.any { !it.asText && it.plain in set }
    // Someone or something before the loan word, as in "Ben borrowed", may be the one who did it.
    val before = words.take(maxOf(at, 0)).any {
        it.free && it.plain.isNotEmpty() && it.plain !in BEFORE_ACTION && it.raw.lowercase() !in CURRENCY &&
            amountOf(it.raw) == null
    }

    val saved = savedPeople(words, accounts)
    val found = when {
        saved.size == 1 -> saved.single()
        // Two people named is a question for the owner.
        saved.isEmpty() && (action == Action.LEND || action == Action.BORROW || action == Action.LOAN) ->
            newPerson(words, at)
        else -> null
    }
    val marker = found?.let { words.getOrNull(it.place.first - 1) }?.takeIf { !it.asText }?.plain
    val theyActed = has(ME_WORDS) || when (marker) {
        "ni" -> true
        "si" -> !has(setOf("ko"))
        "kay" -> false
        else -> found != null && at >= 0 && found.place.first < at
    }

    val way = when (action) {
        Action.LEND, Action.BORROW -> {
            val unclear = before || has(ME_WORDS) || has(setOf("ni")) || has(setOf("si")) && !has(setOf("ko")) ||
                has(setOf("ako")) && has(DONE_TO_ME) ||
                action == Action.BORROW && marker == "to" || action == Action.LEND && marker == "from"
            if (unclear) Action.LOAN else action
        }
        Action.REPAY -> if (theyActed) Action.COLLECT else action
        else -> action
    }

    if (loan && found != null) {
        found.place.forEach { words[it].used = true }
        marks += mark(words, found.place, Meaning.PERSON)
        val lead = words.getOrNull(found.place.first - 1)
        if (lead != null && lead.free && NAME_MARKERS.any { lead.plain in it }) lead.used = true
    }
    return Who(way, found?.person, theyActed)
}

/** People already on a loan who are named, the longest name first. One name is one person, on either side. */
private fun savedPeople(words: List<Word>, accounts: List<AccountRow>): List<Found> {
    val found = mutableListOf<Found>()
    accounts.filter { it.kind.isLoan }
        .sortedWith(
            compareByDescending<AccountRow> { splitWords(it.name).size }
                .thenByDescending { plainWord(it.name).length },
        )
        .forEach { row ->
            places(words, row.name).forEach { place ->
                if (found.none { it.place.first <= place.last && place.first <= it.place.last }) {
                    found += Found(NamedPerson(row.name, row.id), place)
                }
            }
        }
    return found.distinctBy { it.person.name.trim().lowercase() }
}

/** A name not saved yet: after "kay", "si", "ni", "to" or "from", else right after the loan word at [at]. */
private fun newPerson(words: List<Word>, at: Int): Found? {
    fun named(index: Int) = words.getOrNull(index)?.let { word ->
        word.free && word.plain.isNotEmpty() && word.plain !in NOT_NAMES && word.plain.none { it.isDigit() }
    } == true

    val marked = NAME_MARKERS.firstNotNullOfOrNull { markers ->
        words.indices.firstOrNull { words[it].free && words[it].plain in markers && named(it + 1) }
    }
    val first = marked?.plus(1) ?: (at + 1).takeIf { at >= 0 && named(it) } ?: return null
    val last = if (words[first].plain in TITLES && named(first + 1)) first + 1 else first
    val name = (first..last).joinToString(" ") { words[it].raw.trim { char -> !char.isLetterOrDigit() } }
        .replaceFirstChar { it.uppercase() }
        .take(NAME_LIMIT)
    return Found(NamedPerson(name), first..last)
}

// "7-eleven", "1.5L" and "3pm" are words, not amounts.
private fun amountOf(raw: String): Long? {
    val typed = raw.trimStart('(', '"', '\'').trimEnd('.', ',', '!', '?', ':', ')', '"', '\'')
    val (number, thousands) = AMOUNT.matchEntire(typed)?.destructured ?: return null
    val centavos = parseCentavos(number) ?: return null
    return if (thousands.isEmpty()) centavos else centavos * 1_000
}

/** The possible amounts, and the note. With one amount it is not in the note; with several, all stay. */
private fun takeAmounts(words: List<Word>, marks: MutableList<Mark>, loan: Boolean): Pair<List<Amount>, String> {
    val numbers = words.indices.mapNotNull { index ->
        val word = words[index]
        if (!word.free) null else amountOf(word.raw)?.let { index to it }
    }

    // A number, with a "P" before it or "pesos" after it.
    fun whole(index: Int): IntRange {
        val before = words.getOrNull(index - 1)
        val after = words.getOrNull(index + 1)
        val first = if (before != null && before.free && before.raw.lowercase() in CURRENCY) index - 1 else index
        val last = if (after != null && after.free && after.plain in PESOS) index + 1 else index
        return first..last
    }

    // A word the owner made plain text is kept, even at an end of the note.
    val edges = if (loan) NOTE_EDGES + LOAN_EDGES else NOTE_EDGES
    fun Word.atEdge() = !asText && (plain.isEmpty() || plain in edges)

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
