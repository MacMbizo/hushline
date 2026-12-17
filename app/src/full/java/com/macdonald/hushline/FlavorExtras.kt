package com.macdonald.hushline

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.macdonald.hushline.data.CALL_HISTORY_PERMISSIONS
import com.macdonald.hushline.data.CallHistoryStore
import com.macdonald.hushline.texts.TextSession
import com.macdonald.hushline.ui.CallHistoryScreen
import com.macdonald.hushline.ui.TextsScreen
import kotlinx.coroutines.launch

/** Full flavor: exposes opt-in call history and plain-SMS editors plus battery optimization prompt. */
object FlavorExtras {
    const val hasPhoneLogTools: Boolean = true
    const val canRequestBatteryPrompt: Boolean = true
    const val seedDefaultPrefix: Boolean = true
    val callHistoryPermissions: Array<String> = CALL_HISTORY_PERMISSIONS

    fun canEditCallHistory(context: Context): Boolean =
        com.macdonald.hushline.data.canEditCallHistory(context)

    fun isEditingTexts(context: Context): Boolean = TextSession.isActive(context)

    fun onResume(context: Context, app: HushlineApp) {
        TextSession.refresh(context)
        app.scope.launch { TextSession.checkHandedBack(context) }
    }

    fun removeRejectedFromHistory(context: Context, sinceMillis: Long): Int =
        CallHistoryStore.removeRejected(context, sinceMillis)

    @SuppressLint("BatteryLife")
    fun batterySettingsIntent(context: Context, backgroundRestricted: Boolean): Intent {
        val appUri = Uri.fromParts("package", context.packageName, null)
        return if (backgroundRestricted) {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri)
        } else {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, appUri)
        }
    }

    @Composable
    fun CallHistoryHost(
        app: HushlineApp,
        homeCode: String,
        insets: PaddingValues,
        say: (String) -> Unit,
        offerUndo: (String, suspend () -> Unit) -> Unit,
        onBack: () -> Unit,
    ) {
        CallHistoryScreen(app, homeCode, insets, say, offerUndo, onBack)
    }

    @Composable
    fun TextsHost(
        app: HushlineApp,
        homeCode: String,
        insets: PaddingValues,
        say: (String) -> Unit,
        offerUndo: (String, suspend () -> Unit) -> Unit,
        onBack: () -> Unit,
    ) {
        TextsScreen(app, homeCode, insets, say, offerUndo, onBack)
    }
}
