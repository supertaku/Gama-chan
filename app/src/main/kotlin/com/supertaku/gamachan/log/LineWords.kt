package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.person
import java.time.DayOfWeek

// The words that the entry line understands, in English and Filipino. What is done with them is in LineReader.

/** What someone may start with who wants to add a loan, which is done in Plan. */
internal val LOAN_WORDS = setOf(
    "loan", "lent", "lend", "pahiram", "nagpahiram", "pinahiram", "pautang", "nagpautang", "pinautang",
    "borrow", "borrowed", "umutang", "nangutang", "inutang", "humiram", "hiniram", "nanghiram", "utang", "hiram",
)

/** The only word that a line can start with. The other two starts are a + and a -. */
internal const val TRANSFER_WORD = "transfer"
internal val REFUND_WORDS = setOf("refund", "refunded", "narefund", "nirefund", "irefund")
internal val SALARY_WORDS = setOf("salary", "sweldo", "suweldo", "sahod")

// After a + or -, these say what the money is, as a category does.
internal val EXPENSE_NAMES = setOf("expense", "expenses", "gastos", "gastusin")
internal val INCOME_NAMES = setOf("income", "kita")

internal val FROM_WORDS = setOf("from", "galing", "mula")
internal val TO_WORDS = setOf("to", "into", "sa", "papunta", "papuntang")

// Removed only when they sit right before an account.
internal val ACCOUNT_WORDS = FROM_WORDS + TO_WORDS +
    setOf("using", "via", "gamit", "with", "on", "thru", "through", "ng", "my", "the", "yung", "ang")

internal val DATE_WORDS = setOf("on", "last", "noong", "nung", "nong")
internal val NOTE_EDGES = setOf("on", "for", "sa", "ng", "of", "at", "na")

internal val WEEKDAYS = mapOf(
    "monday" to DayOfWeek.MONDAY, "lunes" to DayOfWeek.MONDAY,
    "tuesday" to DayOfWeek.TUESDAY, "martes" to DayOfWeek.TUESDAY,
    "wednesday" to DayOfWeek.WEDNESDAY, "miyerkules" to DayOfWeek.WEDNESDAY,
    "thursday" to DayOfWeek.THURSDAY, "huwebes" to DayOfWeek.THURSDAY,
    "friday" to DayOfWeek.FRIDAY, "biyernes" to DayOfWeek.FRIDAY,
    "saturday" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY,
    "sunday" to DayOfWeek.SUNDAY, "linggo" to DayOfWeek.SUNDAY,
)

internal val MONTHS: Map<String, Int> = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
).flatMapIndexed { index, name -> listOf(name to index + 1, name.take(3) to index + 1) }.toMap() +
    ("sept" to 9)

internal val DAY_OF_MONTH = Regex("""(\d{1,2})(?:st|nd|rd|th)?[.,!?)]*""")

internal val AMOUNT = Regex("""(?:php|p|₱)?(\d[\d,]*(?:\.\d*)?|\.\d+)(k)?(?:php)?""", RegexOption.IGNORE_CASE)
internal val CURRENCY = setOf("p", "php", "₱")
internal val PESOS = setOf("peso", "pesos", "php")
