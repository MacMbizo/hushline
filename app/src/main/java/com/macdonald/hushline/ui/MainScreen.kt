package com.macdonald.hushline.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.R
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.PauseLength
import com.macdonald.hushline.core.timeLeft
import com.macdonald.hushline.data.AllowedNumberEntity
import com.macdonald.hushline.data.AppSettings
import com.macdonald.hushline.data.Backup
import com.macdonald.hushline.data.BackupException
import com.macdonald.hushline.data.CALL_HISTORY_PERMISSIONS
import com.macdonald.hushline.data.CallHistoryStore
import com.macdonald.hushline.data.RuleEntity
import com.macdonald.hushline.data.canEditCallHistory
import com.macdonald.hushline.data.pauseUntil
import com.macdonald.hushline.data.pruneBlocked
import com.macdonald.hushline.data.screeningConfig
import com.macdonald.hushline.data.setBlockForeign
import com.macdonald.hushline.data.setHomeCode
import com.macdonald.hushline.data.setKeepDays
import com.macdonald.hushline.data.setNotifyBlocked
import com.macdonald.hushline.data.setRemoveFromHistory
import com.macdonald.hushline.data.setTrustedCodes
import com.macdonald.hushline.data.toAppSettings
import com.macdonald.hushline.screening.BlockedNotifier
import com.macdonald.hushline.screening.PauseTileService
import com.macdonald.hushline.screening.holdsScreeningRole
import com.macdonald.hushline.texts.TextSession
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NEW_ENTRY = 0L
private const val RECENT_CALLS = 3

private data class Health(
    val roleAvailable: Boolean,
    val roleHeld: Boolean,
    val backgroundRestricted: Boolean,
    val batteryUnrestricted: Boolean,
    val notificationsAllowed: Boolean,
    val historyAllowed: Boolean,
    /** True while Hushline has taken over as the messaging app. */
    val editingTexts: Boolean,
)

private fun readHealth(context: Context): Health {
    val roles = context.getSystemService(RoleManager::class.java)
    return Health(
        roleAvailable = roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING),
        roleHeld = holdsScreeningRole(context),
        backgroundRestricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
        batteryUnrestricted = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName),
        notificationsAllowed = BlockedNotifier.isAllowed(context),
        historyAllowed = canEditCallHistory(context),
        editingTexts = TextSession.isActive(context),
    )
}

@RequiresApi(33)
private fun requestPauseTile(context: Context, onAlreadyAdded: () -> Unit) {
    context.getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(context, PauseTileService::class.java),
        context.getString(R.string.app_name),
        Icon.createWithResource(context, R.drawable.ic_notification),
        context.mainExecutor,
    ) { result -> if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAlreadyAdded() }
}

@SuppressLint("BatteryLife")
@Composable
fun MainScreen(app: HushlineApp) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(readHealth(context)) }
    // Role and battery settings can change outside the app, so look again every time it comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        health = readHealth(context)
        TextSession.refresh(context)
        app.scope.launch { TextSession.checkHandedBack(context) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        health = readHealth(context)
    }

    val rules by remember { app.dao.observeRules() }.collectAsStateWithLifecycle(emptyList())
    val blocked by remember { app.dao.observeBlocked() }.collectAsStateWithLifecycle(emptyList())
    val allowed by remember { app.dao.observeAllowed() }.collectAsStateWithLifecycle(emptyList())
    val allowedNumbers = remember(allowed) { allowed.map { it.number }.toSet() }
    val settings by remember { app.dao.observeSettings().map { it.toAppSettings() } }
        .collectAsStateWithLifecycle(AppSettings())

    // Null when the editor is closed, NEW_ENTRY when adding.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var allowingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showingLog by rememberSaveable { mutableStateOf(false) }
    var showingHistory by rememberSaveable { mutableStateOf(false) }
    var showingTexts by rememberSaveable { mutableStateOf(false) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var choosingHome by rememberSaveable { mutableStateOf(false) }
    var choosingTrusted by rememberSaveable { mutableStateOf(false) }
    var choosingKeep by rememberSaveable { mutableStateOf(false) }
    var backingUp by rememberSaveable { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<Backup?>(null) }
    val snackbar = remember { SnackbarHostState() }
    // Kept here so that coming back from another screen returns to the same place.
    val listState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()

    fun offerUndo(message: String, undo: suspend () -> Unit) {
        uiScope.launch {
            // A new message replaces the old one, so that Undo always belongs to what was just done.
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) app.scope.launch { undo() }
        }
    }
    fun allow(number: String) {
        app.scope.launch { app.dao.addAllowed(AllowedNumberEntity(number = number, label = "")) }
        offerUndo("${showNumber(number)} will always get through") { app.dao.deleteAllowed(number) }
    }

    fun notificationsHeldBack() {
        uiScope.launch {
            val result = snackbar.showSnackbar(
                "Android is holding back Hushline's notifications",
                actionLabel = "Settings",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                launcher.launch(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
    }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        health = readHealth(context)
        if (!health.notificationsAllowed) notificationsHeldBack()
    }
    val askForHistory = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        health = readHealth(context)
        if (health.historyAllowed) {
            app.scope.launch { app.dao.setRemoveFromHistory(true) }
        } else {
            uiScope.launch {
                snackbar.showSnackbar(
                    "Android did not allow this. Check Call logs in Hushline's permissions.",
                    duration = SnackbarDuration.Long,
                )
            }
        }
    }
    fun setRemoveFromHistory(on: Boolean) {
        if (on && !health.historyAllowed) {
            askForHistory.launch(CALL_HISTORY_PERMISSIONS)
        } else {
            app.scope.launch { app.dao.setRemoveFromHistory(on) }
        }
    }
    // Catches calls whose history entry appeared only after the screening service had gone.
    LaunchedEffect(health, settings.removeFromHistorySince) {
        val since = settings.removeFromHistorySince ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                CallHistoryStore.removeRejected(app, since)
            } catch (e: Exception) {
                Log.e("Hushline", "Tidying the call history failed", e)
            }
        }
    }
    fun setNotify(on: Boolean) {
        app.scope.launch { app.dao.setNotifyBlocked(on) }
        when {
            !on || health.notificationsAllowed -> Unit
            Build.VERSION.SDK_INT >= 33 -> askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> notificationsHeldBack()
        }
    }

    fun say(message: String) {
        uiScope.launch { snackbar.showSnackbar(message, duration = SnackbarDuration.Long) }
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) uiScope.launch { say(writeBackup(app, uri)) }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            uiScope.launch {
                try {
                    restoring = readBackup(app, uri)
                } catch (e: BackupException) {
                    say(e.message.orEmpty())
                }
            }
        }
    }
    if (backingUp) {
        BackupDialog(
            onSave = {
                backingUp = false
                saveBackup.launch("hushline-backup-${LocalDate.now()}.json")
            },
            onRestore = {
                backingUp = false
                // Some file apps do not know what a .json file is, so any file can be picked and is then checked.
                openBackup.launch(arrayOf("*/*"))
            },
            onDismiss = { backingUp = false },
        )
    }
    restoring?.let { backup ->
        RestoreDialog(
            backup,
            onConfirm = {
                restoring = null
                app.scope.launch {
                    app.dao.restore(backup)
                    app.dao.pruneBlocked(app.dao.settings().toAppSettings())
                }
                say("Backup restored")
            },
            onDismiss = { restoring = null },
        )
    }
    if (choosingTrusted) {
        TrustedCountriesDialog(
            settings.trustedCodes,
            settings.homeCode,
            onChange = { codes -> app.scope.launch { app.dao.setTrustedCodes(codes) } },
            onDismiss = { choosingTrusted = false },
        )
    }
    if (choosingKeep) {
        KeepDialog(
            settings.keepDays,
            onPick = { days ->
                choosingKeep = false
                app.scope.launch { app.dao.setKeepDays(days) }
            },
            onDismiss = { choosingKeep = false },
        )
    }

    if (testing) NumberTester(health.roleHeld, app.dao::screeningConfig) { testing = false }
    if (choosingHome) {
        CountryPicker(
            onDismiss = { choosingHome = false },
            onPick = { country ->
                choosingHome = false
                app.scope.launch { app.dao.setHomeCode(country.code) }
            },
            title = "Home country",
            include = Countries::canBeHome,
        )
    }

    val editing = rules.find { it.id == editingId }
    if (editingId == NEW_ENTRY || editing != null) {
        RuleEditor(
            rule = editing,
            otherPrefixes = rules.filter { it.id != editingId }.map { it.prefix },
            homeCode = settings.homeCode,
            onDismiss = { editingId = null },
            onSave = { prefix, note, silence ->
                editingId = null
                app.scope.launch {
                    if (editing == null) {
                        app.dao.addRule(RuleEntity(prefix = prefix, label = note, enabled = true, silence = silence))
                    } else {
                        app.dao.updateRule(editing.copy(prefix = prefix, label = note, silence = silence))
                    }
                }
            },
            onDelete = {
                editingId = null
                if (editing != null) {
                    app.scope.launch { app.dao.deleteRule(editing) }
                    offerUndo("${editing.prefix} is no longer blocked") { app.dao.addRule(editing) }
                }
            },
        )
    }

    val allowing = allowed.find { it.id == allowingId }
    if (allowingId == NEW_ENTRY || allowing != null) {
        AllowEditor(
            entry = allowing,
            otherNumbers = allowed.filter { it.id != allowingId }.map { it.number },
            homeCode = settings.homeCode,
            onDismiss = { allowingId = null },
            onSave = { number, note ->
                allowingId = null
                app.scope.launch {
                    if (allowing == null) {
                        app.dao.addAllowed(AllowedNumberEntity(number = number, label = note))
                    } else {
                        app.dao.updateAllowed(allowing.copy(number = number, label = note))
                    }
                }
            },
            onDelete = {
                allowingId = null
                if (allowing != null) {
                    app.scope.launch { app.dao.deleteAllowed(allowing.number) }
                    offerUndo("${showNumber(allowing.number)} removed") { app.dao.addAllowed(allowing) }
                }
            },
        )
    }

    // Without imePadding, a message and its Undo button would sit behind the keyboard.
    Scaffold(snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) }) { insets ->
        if (showingLog) {
            BlockedCallsScreen(
                calls = blocked,
                allowedNumbers = allowedNumbers,
                insets = insets,
                onBack = { showingLog = false },
                onClear = { app.scope.launch { app.dao.clearBlocked() } },
                onAllow = ::allow,
            )
            return@Scaffold
        }
        if (showingHistory) {
            CallHistoryScreen(
                app = app,
                homeCode = settings.homeCode,
                insets = insets,
                say = ::say,
                offerUndo = ::offerUndo,
                onBack = {
                    showingHistory = false
                    health = readHealth(context)
                },
            )
            return@Scaffold
        }
        if (showingTexts) {
            TextsScreen(
                app = app,
                homeCode = settings.homeCode,
                insets = insets,
                say = ::say,
                offerUndo = ::offerUndo,
                onBack = {
                    showingTexts = false
                    health = readHealth(context)
                },
            )
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(insets), state = listState, contentPadding = PaddingValues(20.dp)) {
            item {
                Text(
                    "Hushline",
                    Modifier.padding(bottom = 18.dp),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (health.editingTexts) {
                item {
                    Notice(
                        "Hushline is your messaging app",
                        "You cannot send texts until you finish editing.",
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                    ) { Button(onClick = { showingTexts = true }) { Text("Go to texts") } }
                }
            }
            item {
                StatusCard(
                    health,
                    settings.pausedUntilMillis,
                    onEnable = {
                        val roles = context.getSystemService(RoleManager::class.java)
                        launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                    },
                    onPause = { length ->
                        val end = length.endMillis(System.currentTimeMillis(), ZoneId.systemDefault())
                        app.scope.launch { app.dao.pauseUntil(end) }
                    },
                    onResume = { app.scope.launch { app.dao.pauseUntil(0) } },
                )
            }
            if (health.backgroundRestricted || !health.batteryUnrestricted) {
                item {
                    BatteryCard(health.backgroundRestricted) {
                        val appUri = Uri.fromParts("package", context.packageName, null)
                        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
                        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri)
                        // A restricted app can only be released from its own settings page.
                        try {
                            launcher.launch(if (health.backgroundRestricted) details else request)
                        } catch (_: ActivityNotFoundException) {
                            launcher.launch(details)
                        }
                    }
                }
            }
            item { SectionHeader("Blocked prefixes", "Add") { editingId = NEW_ENTRY } }
            if (rules.isEmpty()) {
                item { EmptyNote(if (settings.blockForeign) "No prefixes." else "No prefixes, so every call gets through.") }
            }
            items(rules, key = { "rule-${it.id}" }) { rule ->
                RuleRow(
                    rule,
                    onEdit = { editingId = rule.id },
                    onToggle = { on -> app.scope.launch { app.dao.updateRule(rule.copy(enabled = on)) } },
                )
            }
            item {
                val home = remember(settings.homeCode) { codeLabel(settings.homeCode) }
                SwitchRow(
                    "All foreign numbers",
                    if (settings.blockForeign) {
                        "Blocked, except saved contacts and always-allowed numbers"
                    } else {
                        "Block every number from outside $home"
                    },
                    settings.blockForeign,
                ) { on -> app.scope.launch { app.dao.setBlockForeign(on) } }
            }
            if (settings.blockForeign) {
                item {
                    val trusted = remember(settings.trustedCodes) {
                        settings.trustedCodes.sorted().joinToString { codeLabel(it) }
                    }
                    LinkRow("Countries to let through", trusted.ifEmpty { "None" }) { choosingTrusted = true }
                }
            }
            item { SectionHeader("Blocked calls", "See all".takeIf { blocked.isNotEmpty() }) { showingLog = true } }
            if (blocked.isEmpty()) {
                item { EmptyNote("None yet. Calls that Hushline turns away are listed here, only on this phone.") }
            }
            items(blocked.take(RECENT_CALLS), key = { "call-${it.id}" }) { call ->
                BlockedCallRow(call, call.number in allowedNumbers) { allow(call.number) }
            }
            item { SectionHeader("Always allow", "Add") { allowingId = NEW_ENTRY } }
            if (allowed.isEmpty()) {
                item { EmptyNote("Numbers here get through even if their prefix is blocked. Saved contacts already do.") }
            }
            items(allowed, key = { "allow-${it.id}" }) { entry -> AllowedRow(entry) { allowingId = entry.id } }
            item { SectionHeader("Tools and settings", null) {} }
            item { LinkRow("Test a number", "See whether it would be blocked, and why") { testing = true } }
            item {
                val heldBack = settings.notifyBlocked && !health.notificationsAllowed
                SwitchRow(
                    "Notify me about blocked calls",
                    if (heldBack) "Not allowed in Android's settings" else "A silent notification for each rejected call",
                    settings.notifyBlocked && !heldBack,
                    onChange = ::setNotify,
                )
            }
            item { LinkRow("Home country", remember(settings.homeCode) { codeLabel(settings.homeCode) }) { choosingHome = true } }
            item { LinkRow("Keep blocked calls", keepLabel(settings.keepDays)) { choosingKeep = true } }
            item {
                LinkRow("Edit the phone's call history", "Search, correct, add or delete calls, with undo") { showingHistory = true }
            }
            item {
                LinkRow("Edit the phone's texts", "Search, correct, add or delete texts, with undo") { showingTexts = true }
            }
            item {
                SwitchRow(
                    "Remove blocked calls from the phone's history",
                    "Rejected calls then show only in Hushline",
                    settings.removeFromHistorySince != null && health.historyAllowed,
                    onChange = ::setRemoveFromHistory,
                )
            }
            item { LinkRow("Back up and restore", "Save your rules and settings to a file") { backingUp = true } }
            if (Build.VERSION.SDK_INT >= 33) {
                item {
                    LinkRow("Add a Pause button to quick settings", "Swipe down and tap it to pause for 1 hour") {
                        requestPauseTile(context) { say("The Hushline button is already in your quick settings") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (action != null) {
            TextButton(
                onClick = onAction,
                // Keeps the text in line with the right edge of the rows below.
                modifier = Modifier.widthIn(min = 1.dp).semantics { contentDescription = "$action: $title" },
                contentPadding = PaddingValues(start = 24.dp, top = 8.dp, bottom = 8.dp),
            ) { Text(action) }
        }
    }
}

@Composable
private fun EmptyNote(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Notice(title: String, body: String, container: Color, content: Color, action: @Composable () -> Unit = {}) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body)
            action()
        }
    }
}

@Composable
private fun StatusCard(
    health: Health,
    pausedUntil: Long,
    onEnable: () -> Unit,
    onPause: (PauseLength) -> Unit,
    onResume: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Wakes on each minute of the countdown, and at the moment the pause ends.
    LifecycleResumeEffect(pausedUntil) {
        val ticking = lifecycleScope.launch {
            while (true) {
                now = System.currentTimeMillis()
                val left = pausedUntil - now
                if (left <= 0 || pausedUntil == Long.MAX_VALUE) break
                delay((left - 1) % 60_000 + 1)
            }
        }
        onPauseOrDispose { ticking.cancel() }
    }
    when {
        health.roleHeld && now < pausedUntil -> Notice(
            "Paused",
            if (pausedUntil == Long.MAX_VALUE) {
                "Every call gets through until you switch blocking back on."
            } else {
                "Every call gets through. Blocking starts again in ${timeLeft(pausedUntil - now)}."
            },
            colors.tertiaryContainer,
            colors.onTertiaryContainer,
        ) { NoticeButton("Resume now", colors.onTertiaryContainer, colors.tertiaryContainer, onResume) }
        health.roleHeld -> Notice(
            "Screening is on",
            "Matching calls are rejected before the phone rings. Saved contacts always get through.",
            colors.primaryContainer,
            colors.onPrimaryContainer,
        ) { PauseButton(onPause) }
        health.roleAvailable -> Notice(
            "Screening is off",
            "Nothing is being blocked. Make Hushline your call-screening app to start. " +
                "It replaces any other app in that role.",
            colors.errorContainer,
            colors.onErrorContainer,
        ) { Button(onClick = onEnable) { Text("Turn on screening") } }
        else -> Notice(
            "Not supported here",
            "This device does not offer call screening to apps.",
            colors.errorContainer,
            colors.onErrorContainer,
        )
    }
}

@Composable
private fun NoticeButton(text: String, container: Color, content: Color, onClick: () -> Unit) {
    Button(onClick, colors = ButtonDefaults.buttonColors(container, content)) { Text(text) }
}

@Composable
private fun PauseButton(onPause: (PauseLength) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        NoticeButton("Pause", colors.onPrimaryContainer, colors.primaryContainer) { choosing = true }
        DropdownMenu(choosing, onDismissRequest = { choosing = false }) {
            for (length in PauseLength.entries) {
                val label = when (length) {
                    PauseLength.ONE_HOUR -> "For 1 hour"
                    PauseLength.UNTIL_TOMORROW -> "Until midnight"
                    PauseLength.UNTIL_RESUMED -> "Until I switch it back on"
                }
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    choosing = false
                    onPause(length)
                })
            }
        }
    }
}

@Composable
private fun BatteryCard(restricted: Boolean, onFix: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Notice(
        if (restricted) "Battery settings are restricting Hushline" else "Keep Hushline available",
        if (restricted) {
            "Calls may slip through. Open Battery on the next screen and choose Unrestricted."
        } else {
            "Set battery use to Unrestricted so the phone does not put Hushline to sleep. " +
                "It only runs when a call arrives."
        },
        colors.tertiaryContainer,
        colors.onTertiaryContainer,
    ) { Button(onClick = onFix) { Text(if (restricted) "Open settings" else "Set to Unrestricted") } }
}

@Composable
private fun RuleRow(rule: RuleEntity, onEdit: () -> Unit, onToggle: (Boolean) -> Unit) {
    val country = remember(rule.prefix) { Countries.nameFor(rule.prefix) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Edit", onClick = onEdit).padding(vertical = 8.dp),
        ) {
            Text(rule.prefix, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull(country, "silenced".takeIf { rule.silence }, rule.label.ifBlank { null }).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(
            checked = rule.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = "Block ${rule.prefix}" },
        )
    }
}

@Composable
private fun AllowedRow(entry: AllowedNumberEntity, onEdit: () -> Unit) {
    val country = remember(entry.number) { Countries.nameFor(entry.number) }
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onEdit).padding(vertical = 8.dp)) {
        Text(showNumber(entry.number), fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(country, entry.label.ifBlank { null }).joinToString(" · "),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
