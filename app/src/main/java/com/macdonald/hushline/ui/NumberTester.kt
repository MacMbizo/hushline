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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.NumberTest
import com.macdonald.hushline.core.ScreeningConfig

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
        NumberTest.Empty -> Text("Type or paste a number to see what would happen if it called you.")
        NumberTest.NotANumber -> Text("This is not a phone number")
        is NumberTest.Blocked -> {
            val rule = result.rule
            Verdict(if (rule?.silence == true) "Silenced" else "Blocked")
            ReadAs(result.number)
            val note = rule?.label?.ifBlank { null }?.let { " ($it)" }.orEmpty()
            Text(if (rule != null) "Matches ${rule.prefix}$note" else "Foreign numbers are blocked")
            Text("It would still ring if it is a saved contact.")
            when {
                !screeningOn -> Warning("Screening is off, so right now it would ring.")
                paused -> Warning("Blocking is paused, so right now it would ring.")
            }
        }
        is NumberTest.Allowed -> {
            Verdict("Gets through")
            ReadAs(result.number)
            Text(if (result.alwaysAllowed) "On your always-allow list" else "Nothing blocks it")
            if (result.looksUnfinished) Warning("If this is an international number, put + in front.")
        }
    }
}

@Composable
private fun Verdict(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

@Composable
private fun ReadAs(number: String) =
    Text(listOfNotNull("Read as ${showNumber(number)}", Countries.nameFor(number)).joinToString(", "))

@Composable
private fun Warning(text: String) = Text(text, color = MaterialTheme.colorScheme.error)
