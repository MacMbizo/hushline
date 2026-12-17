package com.macdonald.hushline

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** Play flavor: excludes call-log, SMS, and ignore-battery-optimizations permissions and editors. */
object FlavorExtras {
    const val hasPhoneLogTools: Boolean = false
    const val canRequestBatteryPrompt: Boolean = false
    const val seedDefaultPrefix: Boolean = false
    val callHistoryPermissions: Array<String> = emptyArray()

    fun canEditCallHistory(context: Context): Boolean = false

    fun isEditingTexts(context: Context): Boolean = false

    fun onResume(context: Context, app: HushlineApp) = Unit

    fun removeRejectedFromHistory(context: Context, sinceMillis: Long): Int = 0

    @SuppressLint("BatteryLife")
    fun batterySettingsIntent(context: Context, backgroundRestricted: Boolean): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    @Composable
    fun CallHistoryHost(
        app: HushlineApp,
        homeCode: String,
        insets: PaddingValues,
        say: (String) -> Unit,
        offerUndo: (String, suspend () -> Unit) -> Unit,
        onBack: () -> Unit,
    ) {
        LaunchedEffect(Unit) { onBack() }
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
        LaunchedEffect(Unit) { onBack() }
    }
}
