package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

@Composable
internal fun TextInputDialog(
    title: String,
    label: String,
    confirm: String,
    initial: String = "",
    helper: String? = null,
    multiline: Boolean = false,
    number: Boolean = false,
    maxLength: Int = if (multiline) 100000 else 200,
    valid: (String) -> Boolean = { it.isNotBlank() },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(title) { mutableStateOf(value = initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value =
                        if (number) it.filter(predicate = Char::isDigit).take(n = maxLength) else it.take(n = maxLength)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = label) },
                singleLine = !multiline,
                minLines = if (multiline) 5 else 1,
                maxLines = if (multiline) 10 else 1,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
                ),
                supportingText = if (helper != null) ({ Text(text = helper) }) else null,
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value.trim()) },
                enabled = valid(value.trim()),
            ) { Text(text = confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = "取消") } },
    )
}
