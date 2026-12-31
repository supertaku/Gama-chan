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
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.OwedToMeLook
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
    onNewLoan: () -> Unit,
    onNewInstallment: () -> Unit,
) {
    val today = LocalDate.now()
    val loans = remember(book, today) { book.loans(today) }
    val installments = remember(book, today) { book.allInstallments(today) }

    if (loans.isEmpty && installments.isEmpty()) {
        EmptyNote(book, stringResource(R.string.loans_empty), Clip.COMFORTABLE, "loans_empty")
    }
    if (installments.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            val total = stringResource(R.string.a_month, formatPesos(installments.sumOf { it.share }))
            CardHeading(stringResource(R.string.installments_header), total, "total_installments")
            installments.forEach { row -> InstallmentRow(row, book, today) { onInstallment(row.entry.transaction.id) } }
        }
    }
    if (loans.iOwe.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.loans_i_owe), formatPesos(loans.iOweTotal), "total_i_owe")
            loans.iOwe.forEach { row -> PersonRow(row, today) { onPerson(row.person) } }
        }
    }
    if (loans.owedToMe.isNotEmpty()) {
        FloatingCard(Modifier.rise(2)) {
            CardHeading(stringResource(R.string.loans_owed_to_me), formatPesos(loans.owedToMeTotal), "total_owed_to_me")
            loans.owedToMe.forEach { row -> PersonRow(row, today) { onPerson(row.person) } }
        }
    }
    WideButton(stringResource(R.string.loan_new), onNewLoan, Modifier.rise(3).testTag("add_loan"))
    // Only something bought with a card or pay later can be paid in installments.
    if (book.accounts.any { it.kind.isCard && !it.hidden }) {
        WideButton(
            stringResource(R.string.installment_new),
            onNewInstallment,
            Modifier.rise(3).testTag("add_installment"),
        )
    }
}

/** What an installment is for: what the owner wrote, or else its category. */
internal fun InstallmentState.title(category: AccountRow?): String = entry.note.ifBlank { category?.name.orEmpty() }.capitalized()

internal fun InstallmentState.category(book: Book): AccountRow? {
    val id = (entry.transaction.event as Event.Installment).category.id
    return book.accounts.find { it.id == id }
}

@Composable
internal fun InstallmentRow(row: InstallmentState, book: Book, today: LocalDate, onClick: () -> Unit) {
    val category = row.category(book)
    val look = category?.look ?: CategoryLook.OTHER
    ItemRow(
        name = row.title(category),
        note = listOf(
            pluralStringResource(R.plurals.paid_of, row.count, row.paid, row.count),
            stringResource(R.string.next_on, shortDay(row.next, today)),
            row.card.name,
        ).joinToString(" · "),
        amount = formatPesos(row.share),
        onClick = onClick,
        modifier = Modifier.testTag("installment_${row.entry.transaction.id}"),
        bar = { GrowBar(row.paid.toFloat() / row.count, look.color) },
    ) { CategoryTile(look) }
}

@Composable
private fun PersonRow(row: PersonLoan, today: LocalDate, onClick: () -> Unit) {
    val next = row.next
    val overdue = next != null && next.date < today
    ItemRow(
        name = row.person.name,
        note = personNote(row, today),
        amount = formatPesos(row.left),
        onClick = onClick,
        modifier = Modifier.testTag("loan_row_${row.person.id}"),
        noteColor = if (overdue) MaterialTheme.colorScheme.error else softer(),
    ) { CategoryTile(if (row.person.kind == AccountKind.I_OWE) IOweLook else OwedToMeLook) }
}

/** How a loan stands, in a few words: what is planned next, or that it is not counted yet. */
@Composable
internal fun personNote(row: PersonLoan, today: LocalDate): String {
    val next = row.next
    return when {
        row.person.kind == AccountKind.OWES_ME -> stringResource(R.string.loans_not_counted)
        row.left <= 0 -> stringResource(R.string.loans_paid_off)
        next == null -> ""
        else -> stringResource(
            if (next.date < today) R.string.loans_overdue else R.string.loans_next,
            formatPesos(next.item.amount),
            shortDay(next.date, today),
        )
    }
}
