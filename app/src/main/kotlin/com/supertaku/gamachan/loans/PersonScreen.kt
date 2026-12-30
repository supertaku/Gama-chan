package com.supertaku.gamachan.loans

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.FormScreen

/** Another name for someone on a loan. Every entry with them shows it. */
@Composable
fun PersonScreen(
    form: Form.Person,
    message: String?,
    onChange: (Form.Person) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    FormScreen(
        title = stringResource(R.string.person_rename),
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
        Text(stringResource(R.string.person_rename_note))
    }
}
