package com.macdonald.hushline.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.NumberTest
import com.macdonald.hushline.core.ScreeningConfig

/** Inline tester card shown on the Status screen, backed by the same lookup real calls use. */
@Composable
fun NumberTesterCard(
    screeningOn: Boolean,
    homeCode: String,
    refreshKey: Any,
    loadConfig: suspend () -> ScreeningConfig,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<NumberTest>(NumberTest.Empty) }
    var paused by remember { mutableStateOf(false) }

    LaunchedEffect(text, refreshKey) {
        val config = loadConfig()
        result = NumberTest.run(text, config)
        paused = System.currentTimeMillis() < config.pausedUntilMillis
    }

    val samples = remember(homeCode) {
        listOf("+213 55 194 820", "00213 661 8890", "0213 445 678", "$homeCode 77 123 4567")
    }

    SwissCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Test a number",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Home: $homeCode",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Phone number") },
                placeholder = { Text("+213..., 00213..., or 0213...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = if (text.isEmpty()) null else ({
                    TextButton(onClick = { text = "" }) { Text("Clear") }
                }),
            )

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (sample in samples) {
                    FilterChip(
                        selected = text == sample,
                        onClick = { text = sample },
                        label = { Text(sample, fontFamily = FontFamily.Monospace) },
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Result(result, screeningOn, paused)
                }
            }
        }
    }
}

/** [loadConfig] is the same lookup a real call uses, so the answer here cannot drift from what calls get. */
@Composable
fun NumberTester(screeningOn: Boolean, loadConfig: suspend () -> ScreeningConfig, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<NumberTest>(NumberTest.Empty) }
    var paused by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        val config = loadConfig()
        result = NumberTest.run(text, config)
        paused = System.currentTimeMillis() < config.pausedUntilMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test a number") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                Column(
                    Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { Result(result, screeningOn, paused) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Result(result: NumberTest, screeningOn: Boolean, paused: Boolean) {
    when (result) {
        NumberTest.Empty -> Text(
            "Type or tap a number to see whether it would be blocked, and why.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumberTest.NotANumber -> Text(
            "This is not a phone number",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        is NumberTest.Blocked -> {
            val rule = result.rule
            val silenced = rule?.silence == true
            VerdictRow(
                label = if (silenced) "Silenced" else "Blocked",
                number = result.number,
                container = if (silenced) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                content = if (silenced) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                icon = BlockCircleIcon,
            )
            val note = rule?.label?.ifBlank { null }?.let { " ($it)" }.orEmpty()
            Text(
                if (rule != null) "Matches ${rule.prefix}$note" else "Foreign numbers are blocked",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Saved contacts still ring through.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                !screeningOn -> Warning("Screening is off, so right now it would ring.")
                paused -> Warning("Blocking is paused, so right now it would ring.")
            }
        }
        is NumberTest.Allowed -> {
            VerdictRow(
                label = "Gets through",
                number = result.number,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = CheckCircleIcon,
            )
            Text(
                if (result.alwaysAllowed) "On your always-allow list" else "Nothing blocks it",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (result.looksUnfinished) Warning("Local format — if this is an international number, put + in front.")
        }
    }
}

@Composable
private fun VerdictRow(
    label: String,
    number: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(showNumber(number), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            Countries.nameFor(number)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(shape = RoundedCornerShape(999.dp), color = container) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = content)
                Text(label, color = content, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Warning(text: String) = Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
