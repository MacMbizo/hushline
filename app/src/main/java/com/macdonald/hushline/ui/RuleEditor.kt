package com.macdonald.hushline.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.Country
import com.macdonald.hushline.core.RuleInput
import com.macdonald.hushline.data.RuleEntity

/** Adds a rule when [rule] is null, otherwise edits it. */
@Composable
fun RuleEditor(
    rule: RuleEntity?,
    otherPrefixes: List<String>,
    homeCode: String,
    onDismiss: () -> Unit,
    onSave: (prefix: String, note: String, silence: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var prefix by rememberSaveable { mutableStateOf(rule?.prefix.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(rule?.label.orEmpty()) }
    var silence by rememberSaveable { mutableStateOf(rule?.silence ?: false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val input = remember(prefix, otherPrefixes, homeCode) { RuleInput.check(prefix, otherPrefixes, homeCode) }

    if (picking) {
        CountryPicker(
            onDismiss = { picking = false },
            onPick = {
                prefix = it.code
                picking = false
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rule == null) "Block a prefix" else "Edit prefix") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Country code or start of number") },
                    supportingText = { Text(explain(input)) },
                    isError = input !is RuleInput.Valid && input !is RuleInput.Empty,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                TextButton(onClick = { picking = true }) { Text("Choose a country") }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Column(Modifier.selectableGroup()) {
                    ChoiceRow("Reject", "Cuts the caller off", !silence) { silence = false }
                    ChoiceRow("Silence", "Shows on screen without ringing, then as a missed call", silence) { silence = true }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = input is RuleInput.Valid,
                onClick = { if (input is RuleInput.Valid) onSave(input.prefix, note.trim(), silence) },
            ) { Text("Save") }
        },
        dismissButton = {
            if (rule != null) {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun explain(input: RuleInput): String = when (input) {
    RuleInput.Empty -> "For example +213, or +21355 for part of a country"
    RuleInput.NotANumber -> "Use digits only, with or without a + in front"
    is RuleInput.UnknownCode -> "No country code matches ${input.prefix}"
    is RuleInput.Duplicate -> "${input.prefix} is already in your list"
    is RuleInput.Valid ->
        if (input.blocksHome) {
            "Careful: ${input.prefix} is your own country. Only saved contacts could call you."
        } else {
            "Blocks every number that starts with ${input.prefix} (${input.country})"
        }
}

@Composable
fun CountryPicker(
    onDismiss: () -> Unit,
    onPick: (Country) -> Unit,
    title: String = "Choose a country",
    include: (Country) -> Boolean = { true },
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { Countries.search(query).filter(include) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search by name or code") },
                    singleLine = true,
                )
                LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                    if (results.isEmpty()) item { Text("No match", Modifier.padding(vertical = 14.dp)) }
                    items(results, key = { it.name + it.code }) { country ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(country) }.padding(vertical = 14.dp)) {
                            Text(country.name, Modifier.weight(1f))
                            Text(country.code, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
