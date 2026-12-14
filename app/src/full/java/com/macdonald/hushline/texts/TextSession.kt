package com.macdonald.hushline.texts

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import com.macdonald.hushline.MainActivity
import com.macdonald.hushline.R
import kotlinx.coroutines.delay

/**
 * Android lets only the phone's messaging app change texts, so Hushline takes that role while the owner edits and then
 * hands it back. The parts that make it a messaging app are switched on only for that time. Otherwise Android would
 * offer Hushline for sending texts, which it cannot do.
 */
object TextSession {
    private val PARTS = listOf(
        TextReceiver::class.java, PictureMessageReceiver::class.java, QuickReplyService::class.java, ComposeActivity::class.java,
    )
    private const val REMINDERS = "messaging_session"
    private const val INCOMING = "incoming_texts"
    private const val REMINDER_ID = 2_000_000_001
    private const val REMIND_EVERY = 10 * 60_000L
    private const val CHECK_AFTER = 4_000L
    private const val RESULT_ID = 2_000_000_002
    private const val PREVIOUS = "previous_app"
    private const val FINISHING = "finishing"

    private fun saved(context: Context) = context.getSharedPreferences("text_session", Context.MODE_PRIVATE)

    /** Asks the role manager, because `getDefaultSmsPackage` gave a wrong answer just after Hushline got the role. */
    fun isActive(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)

    private fun nameOf(context: Context, app: String?): String = app?.let {
        runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(it, 0)).toString() } }.getOrNull()
    } ?: "another app"

    private fun previousPackage(context: Context): String? = saved(context).getString(PREVIOUS, null)

    /** The screen on which the owner agrees. Null if this phone has no such role. */
    @SuppressLint("ApplySharedPref", "UseKtx")
    fun startIntent(context: Context): Intent? {
        val roles = context.getSystemService(RoleManager::class.java)
        if (!roles.isRoleAvailable(RoleManager.ROLE_SMS)) return null
        val current = Telephony.Sms.getDefaultSmsPackage(context)
        // Written at once: without it, Hushline would not know where to hand messaging back to.
        if (current != null && current != context.packageName) saved(context).edit().putString(PREVIOUS, current).commit()
        setParts(context, on = true)
        return roles.createRequestRoleIntent(RoleManager.ROLE_SMS)
    }

    /**
     * Hands messaging back. Once Hushline no longer has the parts of a messaging app, Android at once gives the role to the
     * one that came with the phone, and stops Hushline. Returns false if the owner has to do it in Android's settings.
     */
    @SuppressLint("ApplySharedPref", "UseKtx")
    suspend fun finish(context: Context): Boolean {
        val previous = previousPackage(context) ?: return false
        val packages = context.packageManager
        val cameWithPhone = runCatching {
            packages.getApplicationInfo(previous, 0).run { enabled && flags and ApplicationInfo.FLAG_SYSTEM != 0 }
        }.getOrDefault(false)
        if (!cameWithPhone) return false
        saved(context).edit().putBoolean(FINISHING, true).commit()
        // Android is about to stop Hushline, so the reminder goes now, and an alarm wakes it to see how it went.
        context.getSystemService(NotificationManager::class.java).cancel(REMINDER_ID)
        wakeIn(context, CHECK_AFTER)
        setParts(context, on = false)
        repeat(20) {
            delay(250)
            if (!isActive(context)) return true
        }
        // Without its parts Hushline would lose texts, so it must not stay the messaging app like this.
        setParts(context, on = true)
        saved(context).edit().putBoolean(FINISHING, false).commit()
        return false
    }

    /** After [finish], makes sure messaging went back to where it came from. */
    suspend fun checkHandedBack(context: Context) {
        if (isActive(context) || !saved(context).getBoolean(FINISHING, false)) return
        val previous = previousPackage(context)
        var now: String? = null
        for (attempt in 1..12) {
            now = Telephony.Sms.getDefaultSmsPackage(context)
            if (now == previous) break
            delay(500)
        }
        saved(context).edit().putBoolean(FINISHING, false).apply()
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (previous != null && now == previous) {
            notifications.createNotificationChannel(reminderChannel())
            val open = context.packageManager.getLaunchIntentForPackage(previous) ?: settingsIntent()
            notifications.notify(
                RESULT_ID,
                builder(context, REMINDERS)
                    .setContentTitle("${nameOf(context, previous)} is your messaging app again")
                    .setContentText("Open it once, so that it can catch up with your changes.")
                    .setContentIntent(PendingIntent.getActivity(context, 2, open, PendingIntent.FLAG_IMMUTABLE))
                    .setAutoCancel(true)
                    .build(),
            )
            return
        }
        val text = "It was ${nameOf(context, previous)} before you edited texts, and that has changed. Tap to choose it."
        notifications.createNotificationChannel(incomingChannel())
        notifications.notify(
            RESULT_ID,
            builder(context, INCOMING)
                .setContentTitle("Choose your messaging app")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, 3, settingsIntent(), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)

    /** Brings the reminder and the switched-on parts in line with who the messaging app is now. */
    fun refresh(context: Context, alert: Boolean = false) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        if (!isActive(context)) {
            if (!saved(context).getBoolean(FINISHING, false)) alarms(context).cancel(wake(context))
            notifications.cancel(REMINDER_ID)
            setParts(context, on = false)
            return
        }
        wakeIn(context, REMIND_EVERY)
        notifications.createNotificationChannel(reminderChannel())
        notifications.notify(
            REMINDER_ID,
            builder(context, REMINDERS)
                .setContentTitle("Hushline is your messaging app")
                .setContentText("You cannot send texts until you finish editing. Tap to finish.")
                .setOngoing(true)
                .setOnlyAlertOnce(!alert)
                .build(),
        )
    }

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun wake(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, SessionReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun wakeIn(context: Context, millis: Long) =
        alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + millis, wake(context))

    /** Shows something that arrived during a session. */
    fun tell(context: Context, title: String, text: String) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(incomingChannel())
        notifications.notify(
            "text",
            System.nanoTime().toInt(),
            builder(context, INCOMING)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun reminderChannel() =
        NotificationChannel(REMINDERS, "Text editing reminder", NotificationManager.IMPORTANCE_DEFAULT)

    private fun incomingChannel() =
        NotificationChannel(INCOMING, "Texts that arrive while editing", NotificationManager.IMPORTANCE_HIGH)

    private fun builder(context: Context, channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.icon_background))
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    private fun setParts(context: Context, on: Boolean) {
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        for (part in PARTS) {
            val name = ComponentName(context, part)
            if (context.packageManager.getComponentEnabledSetting(name) != state) {
                context.packageManager.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
