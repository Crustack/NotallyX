package com.philkes.notallyx.feature.settings.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.cancel
import com.philkes.notallyx.export_encryption
import com.philkes.notallyx.export_encryption_hint
import com.philkes.notallyx.password
import com.philkes.notallyx.password_repeat
import com.philkes.notallyx.save
import org.jetbrains.compose.resources.stringResource

/** Asks for the password twice, since a typo would make exported files unreadable. */
@Composable
internal fun ExportPasswordDialog(onDismissRequest: () -> Unit, onConfirm: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val isValid = password.isNotBlank() && password.trim() == repeated.trim()

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(Res.string.export_encryption)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.export_encryption_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                PasswordField(password, stringResource(Res.string.password)) { password = it }
                PasswordField(repeated, stringResource(Res.string.password_repeat)) {
                    repeated = it
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password.trim()) }, enabled = isValid) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

@Composable
private fun PasswordField(value: String, label: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}
