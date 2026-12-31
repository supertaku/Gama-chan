package com.supertaku.gamachan.loans

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay

/**
 * Someone on a loan being changed: the name, which every entry with them shows, and what is done to a loan only once in
 * a while. [onPlan] opens the planned repayment with this id, or a new one, and [onGiveUp] lets go of what is left.
 */
@Composable
fun PersonScreen(
    form: Form.Person,
    book: Book,
    message: String?,
    onChange: (Form.Person) -> Unit,
    onSave: () -> Unit,
    onPlan: (Long?) -> Unit,
    onGiveUp: (left: Long) -> Unit,
    onClose: () -> Unit,
) {
    val loans = book.loans(currentDay())
    val row = (loans.iOwe + loans.owedToMe).find { it.person.id == form.id }
    FormScreen(
        title = stringResource(R.string.person_edit, form.start),
        tag = "screen_Person",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.name != form.start,
    ) {
        OutlinedTextField(
            value = form.name,
            onValueChange = { onChange(form.copy(name = it.take(40))) },
            label = { Text(stringResource(R.string.planned_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth().testTag("person_name"),
        )
        Text(
            stringResource(R.string.person_rename_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // These leave the form, so not while a new name would be lost with it.
        if (row != null && form.name == form.start) {
            if (row.person.kind == AccountKind.I_OWE) {
                TextButton({ onPlan(row.plan?.id) }, Modifier.heightIn(min = 48.dp).testTag("person_plan")) {
                    Text(stringResource(if (row.plan == null) R.string.person_plan else R.string.person_change_plan))
                }
            } else if (row.left > 0) {
                TextButton({ onGiveUp(row.left) }, Modifier.heightIn(min = 48.dp).testTag("person_give_up")) {
                    Text(stringResource(R.string.person_give_up), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
