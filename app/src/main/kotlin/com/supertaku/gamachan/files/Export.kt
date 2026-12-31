package com.supertaku.gamachan.files

import com.supertaku.gamachan.data.Contents
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.engine.SystemAccounts
import java.math.BigDecimal
import java.time.LocalDate

// Files for other programs. Neither is locked with a password, and neither can be restored into the app.

private val HEADINGS = listOf(
    "Date", "Type", "Account", "Category, person or other account", "Amount", "Fee or interest", "Fee category",
    "Months", "First month", "Ended on", "Note",
)

private val TYPES = mapOf(
    "income" to "Income",
    "expense" to "Expense",
    "transfer" to "Transfer",
    "card_purchase" to "Card purchase",
    "card_payment" to "Card payment",
    "card_charge" to "Card interest or fee",
    "installment" to "Installment purchase",
    "running_installment" to "Running installment",
    "refund" to "Refund",
    "borrow" to "Borrowed",
    "repay" to "Repayment",
    "lend" to "Lent",
    "collect" to "Collected",
    "give_up_loan" to "Loan given up",
    "card_purchase_for_someone" to "Card purchase for someone",
    "balance_correction" to "Balance correction",
    "opening_balance" to "Opening balance",
)

// The accounts the app always has, which are not saved with the others.
private val OWN_NAMES = mapOf(
    SystemAccounts.OPENING_BALANCE.id to "Opening balance",
    SystemAccounts.CORRECTION.id to "Correction",
    SystemAccounts.UNTRACKED_SPENDING.id to "Untracked spending",
    SystemAccounts.FEES.id to "Fees",
    SystemAccounts.INTEREST.id to "Interest",
)

// A spreadsheet may run a cell that starts with one of these.
private const val FORMULA_STARTS = "=+-@\t\r\n"

/** A cell of words. An apostrophe in front keeps a spreadsheet from running it as a formula. */
internal fun csvText(text: String): String {
    val safe = if (text.isNotEmpty() && text.first() in FORMULA_STARTS) "'$text" else text
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

/** A cell of money, as a plain number such as -1250.50, so that a spreadsheet can add it up. */
internal fun csvAmount(centavos: Long?): String =
    if (centavos == null) "" else BigDecimal.valueOf(centavos, 2).toPlainString()

private fun day(value: Any?): String = (value as Long?)?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty()

/** Every entry as a table, oldest first. It starts with a mark that tells a spreadsheet it is UTF-8. */
fun Contents.toCsv(): ByteArray {
    // What the owner calls them comes before what the app does.
    val said = tables["settings"].orEmpty().firstOrNull().orEmpty()
    val own = listOf("feesName" to OwnName.FEES, "interestName" to OwnName.INTEREST, "untrackedName" to OwnName.UNTRACKED)
        .mapNotNull { (column, name) -> (said[column] as String?)?.let { name.accountId to it } }
    val names = OWN_NAMES + own + tables.getValue("accounts").associate { it["id"] as Long to it["name"] as String }
    fun name(id: Any?): String = csvText((id as Long?)?.let { names[it] }.orEmpty())

    val entries = tables.getValue("transactions").sortedWith(compareBy({ it["date"] as Long }, { it["id"] as Long }))
    val lines = entries.map { row ->
        val type = row["type"] as String
        listOf(
            day(row["date"]),
            csvText(TYPES[type] ?: type),
            name(row["accountId"]),
            name(row["otherId"]),
            csvAmount(row["amount"] as Long),
            // Of a running installment it is a count and not money, and has no category.
            csvAmount((row["extra"] as Long?).takeIf { row["extraCategoryId"] != null }),
            // Only a fee or interest has a category of its own.
            name(row["extraCategoryId"].takeIf { (row["extra"] as Long? ?: 0L) != 0L }),
            (row["months"] as Long?)?.toString().orEmpty(),
            csvText(row["firstMonth"] as String? ?: ""),
            day(row["endedOn"]),
            csvText(row["note"] as String? ?: ""),
        ).joinToString(",")
    }
    val all = listOf(HEADINGS.joinToString(",") { csvText(it) }) + lines
    return ("\uFEFF" + all.joinToString("") { "$it\r\n" }).toByteArray(Charsets.UTF_8)
}

/** Every table and setting, the same as inside a backup, for another program to read. */
fun Backup.toExportJson(): ByteArray = toJson()
    .put("note", "Amounts are in centavos. Dates are days since 1970-01-01.")
    .toString(2)
    .toByteArray(Charsets.UTF_8)
