package com.supertaku.gamachan.receipt

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.supertaku.gamachan.R

/** What is said over the tabs while a picture is read, or when one cannot be had at all. */
@Composable
fun ReceiptDialogs(receipts: ReceiptController) {
    if (receipts.reading) {
        // Still and quiet. Back cancels too; a stray tap beside it does not.
        AlertDialog(
            onDismissRequest = receipts::cancel,
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.receipt_reading), Modifier.testTag("reading")) },
            text = { Text(stringResource(R.string.receipt_reading_note)) },
            confirmButton = {},
            dismissButton = {
                TextButton(receipts::cancel, Modifier.testTag("cancel_reading")) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    val problem = receipts.problem
    if (problem != null) {
        AlertDialog(
            onDismissRequest = receipts::problemSeen,
            text = { Text(stringResource(problem), Modifier.testTag("receipt_problem")) },
            confirmButton = {
                TextButton(receipts::problemSeen, Modifier.testTag("receipt_problem_ok")) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}
