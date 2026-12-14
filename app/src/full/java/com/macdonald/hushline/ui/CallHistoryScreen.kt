package com.macdonald.hushline.ui

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog.Calls
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.text.format.DateFormat
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.core.CallAccount
import com.macdonald.hushline.core.CallEdit
import com.macdonald.hushline.core.CallKind
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.HistoryCall
import com.macdonald.hushline.core.HistoryFilter
import com.macdonald.hushline.core.PhoneNumbers
import com.macdonald.hushline.core.durationLabel
import com.macdonald.hushline.data.CALL_HISTORY_PERMISSIONS
import com.macdonald.hushline.data.CallHistoryStore
import com.macdonald.hushline.data.ChangeSource
import com.macdonald.hushline.data.canEditCallHistory
import com.macdonald.hushline.data.changesTo
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "SIM 2" where Android still knows the SIM, otherwise something that at least tells accounts apart. */
fun accountLabel(account: CallAccount): String {
    if (!account.component.startsWith("com.android.phone/")) return "App ${account.component.substringBefore('/')}"
    val slot = account.id.toIntOrNull()?.let { SubscriptionManager.getSlotIndex(it) } ?: -1
    return if (slot >= 0) "SIM ${slot + 1}" else "Earlier SIM (${account.id.takeLast(4)})"
}

internal fun startOf(day: LocalDate): Long = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
fun CallHistoryScreen(
    app: HushlineApp,
    homeCode: String,
    insets: PaddingValues,
    say: (String) -> Unit,
    offerUndo: (String, suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(canEditCallHistory(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = canEditCallHistory(context) }
    if (access) {
        CallHistory(app, homeCode, insets, say, offerUndo, onBack)
    } else {
        AccessNeeded(insets, onChange = { access = canEditCallHistory(context) }, onBack)
    }
}

@Composable
private fun AccessNeeded(insets: PaddingValues, onChange: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        refused = result.values.any { !it }
        onChange()
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().padding(insets).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Call history") { TextButton(onClick = onBack) { Text("Back") } }
        Text(
            "Search, correct, add and delete calls in this phone’s own history. Hushline needs your permission to read and " +
                "change it. Nothing leaves the phone, and blocking works the same without it.",
        )
        if (refused) {
            Text("Android did not give access. You can allow “Call logs” under Permissions in Hushline’s settings page.")
            Button(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
            ) { Text("Open settings") }
        } else {
            Button(onClick = { ask.launch(CALL_HISTORY_PERMISSIONS) }) { Text("Allow access") }
        }
    }
}

@Composable
internal fun ScreenTitle(title: String, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        actions()
    }
}

@Composable
private fun CallHistory(
    app: HushlineApp,
    homeCode: String,
    insets: PaddingValues,
    say: (String) -> Unit,
    offerUndo: (String, suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val store = remember { CallHistoryStore(app, app.dao) }
    val changes by remember { app.dao.observeChanges(ChangeSource.CALLS) }.collectAsStateWithLifecycle(emptyList())

    // Null until the first load is done.
    var calls by remember { mutableStateOf<List<HistoryCall>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                version++
            }
        }
        context.contentResolver.registerContentObserver(Calls.CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(version) {
        // A bulk change reports many times. Wait for it to settle instead of reading everything each time.
        if (calls != null) delay(200)
        calls = try {
            store.load()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("Hushline", "Could not read the call history", e)
            say("The call history could not be read")
            calls.orEmpty()
        }
    }

    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<CallKind?>(null) }
    var account by remember { mutableStateOf<CallAccount?>(null) }
    var period by rememberSaveable { mutableStateOf(Period.ANY) }
    var firstDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDays by rememberSaveable { mutableStateOf(false) }

    val all = calls.orEmpty()
    val accounts = remember(all) {
        // SIMs that are in the phone now come first, so a new call is given one of them.
        all.mapNotNull { it.account }.distinct().sortedWith(compareBy({ !accountLabel(it).startsWith("SIM") }, ::accountLabel))
    }
    val shown = remember(all, text, kind, account, period, firstDay, lastDay, homeCode) {
        val today = LocalDate.now()
        val (from, until) = when (period) {
            Period.ANY -> null to null
            Period.TODAY -> startOf(today) to null
            Period.WEEK -> startOf(today.minusDays(6)) to null
            Period.MONTH -> startOf(today.minusDays(29)) to null
            Period.DAYS -> firstDay?.let { startOf(LocalDate.ofEpochDay(it)) } to
                lastDay?.let { startOf(LocalDate.ofEpochDay(it).plusDays(1)) }
        }
        HistoryFilter(text, kind, account, from, until).apply(all, homeCode)
    }

    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    // Only what is on the list now: a call hidden by the filter must never be deleted unseen.
    val selected = remember(picked, shown) { shown.mapNotNullTo(LinkedHashSet()) { call -> call.id.takeIf { it in picked } } }
    val focus = LocalFocusManager.current
    fun startSelecting() {
        // Puts the keyboard away, so there is room to see what is being picked.
        focus.clearFocus()
        selecting = true
    }
    fun stopSelecting() {
        selecting = false
        picked = emptySet()
    }

    var editing by remember { mutableStateOf<HistoryCall?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var showingChanges by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    /** Keeps going if the screen is closed, so a bulk change never stops halfway. */
    fun change(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        uiScope.launch {
            try {
                app.scope.async { action() }.await()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("Hushline", "Changing the call history failed", e)
                say("Android did not accept that change")
            } finally {
                busy = false
                version++
            }
        }
    }
    suspend fun undo(expected: Long? = null) {
        val message = try {
            store.undoLast(expected)
        } catch (e: Exception) {
            Log.e("Hushline", "Undo failed", e)
            "That could not be undone. It is still on the list of changes."
        }
        uiScope.launch {
            version++
            say(message)
        }
    }
    /** Call this inside [change], where the newest change is the one just made. */
    suspend fun offerUndoOfThis(message: String) {
        val made = app.dao.lastChange(ChangeSource.CALLS)?.id
        uiScope.launch { offerUndo(message) { undo(made) } }
    }
    fun delete(ids: Set<Long>) = change {
        val count = store.delete(ids)
        offerUndoOfThis(if (count == 1) "Call deleted" else "$count calls deleted")
    }

    BackHandler { if (selecting) stopSelecting() else onBack() }

    if (pickingDays) {
        DaysDialog(
            firstDay,
            lastDay,
            onPick = { first, last ->
                firstDay = first
                lastDay = last
                period = Period.DAYS
                pickingDays = false
            },
            onDismiss = { pickingDays = false },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(if (selected.size == 1) "Delete 1 call?" else "Delete ${selected.size} calls?") },
            text = { Text("They disappear from the Phone app too. You can undo this from “Changes”.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    val ids = selected.toSet()
                    stopSelecting()
                    delete(ids)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
    if (showingChanges) {
        ChangesDialog(
            changes,
            "call",
            busy,
            onUndo = { change { undo() } },
            onForget = { app.scope.launch { app.dao.forgetAllChanges(ChangeSource.CALLS) } },
            onDismiss = { showingChanges = false },
        )
    }
    val beingEdited = editing
    if (adding || beingEdited != null) {
        CallEditor(
            call = beingEdited,
            accounts = accounts,
            onDismiss = {
                adding = false
                editing = null
            },
            onSave = { edit: CallEdit ->
                adding = false
                editing = null
                // Nothing to save, and above all nothing to offer an undo for.
                if (beingEdited == null || edit.changesTo(beingEdited).isNotEmpty()) change {
                    val done = if (beingEdited == null) store.add(edit) else store.edit(beingEdited, edit)
                    when {
                        done -> offerUndoOfThis(if (beingEdited == null) "Call added" else "Call changed")
                        beingEdited == null -> say("Android did not accept that call")
                        else -> say("That call is no longer in the history")
                    }
                }
            },
            onDelete = {
                editing = null
                if (beingEdited != null) delete(setOf(beingEdited.id))
            },
        )
    }

    Column(Modifier.fillMaxSize().padding(insets).imePadding()) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp)) {
            if (selecting) {
                ScreenTitle("${selected.size} selected") {
                    TextButton(onClick = { picked = shown.mapTo(HashSet()) { it.id } }) { Text("All ${shown.size}") }
                    TextButton(enabled = selected.isNotEmpty() && !busy, onClick = { confirming = true }) { Text("Delete") }
                    TextButton(onClick = ::stopSelecting) { Text("Cancel") }
                }
            } else {
                ScreenTitle("Call history") {
                    TextButton(enabled = !busy, onClick = { adding = true }) { Text("Add") }
                    TextButton(enabled = shown.isNotEmpty(), onClick = ::startSelecting) { Text("Select") }
                    TextButton(onClick = onBack) { Text("Back") }
                }
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            label = { Text("Search by name, number or +code") },
            singleLine = true,
            trailingIcon = if (text.isEmpty()) null else ({ TextButton(onClick = { text = "" }) { Text("Clear") } }),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuChip(kind?.label ?: "Any type", kind != null, listOf(null) + CallKind.entries, { it?.label ?: "Any type" }) { kind = it }
            MenuChip(
                if (period == Period.DAYS) daysLabel(firstDay, lastDay) else period.label,
                period != Period.ANY,
                Period.entries,
                { it.label },
            ) { if (it == Period.DAYS) pickingDays = true else period = it }
            if (accounts.size > 1) {
                MenuChip(
                    account?.let(::accountLabel) ?: "Any SIM",
                    account != null,
                    listOf(null) + accounts,
                    { it?.let(::accountLabel) ?: "Any SIM" },
                ) { account = it }
            }
            if (changes.isNotEmpty()) {
                FilterChip(selected = false, onClick = { showingChanges = true }, label = { Text("Changes (${changes.size})") })
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                val count = when {
                    calls == null -> "Reading the call history"
                    all.isEmpty() -> "The call history is empty"
                    shown.isEmpty() -> "No calls match"
                    shown.size == all.size -> if (all.size == 1) "1 call" else "${all.size} calls"
                    else -> "${shown.size} of ${all.size} calls"
                }
                Text(count, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.id }) { call ->
                CallRow(
                    call,
                    homeCode,
                    showAccount = accounts.size > 1,
                    checked = if (selecting) call.id in selected else null,
                    onClick = {
                        when {
                            !selecting -> if (!busy) editing = call
                            call.id in picked -> picked = picked - call.id
                            else -> picked = picked + call.id
                        }
                    },
                    onLongClick = {
                        startSelecting()
                        picked = picked + call.id
                    },
                )
            }
        }
    }
}

internal enum class Period(val label: String) {
    ANY("Any date"), TODAY("Today"), WEEK("Last 7 days"), MONTH("Last 30 days"), DAYS("Choose dates")
}

internal fun daysLabel(first: Long?, last: Long?): String {
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val from = first?.let { LocalDate.ofEpochDay(it).format(format) }
    val to = last?.let { LocalDate.ofEpochDay(it).format(format) }
    return listOfNotNull(from, to).distinct().joinToString(" to ")
}

@Composable
internal fun <T> MenuChip(label: String, active: Boolean, options: List<T>, name: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = active, onClick = { open = true }, label = { Text(label) })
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallRow(
    call: HistoryCall,
    homeCode: String,
    showAccount: Boolean,
    checked: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val number = if (call.number.isEmpty()) "Hidden number" else showNumber(call.number)
    val detail = remember(call, homeCode, showAccount) {
        listOfNotNull(
            call.kind?.label ?: "Other",
            durationLabel(call.durationSeconds).takeIf { call.durationSeconds > 0 },
            if (call.name != null) number else PhoneNumbers.normalize(call.number, homeCode)?.let(Countries::nameFor),
            call.account?.takeIf { showAccount }?.let(::accountLabel),
        ).joinToString(" · ")
    }
    HorizontalDivider()
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = if (checked == null) "Edit" else "Select",
                onLongClickLabel = "Select",
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checked != null) Checkbox(checked, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(call.name ?: number, fontWeight = FontWeight.Medium)
            Text(detail, color = muted, style = MaterialTheme.typography.bodyMedium)
        }
        Column(horizontalAlignment = Alignment.End) {
            val time = remember(call.atMillis) { timeOf(context, call.atMillis) }
            val day = remember(call.atMillis) { shortWhen(context, call.atMillis) }
            Text(day, color = muted, style = MaterialTheme.typography.bodyMedium)
            if (day != time) Text(time, color = muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

fun timeOf(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))
