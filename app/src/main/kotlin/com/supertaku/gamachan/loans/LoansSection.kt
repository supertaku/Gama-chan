package com.supertaku.gamachan.loans

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.InstallmentState
import com.supertaku.gamachan.cards.allInstallments
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.aside
import com.supertaku.gamachan.plan.asideText
import com.supertaku.gamachan.plan.bill
import com.supertaku.gamachan.plan.setAsideFor
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate

/**
 * The Loans part of the Plan tab: every installment on top, then who I owe and who owes me, with what is left. A tap on
 * any of them opens its sheet.
 */
@Composable
fun LoansList(
    book: Book,
    onPerson: (AccountRow) -> Unit,
    onInstallment: (Long) -> Unit,
    /** Opens the next payment of an installment without a card. */
    onDue: (Due) -> Unit,
    onNewLoan: (Boolean?) -> Unit,
    onNewInstallment: () -> Unit,
) {
    val today = currentDay()
    val loans = remember(book, today) { book.loans(today) }
    val installments = remember(book, today) { book.allInstallments(today) }
    val newLoan = stringResource(R.string.loan_new)
    val newInstallment = stringResource(R.string.installment_new)
    val direct = remember(book, today) { book.directInstallments(today) }
    val noInstallment = installments.isEmpty() && direct.isEmpty()

    if (loans.isEmpty && noInstallment) {
        EmptyNote(book, stringResource(R.string.loans_empty), Clip.COMFORTABLE, "loans_empty")
    }
    if (!noInstallment) {
        FloatingCard(Modifier.rise(0)) {
            val monthly = installments.sumOf { it.share } + direct.sumOf { book.monthly(it.item) }
            val total = stringResource(R.string.a_month, formatPesos(monthly))
            val addInstallment = HeadingAdd(newInstallment, "add_installment", onNewInstallment)
            CardHeading(stringResource(R.string.installments_header), total, "total_installments", addInstallment)
            installments.forEach { row -> InstallmentRow(row, book, today) { onInstallment(row.entry.transaction.id) } }
            direct.forEach { row -> DirectRow(row, book, today) { onDue(row.next) } }
        }
    }
    if (loans.iOwe.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.loans_i_owe), formatPesos(loans.iOweTotal), "total_i_owe", HeadingAdd(newLoan, "add_i_owe") { onNewLoan(true) })
            loans.iOwe.forEach { row -> PersonRow(row, book, today) { onPerson(row.person) } }
        }
    }
    if (loans.owedToMe.isNotEmpty()) {
        FloatingCard(Modifier.rise(2)) {
            CardHeading(stringResource(R.string.loans_owed_to_me), formatPesos(loans.owedToMeTotal), "total_owed_to_me", HeadingAdd(newLoan, "add_owed_to_me") { onNewLoan(false) })
            loans.owedToMe.forEach { row -> PersonRow(row, book, today) { onPerson(row.person) } }
        }
    }
    // With nothing to stand beside yet, each has a button of its own.
    if (loans.isEmpty) WideButton(newLoan, { onNewLoan(null) }, Modifier.rise(3).testTag("add_loan"))
    if (noInstallment) {
        WideButton(
            newInstallment,
            onNewInstallment,
            Modifier.rise(3).testTag("add_installment"),
        )
    }
}

/** An installment paid from the owner's own money, with whether the next payment is set aside. */
@Composable
internal fun DirectRow(row: DirectInstallment, book: Book, today: LocalDate, onClick: () -> Unit) {
    val look = book.accounts.find { it.id == row.item.categoryId }?.look ?: CategoryLook.OTHER
    val aside = remember(book, row) { book.setAsideFor(row.next.bill).aside(row.item.amount) }
    ItemRow(
        name = row.item.name,
        note = listOfNotNull(
            pluralStringResource(R.plurals.paid_of, row.count, row.paid, row.count),
            stringResource(R.string.next_on, shortDay(row.next.date, today)),
            asideText(book, row.item, aside),
        ).joinToString(" · "),
        amount = formatPesos(row.item.amount),
        onClick = onClick,
        modifier = Modifier.testTag("direct_${row.item.id}"),
        noteColor = if (row.next.date < today) MaterialTheme.colorScheme.error else softer(),
        bar = { GrowBar(row.paid.toFloat() / row.count, look.color) },
    ) { CategoryTile(look) }
}

/** What an installment is for: what the owner wrote, or else its category. */
internal fun InstallmentState.title(category: AccountRow?): String = entry.note.ifBlank { category?.name.orEmpty() }.capitalized()

internal fun InstallmentState.category(book: Book): AccountRow? {
    val id = (entry.transaction.event as Event.Installment).category.id
    return book.accounts.find { it.id == id }
}

@Composable
internal fun InstallmentRow(
    row: InstallmentState,
    book: Book,
    today: LocalDate,
    /** Whether to say what it was bought with. Its own page has said so already. */
    named: Boolean = true,
    onClick: () -> Unit,
) {
    val category = row.category(book)
    val look = category?.look ?: CategoryLook.OTHER
    ItemRow(
        name = row.title(category),
        note = listOfNotNull(
            pluralStringResource(R.plurals.paid_of, row.count, row.paid, row.count),
            stringResource(R.string.next_on, shortDay(row.next, today)),
            if (named) stringResource(R.string.bill_by_card, row.card.name) else null,
        ).joinToString(" · "),
        amount = formatPesos(row.share),
        onClick = onClick,
        modifier = Modifier.testTag("installment_${row.entry.transaction.id}"),
        bar = { GrowBar(row.paid.toFloat() / row.count, look.color) },
    ) { CategoryTile(look) }
}

@Composable
private fun PersonRow(row: PersonLoan, book: Book, today: LocalDate, onClick: () -> Unit) {
    val next = row.next
    val overdue = next != null && next.date < today
    ItemRow(
        name = row.person.name,
        note = personNote(row, book, today),
        amount = formatPesos(row.left),
        onClick = onClick,
        modifier = Modifier.testTag("loan_row_${row.person.id}"),
        noteColor = if (overdue) MaterialTheme.colorScheme.error else softer(),
    ) { PersonTile(row.person) }
}

/** How a loan stands, in a few words: what is planned next, or that it is not counted yet. */
@Composable
internal fun personNote(row: PersonLoan, book: Book, today: LocalDate): String {
    val next = row.next
    return when {
        row.person.kind == AccountKind.OWES_ME -> stringResource(R.string.loans_not_counted)
        row.left <= 0 -> stringResource(R.string.loans_paid_off)
        next == null -> ""
        else -> stringResource(
            if (next.date < today) R.string.loans_overdue else R.string.loans_next,
            formatPesos(next.item.amount),
            shortDay(next.date, today),
        ) + asideText(book, next.item, book.setAsideFor(next.bill).aside(next.item.amount))?.let { " · $it" }.orEmpty()
    }
}
