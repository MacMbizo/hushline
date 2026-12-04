package com.macdonald.hushline.ui

import android.content.Context
import android.telephony.PhoneNumberUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.data.BlockedCallEntity
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Date

/** Groups the digits for reading. Only for display: everything stored and compared stays ungrouped. */
fun showNumber(number: String): String = PhoneNumberUtils.formatNumber(number, "ZZ") ?: number

/** The time for today's calls, then "Yesterday", then the weekday, then the date. */
fun shortWhen(context: Context, atMillis: Long): String {
    val day = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (ChronoUnit.DAYS.between(day, LocalDate.now())) {
        0L -> android.text.format.DateFormat.getTimeFormat(context).format(Date(atMillis))
        1L -> "Yesterday"
        in 2L..6L -> day.format(DateTimeFormatter.ofPattern("EEE"))
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
}

/** Tapping the row shows the details in place; it never dials the number. */
@Composable
fun BlockedCallRow(call: BlockedCallEntity, alwaysAllowed: Boolean, onAllow: () -> Unit) {
    var open by rememberSaveable(call.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val country = remember(call.number) { Countries.nameFor(call.number) }

    SwissCard {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(onClickLabel = if (open) "Hide details" else "Show details") { open = !open }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    showNumber(call.number),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    (country ?: "Unknown country") + if (call.silenced) " · silenced" else "",
                    color = muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(shortWhen(context, call.atMillis), color = muted, style = MaterialTheme.typography.bodyMedium)
            Icon(
                imageVector = ChevronDownIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp).rotate(if (open) 180f else 0f),
                tint = muted,
            )
        }
        AnimatedVisibility(visible = open) {
            val time = DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT).format(Date(call.atMillis))
            val rule = listOfNotNull(call.rulePrefix, call.ruleLabel?.ifBlank { null }).joinToString(", ")
            Surface(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(time, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        when {
                            call.silenced -> "Silenced by $rule"
                            rule.isNotEmpty() -> "Blocked by $rule"
                            else -> "Blocked as a foreign number"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Sent by the network as ${call.rawHandle}",
                        color = muted,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (alwaysAllowed) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "On your always-allow list",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onAllow,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Always allow this number") }
                    }
                }
            }
        }
    }
}

@Composable
fun BlockedCallsScreen(
    calls: List<BlockedCallEntity>,
    allowedNumbers: Set<String>,
    insets: PaddingValues,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onAllow: (String) -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Clear blocked calls?") },
            text = { Text("This empties the list in Hushline. Your rules and the phone's own call history stay as they are.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onClear()
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(insets),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Blocked calls",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (calls.isNotEmpty()) TextButton(onClick = { confirming = true }) { Text("Clear") }
                TextButton(onClick = onBack) { Text("Done") }
            }
        }
        if (calls.isEmpty()) item { Text("None", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(calls, key = { it.id }) { call ->
            BlockedCallRow(call, call.number in allowedNumbers) { onAllow(call.number) }
        }
    }
}
