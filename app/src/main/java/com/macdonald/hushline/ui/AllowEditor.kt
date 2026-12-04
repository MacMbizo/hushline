package com.macdonald.hushline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.macdonald.hushline.core.AllowInput
import com.macdonald.hushline.data.AllowedNumberEntity

/** Adds a number when [entry] is null, otherwise edits it. */
@Composable
fun AllowEditor(
    entry: AllowedNumberEntity?,
    otherNumbers: List<String>,
    homeCode: String,
    onDismiss: () -> Unit,
    onSave: (number: String, note: String) -> Unit,
    onDelete: () -> Unit,
) {
    var number by rememberSaveable { mutableStateOf(entry?.number.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(entry?.label.orEmpty()) }
    val input = remember(number, otherNumbers, homeCode) { AllowInput.check(number, otherNumbers, homeCode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "Always allow a number" else "Edit allowed number") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone number") },
                    supportingText = { Text(explain(input)) },
                    isError = input !is AllowInput.Valid && input !is AllowInput.Empty,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = input is AllowInput.Valid,
                onClick = { if (input is AllowInput.Valid) onSave(input.number, note.trim()) },
            ) { Text("Save") }
        },
        dismissButton = {
            if (entry != null) {
                TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun explain(input: AllowInput): String = when (input) {
    AllowInput.Empty -> "The whole number, for example +213 551 23 45 67"
    AllowInput.NotANumber -> "This is not a phone number"
    AllowInput.NeedsCode -> "Start with + and the country code, or with 0 for a local number"
    AllowInput.TooShort -> "Type the whole number"
    is AllowInput.Duplicate -> "${showNumber(input.number)} is already in your list"
    is AllowInput.Valid ->
        listOfNotNull("${showNumber(input.number)} will always get through", input.country?.let { "($it)" }).joinToString(" ")
}
