package com.macdonald.hushline.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.macdonald.hushline.core.CallAccount
import com.macdonald.hushline.core.CallEdit
import com.macdonald.hushline.core.CallKind
import com.macdonald.hushline.core.HistoryCall
import com.macdonald.hushline.data.ChangeKind
import com.macdonald.hushline.data.HistoryChangeEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val DAY_MILLIS = 86_400_000L

/** Adds a call when [call] is null, otherwise edits it. */
@Composable
fun CallEditor(
    call: HistoryCall?,
    accounts: List<CallAccount>,
    onDismiss: () -> Unit,
    onSave: (CallEdit) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var numberText by rememberSaveable { mutableStateOf(call?.number.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(if (call == null) CallKind.INCOMING else call.kind) }
    var atMillis by rememberSaveable { mutableLongStateOf(call?.atMillis ?: System.currentTimeMillis()) }
    val duration = call?.durationSeconds ?: 0
    var minutesText by rememberSaveable { mutableStateOf((duration / 60).toString()) }
    var secondsText by rememberSaveable { mutableStateOf((duration % 60).toString()) }
    var account by remember { mutableStateOf(if (call == null) accounts.firstOrNull() else call.account) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }

    val at = Instant.ofEpochMilli(atMillis).atZone(zone)
    // A hidden number may stay hidden, but a call cannot be given an empty number.
    val number = if (call != null && numberText == call.number) call.number else CallEdit.cleanNumber(numberText)
    val minutes = minutesText.ifBlank { "0" }.toLongOrNull()?.takeIf { it in 0..9_999 }
    val seconds = secondsText.ifBlank { "0" }.toLongOrNull()?.takeIf { it in 0..59 }
    val inFuture = atMillis > System.currentTimeMillis() && atMillis != call?.atMillis
    // Android's own kinds without a conversation always have no duration. An unknown kind keeps what it had.
    val hasDuration = kind?.canHaveDuration ?: false
    val newDuration = when {
        kind == null -> duration
        !hasDuration -> 0
        minutes == null || seconds == null -> null
        else -> minutes * 60 + seconds
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Keeps Save above the keyboard.
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(if (call == null) "Add a call" else "Edit call") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = numberText,
                    onValueChange = { numberText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Phone number") },
                    placeholder = { if (call != null && call.number.isEmpty()) Text("Hidden number") },
                    isError = number == null && numberText.isNotBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                MenuButton("Type: ${kind?.label ?: "Other"}", CallKind.entries, { it.label }) { kind = it }
                OutlinedButton(onClick = { pickingDay = true }, Modifier.fillMaxWidth()) {
                    Text("Date: ${at.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}")
                }
                OutlinedButton(onClick = { pickingTime = true }, Modifier.fillMaxWidth()) {
                    Text("Time: ${timeOf(context, atMillis)}")
                }
                if (inFuture) Text("This time is in the future", color = MaterialTheme.colorScheme.error)
                if (hasDuration) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DurationField("Minutes", minutesText, minutes == null, Modifier.weight(1f)) { minutesText = it }
                        DurationField("Seconds", secondsText, seconds == null, Modifier.weight(1f)) { secondsText = it }
                    }
                }
                if (accounts.size > 1) {
                    MenuButton(account?.let(::accountLabel) ?: "No SIM", accounts, ::accountLabel) { account = it }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = number != null && newDuration != null && !inFuture,
                onClick = {
                    if (number != null && newDuration != null) onSave(CallEdit(number, kind, atMillis, newDuration, account))
                },
            ) { Text("Save") }
        },
        dismissButton = {
            if (call != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
    if (pickingDay) {
        DayDialog(at.toLocalDate(), onDismiss = { pickingDay = false }) {
            atMillis = at.with(it).toInstant().toEpochMilli()
            pickingDay = false
        }
    }
    if (pickingTime) {
        TimeDialog(at.toLocalTime(), onDismiss = { pickingTime = false }) { hour, minute ->
            atMillis = at.withHour(hour).withMinute(minute).toInstant().toEpochMilli()
            pickingTime = false
        }
    }
}

@Composable
private fun DurationField(label: String, value: String, wrong: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        label = { Text(label) },
        isError = wrong,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
internal fun <T> MenuButton(label: String, options: List<T>, name: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            for (option in options) {
                DropdownMenuItem(text = { Text(name(option)) }, onClick = {
                    open = false
                    onPick(option)
                })
            }
        }
    }
}

/** The date pickers count in whole days of universal time, whatever the phone's time zone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day.toEpochDay() * DAY_MILLIS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MILLIS))) } },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(time: LocalTime, onDismiss: () -> Unit, onPick: (hour: Int, minute: Int) -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Days are counted from 1970. Picking only the first day means that one day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaysDialog(first: Long?, last: Long?, onPick: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = first?.let { it * DAY_MILLIS },
        initialSelectedEndDateMillis = last?.let { it * DAY_MILLIS },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    state.selectedStartDateMillis?.let { start ->
                        val end = state.selectedEndDateMillis ?: start
                        onPick(Math.floorDiv(start, DAY_MILLIS), Math.floorDiv(end, DAY_MILLIS))
                    }
                },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DateRangePicker(state, Modifier.weight(1f)) }
}

@Composable
fun ChangesDialog(
    changes: List<HistoryChangeEntity>,
    /** "call" or "text" */
    noun: String,
    busy: Boolean,
    onUndo: () -> Unit,
    onForget: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Changes you can undo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (changes.isEmpty()) {
                    Text("None")
                } else {
                    Text("The newest is undone first. Deleted ${noun}s stay saved in Hushline until they leave this list.")
                }
                for (change in changes) {
                    val what = if (change.count == 1) "1 $noun" else "${change.count} ${noun}s"
                    val done = when (change.kind) {
                        ChangeKind.ADD -> "Added $what"
                        ChangeKind.EDIT -> "Changed $what"
                        ChangeKind.DELETE -> "Deleted $what"
                    }
                    Text("$done, ${shortWhen(context, change.atMillis)}", Modifier.padding(vertical = 4.dp))
                }
                if (changes.isNotEmpty()) {
                    TextButton(enabled = !busy, onClick = onForget) {
                        Text("Forget all, so they cannot be undone", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(enabled = changes.isNotEmpty() && !busy, onClick = onUndo) { Text("Undo newest") }
        },
    )
}
