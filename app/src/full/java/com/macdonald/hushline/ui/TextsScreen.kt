package com.macdonald.hushline.ui

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.core.CallAccount
import com.macdonald.hushline.core.PhoneNumbers
import com.macdonald.hushline.core.TextEdit
import com.macdonald.hushline.core.TextFilter
import com.macdonald.hushline.core.TextFolder
import com.macdonald.hushline.core.TextMessage
import com.macdonald.hushline.data.CallHistoryStore
import com.macdonald.hushline.data.ChangeSource
import com.macdonald.hushline.data.TextStore
import com.macdonald.hushline.data.canEditCallHistory
import com.macdonald.hushline.texts.TextSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun simLabel(sim: Int): String = accountLabel(CallAccount("com.android.phone/", sim.toString()))

@Composable
fun TextsScreen(
    app: HushlineApp,
    homeCode: String,
    insets: PaddingValues,
    say: (String) -> Unit,
    offerUndo: (String, suspend () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var active by remember { mutableStateOf(TextSession.isActive(context)) }
    fun look() {
        TextSession.refresh(context)
        active = TextSession.isActive(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { look() }
    val start = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        look()
        if (!active) say("Hushline is not the messaging app, so texts stay as they are")
    }
    val finish = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { look() }

    if (active) {
        Texts(
            app,
            homeCode,
            insets,
            say,
            offerUndo,
            onFinish = {
                // Not tied to this screen, which closes while messaging is being handed back.
                app.scope.launch(Dispatchers.Main) {
                    val done = TextSession.finish(context)
                    look()
                    if (!done) {
                        say("Choose your messaging app under SMS app")
                        finish.launch(TextSession.settingsIntent())
                    }
                }
            },
            onBack = onBack,
        )
        return
    }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("Texts") { TextButton(onClick = onBack) { Text("Back") } }
        Text(
            "Search, correct, add and delete plain texts (SMS) on this phone. Android allows this only for the phone’s " +
                "messaging app, so Hushline becomes that app while you edit.",
        )
        Text("Until you finish editing:", fontWeight = FontWeight.Medium)
        Text("• Texts that arrive are saved as usual, and Hushline shows them.")
        Text("• You cannot send texts.")
        Text("• Picture messages and chat messages (RCS) wait, and may need a few minutes to work again afterwards.")
        Text("Keep it short, and do it when you are not waiting for anything important. Nothing leaves the phone.")
        Text(
            "Android’s next screen also mentions Camera, Contacts, Files and Microphone, as it does for every messaging app. " +
                "Hushline never asks for those, so it does not get them.",
        )
        Button(
            onClick = {
                val intent = TextSession.startIntent(context)
                if (intent == null) say("This phone has no messaging app to take over from") else start.launch(intent)
            },
        ) { Text("Start editing") }
    }
}

@Composable
private fun Texts(
    app: HushlineApp,
    homeCode: String,
    insets: PaddingValues,
    say: (String) -> Unit,
    offerUndo: (String, suspend () -> Unit) -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val store = remember { TextStore(app, app.dao) }
    val changes by remember { app.dao.observeChanges(ChangeSource.TEXTS) }.collectAsStateWithLifecycle(emptyList())

    // Null until the first load is done.
    var loaded by remember { mutableStateOf<List<TextMessage>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                version++
            }
        }
        context.contentResolver.registerContentObserver(Uri.parse("content://mms-sms/"), true, observer)
        context.contentResolver.registerContentObserver(Uri.parse("content://sms/"), true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(version) {
        // A bulk change reports many times. Wait for it to settle instead of reading everything each time.
        if (loaded != null) delay(300)
        loaded = try {
            store.load()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("Hushline", "Could not read the texts", e)
            say("The texts could not be read")
            loaded.orEmpty()
        }
    }
    // Hushline may not read contacts. The call history remembers the names of people who called, if it may be read.
    var names by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(homeCode) {
        if (!canEditCallHistory(context)) return@LaunchedEffect
        names = withContext(Dispatchers.IO) {
            runCatching {
                CallHistoryStore(app, app.dao).load().asReversed().mapNotNull { call ->
                    val number = PhoneNumbers.normalize(call.number, homeCode)
                    if (number != null && call.name != null) number to call.name else null
                }.toMap()
            }.getOrDefault(emptyMap())
        }
    }
    fun nameOf(address: String): String? =
        if (names.isEmpty()) null else PhoneNumbers.normalize(address, homeCode)?.let(names::get)

    var text by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf<TextFolder?>(null) }
    var sim by rememberSaveable { mutableStateOf<Int?>(null) }
    var thread by rememberSaveable { mutableStateOf<Long?>(null) }
    var threadName by rememberSaveable { mutableStateOf("") }
    var period by rememberSaveable { mutableStateOf(Period.ANY) }
    var firstDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDays by rememberSaveable { mutableStateOf(false) }

    val all = loaded.orEmpty()
    val sims = remember(all) {
        all.mapNotNull { it.sim }.distinct().sortedWith(compareBy({ !simLabel(it).startsWith("SIM") }, ::simLabel))
    }
    // Worked out in the background, because there can be tens of thousands of texts.
    var shown by remember { mutableStateOf(emptyList<TextMessage>()) }
    LaunchedEffect(loaded, names, text, folder, sim, thread, period, firstDay, lastDay, homeCode) {
        val today = LocalDate.now()
        val (from, until) = when (period) {
            Period.ANY -> null to null
            Period.TODAY -> startOf(today) to null
            Period.WEEK -> startOf(today.minusDays(6)) to null
            Period.MONTH -> startOf(today.minusDays(29)) to null
            Period.DAYS -> firstDay?.let { startOf(LocalDate.ofEpochDay(it)) } to
                lastDay?.let { startOf(LocalDate.ofEpochDay(it).plusDays(1)) }
        }
        shown = withContext(Dispatchers.Default) {
            TextFilter(text, folder, sim, thread, from, until).apply(all, homeCode, ::nameOf)
        }
    }

    var selecting by remember { mutableStateOf(false) }
    // Whole texts, not ids: Android can give a deleted text's id to a new one.
    var picked by remember { mutableStateOf(emptySet<TextMessage>()) }
    // Only what is on the list now: a text hidden by the filter must never be deleted unseen.
    val selected = remember(picked, shown) { if (picked.isEmpty()) emptySet() else shown.filterTo(LinkedHashSet()) { it in picked } }
    val focus = LocalFocusManager.current
    fun startSelecting() {
        focus.clearFocus()
        selecting = true
    }
    fun stopSelecting() {
        selecting = false
        picked = emptySet()
    }

    var editing by remember { mutableStateOf<TextMessage?>(null) }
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
                if (e is CancellationException) throw e
                Log.e("Hushline", "Changing the texts failed", e)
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
            if (TextSession.isActive(context)) {
                "That could not be undone. It is still on the list of changes."
            } else {
                "Start editing again to undo that"
            }
        }
        uiScope.launch {
            version++
            say(message)
        }
    }
    /** Call this inside [change], where the newest change is the one just made. */
    suspend fun offerUndoOfThis(message: String) {
        val made = app.dao.lastChange(ChangeSource.TEXTS)?.id
        uiScope.launch { offerUndo(message) { undo(made) } }
    }
    fun delete(messages: Set<TextMessage>) = change {
        when (val count = store.delete(messages)) {
            0 -> say("Nothing was deleted, because it had already changed")
            1 -> offerUndoOfThis("Text deleted")
            else -> offerUndoOfThis("$count texts deleted")
        }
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
            title = { Text(if (selected.size == 1) "Delete 1 text?" else "Delete ${selected.size} texts?") },
            text = { Text("They disappear from your messaging app too. You can undo this from “Changes”.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    val messages = selected.toSet()
                    stopSelecting()
                    delete(messages)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
    if (showingChanges) {
        ChangesDialog(
            changes,
            "text",
            busy,
            onUndo = { change { undo() } },
            onForget = { app.scope.launch { app.dao.forgetAllChanges(ChangeSource.TEXTS) } },
            onDismiss = { showingChanges = false },
        )
    }
    val beingEdited = editing
    if (adding || beingEdited != null) {
        TextEditor(
            message = beingEdited,
            sims = sims,
            onDismiss = {
                adding = false
                editing = null
            },
            onSave = { edit ->
                adding = false
                editing = null
                if (beingEdited == null || !edit.isSameAs(beingEdited)) change {
                    val done = if (beingEdited == null) store.add(edit) else store.edit(beingEdited, edit)
                    when {
                        done -> offerUndoOfThis(if (beingEdited == null) "Text added" else "Text changed")
                        beingEdited == null -> say("Android did not accept that text")
                        else -> say("That text could not be changed, so it is still as it was")
                    }
                }
            },
            onDelete = {
                editing = null
                if (beingEdited != null) delete(setOf(beingEdited))
            },
            onConversation = {
                editing = null
                if (beingEdited != null) {
                    thread = beingEdited.threadId
                    threadName = nameOf(beingEdited.address) ?: showNumber(beingEdited.address)
                    text = ""
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().padding(insets).imePadding()) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("You cannot send texts until you finish", Modifier.weight(1f))
                Button(enabled = !busy, onClick = onFinish) { Text("Finish") }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp)) {
            if (selecting) {
                ScreenTitle("${selected.size} selected") {
                    TextButton(onClick = { picked = shown.toSet() }) { Text("All ${shown.size}") }
                    TextButton(enabled = selected.isNotEmpty() && !busy, onClick = { confirming = true }) { Text("Delete") }
                    TextButton(onClick = ::stopSelecting) { Text("Cancel") }
                }
            } else {
                ScreenTitle("Texts") {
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
            label = { Text("Search words, sender or +code") },
            singleLine = true,
            trailingIcon = if (text.isEmpty()) null else ({ TextButton(onClick = { text = "" }) { Text("Clear") } }),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (thread != null) {
                FilterChip(selected = true, onClick = { thread = null }, label = { Text("Only $threadName  ✕") })
            }
            MenuChip(folder?.label ?: "Any type", folder != null, listOf(null) + TextFolder.entries, { it?.label ?: "Any type" }) {
                folder = it
            }
            MenuChip(
                if (period == Period.DAYS) daysLabel(firstDay, lastDay) else period.label,
                period != Period.ANY,
                Period.entries,
                { it.label },
            ) { if (it == Period.DAYS) pickingDays = true else period = it }
            if (sims.size > 1) {
                MenuChip(sim?.let(::simLabel) ?: "Any SIM", sim != null, listOf(null) + sims, { it?.let(::simLabel) ?: "Any SIM" }) {
                    sim = it
                }
            }
            if (changes.isNotEmpty()) {
                FilterChip(selected = false, onClick = { showingChanges = true }, label = { Text("Changes (${changes.size})") })
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                val count = when {
                    busy -> "Working. Keep Hushline open."
                    loaded == null -> "Reading the texts"
                    all.isEmpty() -> "There are no texts"
                    shown.isEmpty() -> "No texts match"
                    shown.size == all.size -> if (all.size == 1) "1 text" else "${all.size} texts"
                    else -> "${shown.size} of ${all.size} texts"
                }
                Text(count, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.id }) { message ->
                TextRow(
                    message,
                    name = nameOf(message.address),
                    showSim = sims.size > 1,
                    checked = if (selecting) message in selected else null,
                    onClick = {
                        when {
                            !selecting -> if (!busy) editing = message
                            message in picked -> picked = picked - message
                            else -> picked = picked + message
                        }
                    },
                    onLongClick = {
                        startSelecting()
                        picked = picked + message
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextRow(
    message: TextMessage,
    name: String?,
    showSim: Boolean,
    checked: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val detail = listOfNotNull(
        message.folder?.label ?: "Other",
        "Unread".takeIf { !message.read && message.folder == TextFolder.INBOX },
        message.sim?.takeIf { showSim }?.let(::simLabel),
    ).joinToString(" · ")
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    name ?: message.address.ifEmpty { "No number" }.let(::showNumber),
                    Modifier.weight(1f),
                    fontWeight = FontWeight.Medium,
                )
                Text(shortWhen(context, message.atMillis), color = muted, style = MaterialTheme.typography.bodyMedium)
            }
            Text(message.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, color = muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Adds a text when [message] is null, otherwise edits it. */
@Composable
private fun TextEditor(
    message: TextMessage?,
    sims: List<Int>,
    onDismiss: () -> Unit,
    onSave: (TextEdit) -> Unit,
    onDelete: () -> Unit,
    onConversation: () -> Unit,
) {
    val context = LocalContext.current
    var addressText by rememberSaveable { mutableStateOf(message?.address.orEmpty()) }
    var body by rememberSaveable { mutableStateOf(message?.body.orEmpty()) }
    var folder by rememberSaveable { mutableStateOf(if (message == null) TextFolder.INBOX else message.folder) }
    var atMillis by rememberSaveable { mutableLongStateOf(message?.atMillis ?: System.currentTimeMillis()) }
    var read by rememberSaveable { mutableStateOf(message?.read ?: true) }
    var sim by rememberSaveable { mutableStateOf(if (message == null) sims.firstOrNull() else message.sim) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }

    val at = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault())
    // A draft without a number may stay that way.
    val address = if (message != null && addressText == message.address) message.address else TextEdit.cleanAddress(addressText)
    val inFuture = atMillis > System.currentTimeMillis() && atMillis != message?.atMillis
    val hasBody = body.isNotEmpty() || message?.body?.isEmpty() == true

    AlertDialog(
        onDismissRequest = onDismiss,
        // Keeps Save above the keyboard.
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(if (message == null) "Add a text" else "Edit text") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = addressText,
                    onValueChange = { addressText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Number or sender") },
                    isError = address == null && addressText.isNotBlank(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Text") },
                    minLines = 2,
                    maxLines = 8,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                MenuButton("Type: ${folder?.label ?: "Other"}", TextFolder.entries.filter { it.canBeChosen }, { it.label }) {
                    folder = it
                }
                OutlinedButton(onClick = { pickingDay = true }, Modifier.fillMaxWidth()) {
                    Text("Date: ${at.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}")
                }
                OutlinedButton(onClick = { pickingTime = true }, Modifier.fillMaxWidth()) {
                    Text("Time: ${timeOf(context, atMillis)}")
                }
                if (inFuture) Text("This time is in the future", color = MaterialTheme.colorScheme.error)
                if (sims.size > 1) MenuButton(sim?.let(::simLabel) ?: "No SIM", sims, ::simLabel) { sim = it }
                SwitchRow("Read", "Off shows it as a new text", read) { read = it }
                if (message != null && message.threadId > 0) {
                    TextButton(onClick = onConversation) { Text("Show only this conversation") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = address != null && hasBody && !inFuture,
                onClick = { if (address != null) onSave(TextEdit(address, body, folder, atMillis, read, sim)) },
            ) { Text("Save") }
        },
        dismissButton = {
            if (message != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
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
