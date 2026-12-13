package com.philkes.notallyx.core.ui.dialog

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.philkes.notallyx.Res
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.delete
import org.jetbrains.compose.resources.stringResource

@Composable
fun ConfirmDialog(
    message: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    positiveButtonText: String = stringResource(Res.string.delete),
    negativeButtonText: String = stringResource(Res.string.cancel),
    neutralButtonText: String? = null,
    onNeutralButtonClick: (() -> Unit)? = null,
) {
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        title = title?.let { { Text(it) } },
        text = { Text(text = message) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismissRequest()
                    onConfirm()
                },
                modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CONFIRM),
            ) {
                Text(positiveButtonText)
            }
        },
        dismissButton = {
            if (neutralButtonText != null && onNeutralButtonClick != null) {
                Row {
                    TextButton(
                        onClick = {
                            onDismissRequest()
                            onNeutralButtonClick()
                        }
                    ) {
                        Text(neutralButtonText)
                    }
                    if (negativeButtonText.isNotEmpty()) {
                        TextButton(
                            onClick = onDismissRequest,
                            modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CANCEL),
                        ) {
                            Text(negativeButtonText)
                        }
                    }
                }
            } else if (negativeButtonText.isNotEmpty()) {
                TextButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.testTag(TestTags.CONFIRM_DIALOG_CANCEL),
                ) {
                    Text(negativeButtonText)
                }
            }
        },
    )
}

@Preview
@Composable
private fun ConfirmDialogPreview() {
    NotallyXTheme {
        ConfirmDialog(
            title = "Title",
            message = "Are you sure you want to proceed?",
            onDismissRequest = {},
            onConfirm = {},
        )
    }
}
