package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.isCategory
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import java.io.Serializable
import java.time.DayOfWeek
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
enum class Meaning { AMOUNT, DATE, ACTION, ACCOUNT, CATEGORY, PERSON }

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
)

/** One entry to a line, or separated by ";". [plain] is where the owner made words plain text. */
fun readLines(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    budgets: List<BudgetRow> = emptyList(),
): List<ReadLine> = segments(text).map { (start, line) -> readLine(line, accounts, today, plain, start, budgets) }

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

private val LEND_WORDS = setOf(
    "lent", "lend", "pahiram", "nagpahiram", "pinahiram", "pinahiraman", "pautang", "nagpautang", "pinautang",
    "pinautangan",
)
private val BORROW_WORDS =
    setOf("borrow", "borrowed", "umutang", "nangutang", "inutang", "humiram", "hiniram", "nanghiram")

// Either side says these. "utang" is also what a card debt is called, so paying one by name is a card payment.
private const val UTANG = "utang"
private val EITHER_WORDS = setOf(UTANG, "hiram")
private val REPAY_WORDS = setOf("repaid", "repay")
private val COLLECT_WORDS = setOf("collected", "nakolekta", "kinolekta", "siningil")
private val LOAN_WORDS = LEND_WORDS + BORROW_WORDS + EITHER_WORDS

// With "ako", these say that it was done to the speaker.
private val DONE_TO_ME = setOf("pinahiram", "pinahiraman", "pinautang", "pinautangan", "inutang", "hiniram")
private val ME_WORDS = setOf("me", "akin", "sakin", "saakin")

// May stand before the loan word without saying who did it.
private val BEFORE_ACTION = setOf("i", "ako", "ko", "nag", "na", "ng", "sa", "ang", "po", "just", "also", "nga", "pa")

private val NOT_NAMES = BEFORE_ACTION + ME_WORDS + LOAN_WORDS + setOf(
    "a", "an", "the", "my", "some", "of", "for", "at", "on", "and", "to", "from", "with", "kay", "si", "ni", "mo",
    "him", "her", "them", "his", "their", "kanya", "kanila", "siya", "sila", "money", "pera", "cash", "back",
    "again", "ulit", "lang", "yung", "p", "php", "peso", "pesos",
)

// A name goes on after these.
private val TITLES = setOf(
    "ate", "kuya", "tita", "tito", "lola", "lolo", "nanay", "tatay", "mama", "papa", "ninong", "ninang", "sir",
    "maam", "mang", "aling",
)

// The word before a new name, the surest first.
private val NAME_MARKERS = listOf(setOf("kay"), setOf("si", "ni"), setOf("to", "from"))

// Left over at an end of a loan's note once the person and the loan word are out.
private val LOAN_EDGES = setOf("i", "ako", "ko", "nag", "may", "kay", "si", "ni", "to", "from", "kanya", "me", "sakin")

private const val NAME_LIMIT = 40
private val TRANSFER_WORDS =
    setOf("transfer", "transferred", "lipat", "nilipat", "ilipat", "naglipat", "maglipat", "nagtransfer")
// Not "withdrawal": a "withdrawal fee" is money spent.
private val WITHDRAW_WORDS = setOf("withdraw", "withdrew", "withdrawn", "nagwithdraw", "magwithdraw", "winithdraw")
private val REFUND_WORDS = setOf("refund", "refunded", "narefund", "nirefund", "irefund")
private val RECEIVED_WORDS = setOf("received", "receive", "natanggap", "nareceive")
private val PAID_WORDS = setOf("paid", "bayad", "nagbayad", "binayad", "binayaran", "bayaran")

// These mean something only beside a card: elsewhere "down payment" or "overtime pay" is just the item.
// A down payment is money spent even beside a card.
private val PAY_WORDS = setOf("pay", "payment")
private val FEE_WORDS = setOf("fee", "charge")
private val SPENT_WORDS = setOf("spent", "spend", "gastos", "gumastos", "nagastos", "ginastos")
private val SALARY_WORDS = setOf("salary", "sweldo", "suweldo", "sahod")

// After a + or -, these say what the money is, as a category does.
private val EXPENSE_NAMES = setOf("expense", "expenses", "gastos", "gastusin")
private val INCOME_NAMES = setOf("income", "kita")

private val FROM_WORDS = setOf("from", "galing", "mula")
private val TO_WORDS = setOf("to", "into", "sa", "papunta", "papuntang")

// Removed only when they sit right before an account.
private val ACCOUNT_WORDS = FROM_WORDS + TO_WORDS +
    setOf("using", "via", "gamit", "with", "on", "thru", "through", "ng", "my", "the", "yung", "ang")

private val DATE_WORDS = setOf("on", "last", "noong", "nung", "nong")
private val NOTE_EDGES = setOf("on", "for", "sa", "ng", "of", "at", "na")

private val WEEKDAYS = mapOf(
    "monday" to DayOfWeek.MONDAY, "lunes" to DayOfWeek.MONDAY,
    "tuesday" to DayOfWeek.TUESDAY, "martes" to DayOfWeek.TUESDAY,
    "wednesday" to DayOfWeek.WEDNESDAY, "miyerkules" to DayOfWeek.WEDNESDAY,
    "thursday" to DayOfWeek.THURSDAY, "huwebes" to DayOfWeek.THURSDAY,
    "friday" to DayOfWeek.FRIDAY, "biyernes" to DayOfWeek.FRIDAY,
    "saturday" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY,
    "sunday" to DayOfWeek.SUNDAY, "linggo" to DayOfWeek.SUNDAY,
)

private val MONTHS: Map<String, Int> = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
).flatMapIndexed { index, name -> listOf(name to index + 1, name.take(3) to index + 1) }.toMap() +
    ("sept" to 9)

private val DAY_OF_MONTH = Regex("""(\d{1,2})(?:st|nd|rd|th)?[.,!?)]*""")

private val AMOUNT = Regex("""(?:php|p|₱)?(\d[\d,]*(?:\.\d*)?|\.\d+)(k)?(?:php)?""", RegexOption.IGNORE_CASE)
private val CURRENCY = setOf("p", "php", "₱")
private val PESOS = setOf("peso", "pesos", "php")

/** [start] is where [text] begins in what was typed, which the marks and [plain] count from. */
fun readLine(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    start: Int = 0,
    budgets: List<BudgetRow> = emptyList(),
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
    val categories = findCategories(words, accounts, budgets)
    val date = takeDate(words, today, marks)
    val card = named.any { it.account.kind.isCard }
    val signed = takeSign(words, card, categories.map { it.first.category }, marks)
    val (said, salary) = takeAction(words, card, cashIn, cashOut, marks)
    // Words such as "paid" or "salary" say more than a sign does.
    val action = said ?: signed
    val who = takeWho(words, accounts, action, marks)
    val (amounts, note) = takeAmounts(words, marks, loan = who.action in LOAN_ACTIONS)

    // Last, so that a word which is also the action, such as "salary", is marked once.
    // The longest first, so that a budget called "Food delivery" is not marked as Food.
    categories.sortedByDescending { it.second.count() }.forEach { (named, place) ->
        val found = mark(words, place, Meaning.CATEGORY, named.category)
        if (marks.none { it.span.start < found.span.end && found.span.start < it.span.end }) marks += found
    }

    return ReadLine(
        text = text,
        action = who.action,
        date = date,
        amounts = amounts,
        accounts = named,
        categories = categories.map { it.first },
        note = note,
        salary = salary,
        marks = marks.sortedBy { it.span.start },
        plainWords = words.filter { it.asText }.map { it.raw },
        person = who.person,
        theyActed = who.theyActed,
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
    val categories = accounts.filter { it.kind.isCategory && !it.hidden }
    val named = budgets.filter { it.name.isNotEmpty() }.mapNotNull { budget ->
        categories.find { it.id == budget.categoryId }?.let { NamedCategory(it, budget) to budget.name }
    } + categories.map { NamedCategory(it) to it.name }
    return named.flatMap { (what, name) -> places(words, name).map { what to it } }
        .sortedWith(compareBy({ it.second.last }, { it.second.count() }))
}

/**
 * What a + or - means, whatever the order of the words: a plus is money in and a minus is money out. Money in
 * for something that is spent on, as in "+ 200 Jollibee Food", or back onto a [card], is money that came back.
 * Null without a sign.
 */
private fun takeSign(
    words: List<Word>,
    card: Boolean,
    categories: List<AccountRow>,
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
    val general = words.lastOrNull { it.free && (it.plain in EXPENSE_NAMES || it.plain in INCOME_NAMES) }?.also {
        it.used = true
        marks += Mark(it.span, Meaning.ACTION)
    }
    val earned = general?.plain in INCOME_NAMES || categories.any { it.kind == AccountKind.INCOME }
    val bought = general?.plain in EXPENSE_NAMES || categories.any { it.kind == AccountKind.EXPENSE }
    return when {
        !plus -> Action.SPENT
        // A card takes no income.
        card || bought && !earned -> Action.REFUND
        else -> Action.INCOME
    }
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
