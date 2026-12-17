package com.macdonald.hushline.ui

import android.Manifest
import android.app.ActivityManager
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.macdonald.hushline.FlavorExtras
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.R
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.PauseLength
import com.macdonald.hushline.core.timeLeft
import com.macdonald.hushline.data.AllowedNumberEntity
import com.macdonald.hushline.data.AppSettings
import com.macdonald.hushline.data.Backup
import com.macdonald.hushline.data.BackupException
import com.macdonald.hushline.data.RuleEntity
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
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NEW_ENTRY = 0L
private const val PRIVACY_POLICY_URL = "https://github.com/MacMbizo/hushline/blob/main/PRIVACY.md"

private enum class MainTab(val label: String, val icon: ImageVector) {
    STATUS("Status", NavStatusIcon),
    RULES("Rules", NavRulesIcon),
    LOG("Log", NavLogIcon),
    TOOLS("Tools", NavToolsIcon),
}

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
        historyAllowed = FlavorExtras.canEditCallHistory(context),
        editingTexts = FlavorExtras.isEditingTexts(context),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(app: HushlineApp) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(readHealth(context)) }
    // Role and battery settings can change outside the app, so look again every time it comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        health = readHealth(context)
        FlavorExtras.onResume(context, app)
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

    var tab by rememberSaveable { mutableStateOf(MainTab.STATUS) }
    var rulesSegment by rememberSaveable { mutableIntStateOf(0) }
    var pickingPause by rememberSaveable { mutableStateOf(false) }
    var clearingLog by rememberSaveable { mutableStateOf(false) }

    // Null when the editor is closed, NEW_ENTRY when adding.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var allowingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showingHistory by rememberSaveable { mutableStateOf(false) }
    var showingTexts by rememberSaveable { mutableStateOf(false) }
    var choosingHome by rememberSaveable { mutableStateOf(false) }
    var choosingTrusted by rememberSaveable { mutableStateOf(false) }
    var choosingKeep by rememberSaveable { mutableStateOf(false) }
    var backingUp by rememberSaveable { mutableStateOf(false) }
    var showingPrivacy by rememberSaveable { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<Backup?>(null) }

    val snackbar = remember { SnackbarHostState() }
    val statusListState = rememberLazyListState()
    val rulesListState = rememberLazyListState()
    val logListState = rememberLazyListState()
    val toolsListState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()

    val pausedUntil = settings.pausedUntilMillis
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
    val isPaused = health.roleHeld && now < pausedUntil

    BackHandler(enabled = !showingHistory && !showingTexts && tab != MainTab.STATUS) {
        tab = MainTab.STATUS
    }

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
        if (!FlavorExtras.hasPhoneLogTools) return
        if (on && !health.historyAllowed) {
            askForHistory.launch(FlavorExtras.callHistoryPermissions)
        } else {
            app.scope.launch { app.dao.setRemoveFromHistory(on) }
        }
    }

    // Catches calls whose history entry appeared only after the screening service had gone.
    LaunchedEffect(health, settings.removeFromHistorySince) {
        if (!FlavorExtras.hasPhoneLogTools) return@LaunchedEffect
        val since = settings.removeFromHistorySince ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                FlavorExtras.removeRejectedFromHistory(app, since)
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
    if (showingPrivacy) {
        PrivacyDialog(
            policyUrl = PRIVACY_POLICY_URL,
            onCopyUrl = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Hushline privacy policy", PRIVACY_POLICY_URL))
                showingPrivacy = false
                say("Privacy policy link copied")
            },
            onDismiss = { showingPrivacy = false },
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
    if (clearingLog) {
        AlertDialog(
            onDismissRequest = { clearingLog = false },
            title = { Text("Clear blocked calls?") },
            text = { Text("This empties the list in Hushline. Your rules and the phone's own call history stay as they are.") },
            confirmButton = {
                TextButton(onClick = {
                    clearingLog = false
                    app.scope.launch { app.dao.clearBlocked() }
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { clearingLog = false }) { Text("Cancel") } },
        )
    }
    if (pickingPause) {
        ModalBottomSheet(
            onDismissRequest = { pickingPause = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Pause call screening", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Temporarily let all incoming calls ring normally.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (length in PauseLength.entries) {
                    val label = when (length) {
                        PauseLength.ONE_HOUR -> "For 1 hour"
                        PauseLength.UNTIL_TOMORROW -> "Until midnight"
                        PauseLength.UNTIL_RESUMED -> "Until I switch it back on"
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                            pickingPause = false
                            val end = length.endMillis(System.currentTimeMillis(), ZoneId.systemDefault())
                            app.scope.launch { app.dao.pauseUntil(end) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) },
        bottomBar = {
            if (!showingHistory && !showingTexts) {
                HushlineBottomBar(tab) { tab = it }
            }
        },
    ) { insets ->
        if (showingHistory) {
            FlavorExtras.CallHistoryHost(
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
            FlavorExtras.TextsHost(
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

        Column(Modifier.fillMaxSize().padding(insets)) {
            TopHeaderBar(health = health, isPaused = isPaused)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // On every tab, because no texts can be sent until this is finished.
            if (health.editingTexts) EditingTextsBanner { showingTexts = true }

            when (tab) {
                MainTab.STATUS -> LazyColumn(
                    Modifier.weight(1f),
                    state = statusListState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        HeroStatusCard(
                            health = health,
                            isPaused = isPaused,
                            pausedUntil = pausedUntil,
                            now = now,
                            activeRuleCount = rules.count { it.enabled },
                            blockedCount = blocked.size,
                            onEnable = {
                                val roles = context.getSystemService(RoleManager::class.java)
                                launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                            },
                            onPauseClick = { pickingPause = true },
                            onResume = { app.scope.launch { app.dao.pauseUntil(0) } },
                            onOpenLog = { tab = MainTab.LOG },
                        )
                    }
                    if (health.backgroundRestricted || !health.batteryUnrestricted) {
                        item {
                            BatteryCard(health.backgroundRestricted, FlavorExtras.canRequestBatteryPrompt) {
                                val target = FlavorExtras.batterySettingsIntent(context, health.backgroundRestricted)
                                val details = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                                // A restricted app can only be released from its own settings page.
                                try {
                                    launcher.launch(target)
                                } catch (_: ActivityNotFoundException) {
                                    launcher.launch(details)
                                }
                            }
                        }
                    }
                    item {
                        NumberTesterCard(
                            screeningOn = health.roleHeld,
                            homeCode = settings.homeCode,
                            refreshKey = listOf(rules, allowed, settings),
                            loadConfig = app.dao::screeningConfig,
                        )
                    }
                }

                MainTab.RULES -> LazyColumn(
                    Modifier.weight(1f),
                    state = rulesListState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        RulesSegmentBar(
                            selected = rulesSegment,
                            ruleCount = rules.size,
                            allowCount = allowed.size,
                            onSelect = { rulesSegment = it },
                        )
                    }
                    if (rulesSegment == 0) {
                        if (rules.isEmpty()) {
                            item {
                                EmptyCard(
                                    if (settings.blockForeign) "No prefix rules yet." else "No prefix rules yet, so every call gets through.",
                                )
                            }
                        }
                        items(rules, key = { "rule-${it.id}" }) { rule ->
                            RuleCardRow(
                                rule = rule,
                                onEdit = { editingId = rule.id },
                                onToggle = { on -> app.scope.launch { app.dao.updateRule(rule.copy(enabled = on)) } },
                            )
                        }
                        item {
                            val home = remember(settings.homeCode) { codeLabel(settings.homeCode) }
                            SwissCard {
                                SwitchRow(
                                    title = "All foreign numbers",
                                    detail = if (settings.blockForeign) {
                                        "Blocked, except saved contacts and always-allowed numbers"
                                    } else {
                                        "Block every number from outside $home"
                                    },
                                    checked = settings.blockForeign,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) { on -> app.scope.launch { app.dao.setBlockForeign(on) } }
                                if (settings.blockForeign) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val trusted = remember(settings.trustedCodes) {
                                        settings.trustedCodes.sorted().joinToString { codeLabel(it) }
                                    }
                                    LinkRow(
                                        title = "Countries to let through",
                                        detail = trusted.ifEmpty { "None" },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    ) { choosingTrusted = true }
                                }
                            }
                        }
                        item {
                            PrimaryAddButton("Add prefix rule") { editingId = NEW_ENTRY }
                        }
                    } else {
                        item {
                            Text(
                                "Numbers here always get through, even when a prefix rule or foreign-number switch matches. Saved contacts already do.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (allowed.isEmpty()) {
                            item {
                                EmptyCard("No always-allow numbers yet.")
                            }
                        }
                        items(allowed, key = { "allow-${it.id}" }) { entry ->
                            AllowedCardRow(entry) { allowingId = entry.id }
                        }
                        item {
                            PrimaryAddButton("Add always-allow number") { allowingId = NEW_ENTRY }
                        }
                    }
                }

                MainTab.LOG -> LazyColumn(
                    Modifier.weight(1f),
                    state = logListState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Blocked calls",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Stored on this phone only",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (blocked.isNotEmpty()) {
                                TextButton(onClick = { clearingLog = true }) { Text("Clear") }
                            }
                        }
                    }
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    InfoCircleIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    "Tap a call to see when it came and why it was blocked. Nothing here dials a number.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                    if (blocked.isEmpty()) {
                        item {
                            EmptyCard("None yet. Calls that Hushline turns away are listed here, only on this phone.")
                        }
                    }
                    items(blocked, key = { "call-${it.id}" }) { call ->
                        BlockedCallRow(call, call.number in allowedNumbers) { allow(call.number) }
                    }
                }

                MainTab.TOOLS -> LazyColumn(
                    Modifier.weight(1f),
                    state = toolsListState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (FlavorExtras.hasPhoneLogTools) {
                        item { SectionLabel("Phone logs (opt-in)") }
                        item {
                            SwissCard {
                                LinkRow(
                                    title = "Call history",
                                    detail = "Search, correct, add or delete calls, with undo",
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) { showingHistory = true }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                LinkRow(
                                    title = "Texts",
                                    detail = "Search, correct, add or delete plain texts, with undo",
                                    badge = "Active".takeIf { health.editingTexts },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) { showingTexts = true }
                            }
                        }
                    }

                    item { SectionLabel("Screening settings") }
                    item {
                        val heldBack = settings.notifyBlocked && !health.notificationsAllowed
                        SwissCard {
                            LinkRow(
                                title = "Home country",
                                detail = remember(settings.homeCode) { codeLabel(settings.homeCode) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) { choosingHome = true }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SwitchRow(
                                title = "Notify me about blocked calls",
                                detail = if (heldBack) "Not allowed in Android's settings" else "A silent notification for each rejected call",
                                checked = settings.notifyBlocked && !heldBack,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                onChange = ::setNotify,
                            )
                            if (FlavorExtras.hasPhoneLogTools) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SwitchRow(
                                    title = "Remove blocked calls from the phone's history",
                                    detail = "Rejected calls then show only in Hushline",
                                    checked = settings.removeFromHistorySince != null && health.historyAllowed,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    onChange = ::setRemoveFromHistory,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            LinkRow(
                                title = "Keep blocked calls",
                                detail = keepLabel(settings.keepDays),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) { choosingKeep = true }
                        }
                    }

                    item { SectionLabel("Backup & shortcuts") }
                    item {
                        SwissCard {
                            LinkRow(
                                title = "Back up and restore",
                                detail = "Save your rules and settings to a file",
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) { backingUp = true }
                            if (Build.VERSION.SDK_INT >= 33) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                LinkRow(
                                    title = "Add a Pause button to quick settings",
                                    detail = "Swipe down and tap it to pause for 1 hour",
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                ) {
                                    requestPauseTile(context) { say("The Hushline button is already in your quick settings") }
                                }
                            }
                        }
                    }

                    item { SectionLabel("Privacy & about") }
                    item {
                        SwissCard {
                            LinkRow(
                                title = "Privacy policy",
                                detail = "Offline only · Nothing leaves this phone",
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) { showingPrivacy = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopHeaderBar(health: Health, isPaused: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (pillLabel, pillBg, pillFg) = when {
        isPaused -> Triple("Paused", colors.tertiaryContainer, colors.onTertiaryContainer)
        health.roleHeld -> Triple("Active", colors.primaryContainer, colors.onPrimaryContainer)
        else -> Triple("Off", colors.errorContainer, colors.onErrorContainer)
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(10.dp),
            color = colors.primary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                HushlineMark(
                    modifier = Modifier.size(22.dp),
                    barColor = colors.inversePrimary,
                    dotColor = colors.onPrimary,
                )
            }
        }
        Text(
            "Hushline",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Surface(shape = RoundedCornerShape(999.dp), color = pillBg) {
            Text(
                pillLabel,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                color = pillFg,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun HushlineBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(color = colors.outlineVariant)
        NavigationBar(containerColor = colors.surfaceContainer) {
            for (item in MainTab.entries) {
                NavigationBarItem(
                    selected = selected == item,
                    onClick = { onSelect(item) },
                    icon = { Icon(item.icon, contentDescription = null) },
                    label = { Text(item.label) },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = colors.secondaryContainer,
                        selectedIconColor = colors.onSecondaryContainer,
                        selectedTextColor = colors.onSurface,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EditingTextsBanner(onOpenTexts: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Hushline is your messaging app", fontWeight = FontWeight.SemiBold)
                Text("You cannot send texts until you finish editing.", style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = onOpenTexts, modifier = Modifier.heightIn(min = 48.dp)) { Text("Go to texts") }
        }
    }
}

@Composable
private fun HeroStatusCard(
    health: Health,
    isPaused: Boolean,
    pausedUntil: Long,
    now: Long,
    activeRuleCount: Int,
    blockedCount: Int,
    onEnable: () -> Unit,
    onPauseClick: () -> Unit,
    onResume: () -> Unit,
    onOpenLog: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (badgeBg, badgeFg, title, body) = when {
        isPaused -> Quad(
            colors.tertiaryContainer,
            colors.onTertiaryContainer,
            "Screening paused",
            if (pausedUntil == Long.MAX_VALUE) {
                "Every call gets through until you switch blocking back on."
            } else {
                "Every call gets through. Blocking starts again in ${timeLeft(pausedUntil - now)}."
            },
        )
        health.roleHeld -> Quad(
            colors.primaryContainer,
            colors.onPrimaryContainer,
            "Protection active",
            "$activeRuleCount active prefix rule${if (activeRuleCount == 1) "" else "s"} · Rejecting matched calls before your phone rings.",
        )
        health.roleAvailable -> Quad(
            colors.errorContainer,
            colors.onErrorContainer,
            "Screening is off",
            "Nothing is being blocked. Make Hushline your call-screening app to start. It replaces any other app in that role.",
        )
        else -> Quad(
            colors.errorContainer,
            colors.onErrorContainer,
            "Not supported here",
            "This device does not offer call screening to apps.",
        )
    }

    SwissCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = badgeBg,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        HushlineMark(
                            modifier = Modifier.size(26.dp),
                            barColor = badgeFg,
                            dotColor = badgeFg,
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.weight(1f).clickable(onClick = onOpenLog),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("$blockedCount blocked", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("On this phone", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Contacts safe", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("They always ring", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }

            when {
                isPaused -> Button(
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Resume protection now") }
                health.roleHeld -> OutlinedButton(
                    onClick = onPauseClick,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                ) { Text("Pause screening") }
                health.roleAvailable -> Button(
                    onClick = onEnable,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Turn on screening") }
            }
        }
    }
}

private data class Quad(val bg: Color, val fg: Color, val title: String, val body: String)

@Composable
private fun BatteryCard(restricted: Boolean, canRequestPrompt: Boolean, onFix: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.tertiaryContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    AlertTriangleIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onTertiaryContainer,
                )
                Text(
                    if (restricted) "Battery settings are restricting Hushline" else "Keep Hushline available",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onTertiaryContainer,
                )
            }
            Text(
                when {
                    restricted -> "Calls may slip through. Open Battery on the next screen and choose Unrestricted."
                    canRequestPrompt -> "Set battery use to Unrestricted so the phone does not put Hushline to sleep. It only runs when a call arrives."
                    else -> "Open Battery on the next screen and choose Unrestricted so the phone does not put Hushline to sleep. It only runs when a call arrives."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onTertiaryContainer,
            )
            Button(
                onClick = onFix,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (restricted || !canRequestPrompt) "Open settings" else "Set to Unrestricted") }
        }
    }
}

@Composable
private fun RulesSegmentBar(selected: Int, ruleCount: Int, allowCount: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SegmentButton(
                label = "Block prefixes ($ruleCount)",
                selected = selected == 0,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(0) },
            )
            SegmentButton(
                label = "Always allow ($allowCount)",
                selected = selected == 1,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(1) },
            )
        }
    }
}

@Composable
private fun SegmentButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.heightIn(min = 44.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.surfaceContainerLowest else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.outlineVariant) else null,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RuleCardRow(rule: RuleEntity, onEdit: () -> Unit, onToggle: (Boolean) -> Unit) {
    val country = remember(rule.prefix) { Countries.nameFor(rule.prefix) }
    val colors = MaterialTheme.colorScheme
    SwissCard {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).clickable(onClickLabel = "Edit", onClick = onEdit).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(rule.prefix, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                    if (country != null) {
                        Surface(shape = RoundedCornerShape(999.dp), color = colors.surfaceContainerLow) {
                            Text(
                                country,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurface,
                            )
                        }
                    }
                }
                val detail = listOfNotNull("Silenced".takeIf { rule.silence }, rule.label.ifBlank { null }).joinToString(" · ")
                if (detail.isNotEmpty()) {
                    Text(detail, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Switch(
                checked = rule.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = "Block ${rule.prefix}" },
            )
        }
    }
}

@Composable
private fun AllowedCardRow(entry: AllowedNumberEntity, onEdit: () -> Unit) {
    val country = remember(entry.number) { Countries.nameFor(entry.number) }
    SwissCard {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClickLabel = "Edit", onClick = onEdit)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(showNumber(entry.number), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            val detail = listOfNotNull(country, entry.label.ifBlank { null }).joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PrimaryAddButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Icon(PlusIcon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun EmptyCard(text: String) {
    SwissCard {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
