package com.macdonald.hushline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.data.Backup
import com.macdonald.hushline.data.toAppSettings

/** "Zimbabwe (+263)" */
fun codeLabel(code: String): String = listOfNotNull(Countries.nameFor(code), "($code)").joinToString(" ")

fun keepLabel(days: Int?): String = when (days) {
    null -> "Until I clear them"
    365 -> "1 year"
    else -> "$days days"
}

@Composable
fun TrustedCountriesDialog(codes: Set<String>, homeCode: String, onChange: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    if (adding) {
        CountryPicker(
            onDismiss = { adding = false },
            onPick = {
                adding = false
                onChange(codes + it.code)
            },
            title = "Let through",
            include = { Countries.canBeHome(it) && it.code != homeCode && it.code !in codes },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Countries to let through") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("“All foreign numbers” does not block these. A blocked prefix still does.")
                for (code in codes.sorted()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(codeLabel(code), Modifier.weight(1f))
                        TextButton(
                            onClick = { onChange(codes - code) },
                            modifier = Modifier.semantics { contentDescription = "Remove ${codeLabel(code)}" },
                        ) { Text("Remove") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = { adding = true }) { Text("Add a country") } },
    )
}

@Composable
fun KeepDialog(current: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keep blocked calls") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Text("Older calls are deleted from Hushline’s list straight away. The phone’s own call history is not changed.")
                for (days in listOf(null, 365, 90, 30)) {
                    ChoiceRow(keepLabel(days), null, days == current) { onPick(days) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun BackupDialog(onSave: () -> Unit, onRestore: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Back up and restore") },
        text = {
            Text(
                "A backup is a file with your prefixes, always-allowed numbers and settings. " +
                    "It is not encrypted, and it does not include the list of blocked calls.",
            )
        },
        confirmButton = { TextButton(onClick = onSave) { Text("Save a backup") } },
        dismissButton = { TextButton(onClick = onRestore) { Text("Restore from a file") } },
    )
}

@Composable
fun RestoreDialog(backup: Backup, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val settings = backup.settings.toAppSettings()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore this backup?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Blocked prefixes: ${backup.rules.size}\nAlways allowed: ${backup.allowed.size}")
                Text(
                    "Home country: ${codeLabel(settings.homeCode)}\n" +
                        "All foreign numbers: ${if (settings.blockForeign) "blocked" else "not blocked"}",
                )
                if (backup.skipped > 0) Text("Left out because they are not valid: ${backup.skipped}")
                Text("This replaces your settings and adds to your lists. Nothing is removed from them.")
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PrivacyDialog(policyUrl: String, onCopyUrl: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacy policy") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hushline works completely offline on this phone. Nothing leaves your device.")
                Text("• Internet: never requested.\n• Contacts: never requested. Android lets saved contacts ring through before Hushline is asked.")
                Text("• Rules, settings and the blocked-call list stay on this device and are excluded from cloud backup.")
                Text("• Open-source licence: AGPL-3.0.")
                Text("Full policy:\n$policyUrl")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = onCopyUrl) { Text("Copy link") } },
    )
}
