package com.macdonald.hushline.ui

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.data.BlockedCallEntity
import com.macdonald.hushline.data.RuleEntity
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

private data class Health(
    val roleAvailable: Boolean,
    val roleHeld: Boolean,
    val backgroundRestricted: Boolean,
    val batteryUnrestricted: Boolean,
)

private fun readHealth(context: Context): Health {
    val roles = context.getSystemService(RoleManager::class.java)
    return Health(
        roleAvailable = roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING),
        roleHeld = roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING),
        backgroundRestricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
        batteryUnrestricted = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName),
    )
}

@SuppressLint("BatteryLife")
@Composable
fun MainScreen(app: HushlineApp) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(readHealth(context)) }
    // Role and battery settings can change outside the app, so look again every time it comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { health = readHealth(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        health = readHealth(context)
    }

    val rules by remember { app.dao.observeRules() }.collectAsStateWithLifecycle(emptyList())
    val blocked by remember { app.dao.observeBlocked() }.collectAsStateWithLifecycle(emptyList())

    Scaffold { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Hushline", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold) }
            item {
                StatusCard(health) {
                    val roles = context.getSystemService(RoleManager::class.java)
                    launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                }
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
            item { SectionTitle("Blocked prefixes") }
            items(rules, key = { "rule-${it.id}" }) { RuleRow(it) }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Blocked calls", Modifier.weight(1f))
                    if (blocked.isNotEmpty()) {
                        TextButton(onClick = { app.scope.launch { app.dao.clearBlocked() } }) { Text("Clear") }
                    }
                }
            }
            if (blocked.isEmpty()) {
                item {
                    Text(
                        "None yet. Calls that Hushline turns away are listed here, only on this phone.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(blocked, key = { "call-${it.id}" }) { BlockedRow(it) }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Notice(title: String, body: String, container: Color, content: Color, action: @Composable () -> Unit = {}) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
private fun StatusCard(health: Health, onEnable: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    when {
        health.roleHeld -> Notice(
            "Screening is on",
            "Matching calls are rejected before the phone rings. Saved contacts always get through.",
            colors.primaryContainer,
            colors.onPrimaryContainer,
        )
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
private fun RuleRow(rule: RuleEntity) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(rule.prefix, fontWeight = FontWeight.SemiBold)
        Text(rule.label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!rule.enabled) Text("Off")
    }
}

@Composable
private fun BlockedRow(call: BlockedCallEntity) {
    val time = remember(call.atMillis) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(call.atMillis))
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        Text(call.number, fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(time, call.ruleLabel, call.rulePrefix?.let { "rule $it" }).joinToString(" · "),
            color = muted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text("Received as ${call.rawHandle}", color = muted, style = MaterialTheme.typography.bodySmall)
    }
}
