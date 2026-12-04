package com.macdonald.hushline.screening

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.macdonald.hushline.MainActivity
import com.macdonald.hushline.R
import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.ui.showNumber

/** The optional notice after a call was turned away. It makes no sound: the point of the app is quiet. */
object BlockedNotifier {
    private const val CHANNEL = "blocked_calls"

    /** False when Android, or the owner in Android's settings, is holding these notifications back. */
    fun isAllowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun show(context: Context, id: Int, number: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Blocked calls", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.icon_background))
                .setContentTitle(Countries.nameFor(number)?.let { "Blocked a call from $it" } ?: "Blocked a call")
                .setContentText(showNumber(number))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
