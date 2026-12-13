package com.philkes.notallyx.core.ui.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.cancel
import com.philkes.notallyx.core.ui.platform.clickableHoverIcon
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.hide_password
import com.philkes.notallyx.save
import com.philkes.notallyx.show_password
import org.jetbrains.compose.resources.stringResource

@Composable
fun TextInputDialog(
    title: String,
    onDismissRequest: () -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialValue: String = "",
    hint: String? = null,
    message: String? = null,
    isPassword: Boolean = false,
    positiveButtonText: String = stringResource(Res.string.save),
    negativeButtonText: String = stringResource(Res.string.cancel),
) {
    var text by remember { mutableStateOf(initialValue) }
    var passwordVisible by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    fun submitIfValid() {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            onConfirm(trimmed)
        }
    }

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            Column {
                if (!message.isNullOrEmpty()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = hint?.let { { Text(it) } },
                    singleLine = true,
                    visualTransformation =
                        if (isPassword && !passwordVisible) PasswordVisualTransformation()
                        else VisualTransformation.None,
                    trailingIcon =
                        if (isPassword) {
                            {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.clickableHoverIcon(),
                                ) {
                                    Icon(
                                        imageVector =
                                            if (passwordVisible) Icons.Default.VisibilityOff
                                            else Icons.Default.Visibility,
                                        contentDescription =
                                            stringResource(
                                                if (passwordVisible) Res.string.hide_password
                                                else Res.string.show_password
                                            ),
                                    )
                                }
                            }
                        } else null,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType =
                                if (isPassword) KeyboardType.Password else KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                    modifier =
                        Modifier.fillMaxWidth().focusRequester(focusRequester).onPreviewKeyEvent {
                            event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                submitIfValid()
                                true
                            } else false
                        },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submitIfValid() },
                enabled = text.trim().isNotEmpty(),
            ) {
                Text(positiveButtonText)
            }
        },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text(negativeButtonText) } },
    )
}

@Composable
fun DualTextInputDialog(
    title: String,
    onDismissRequest: () -> Unit,
    onConfirm: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    initialValue1: String = "",
    initialValue2: String = "",
    hint1: String? = null,
    hint2: String? = null,
    message: String? = null,
    positiveButtonText: String = stringResource(Res.string.save),
    negativeButtonText: String = stringResource(Res.string.cancel),
) {
    var text1 by remember { mutableStateOf(initialValue1) }
    var text2 by remember { mutableStateOf(initialValue2) }
    val focusRequester1 = remember { FocusRequester() }
    val focusRequester2 = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focusRequester1.requestFocus() } }

    fun submitIfValid() {
        if (text1.trim().isNotEmpty()) {
            onConfirm(text1.trim(), text2.trim())
        }
    }

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            Column {
                if (!message.isNullOrEmpty()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = text1,
                    onValueChange = { text1 = it },
                    label = hint1?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions =
                        KeyboardActions(
                            onNext = { runCatching { focusRequester2.requestFocus() } }
                        ),
                    modifier =
                        Modifier.fillMaxWidth().focusRequester(focusRequester1).onPreviewKeyEvent {
                            event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                runCatching { focusRequester2.requestFocus() }
                                true
                            } else false
                        },
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text2,
                    onValueChange = { text2 = it },
                    label = hint2?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                    modifier =
                        Modifier.fillMaxWidth().focusRequester(focusRequester2).onPreviewKeyEvent {
                            event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                submitIfValid()
                                true
                            } else false
                        },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { submitIfValid() },
                enabled = text1.trim().isNotEmpty(),
            ) {
                Text(positiveButtonText)
            }
        },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text(negativeButtonText) } },
    )
}

@Preview
@Composable
private fun TextInputDialogPreview() {
    NotallyXTheme {
        TextInputDialog(
            title = "Enter Label Name",
            hint = "Label name",
            onDismissRequest = {},
            onConfirm = {},
        )
    }
}

@Preview
@Composable
private fun DualTextInputDialogPreview() {
    NotallyXTheme {
        DualTextInputDialog(
            title = "Enter Credentials",
            hint1 = "Username",
            hint2 = "Password",
            onDismissRequest = {},
            onConfirm = { _, _ -> },
        )
    }
}
