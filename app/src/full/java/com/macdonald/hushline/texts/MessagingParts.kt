package com.macdonald.hushline.texts

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import android.util.Log
import android.widget.Toast
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.MainActivity
import com.macdonald.hushline.core.TextFolder
import com.macdonald.hushline.data.TextStore
import com.macdonald.hushline.ui.showNumber
import kotlinx.coroutines.launch

// Everything Android requires of a messaging app. All of it is switched off except while the owner is editing texts.

private const val TAG = "Hushline"

/** While Hushline is the messaging app, nobody else saves a text that arrives. Losing one here would lose it for good. */
class TextReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val first = parts.firstOrNull() ?: return
        val address = first.displayOriginatingAddress ?: first.originatingAddress.orEmpty()
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody.orEmpty() }
        val sim = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", -1))
        val row = mapOf(
            Sms.ADDRESS to address,
            Sms.BODY to body,
            Sms.TYPE to TextFolder.INBOX.code,
            Sms.DATE to System.currentTimeMillis(),
            Sms.DATE_SENT to first.timestampMillis,
            Sms.READ to 0,
            Sms.SEEN to 0,
            Sms.PROTOCOL to first.protocolIdentifier,
            Sms.REPLY_PATH_PRESENT to if (first.isReplyPathPresent) 1 else 0,
            Sms.SERVICE_CENTER to first.serviceCenterAddress,
            Sms.SUBSCRIPTION_ID to sim.takeIf { it >= 0 },
        )
        // Done here and now, not in the background: Android may stop the app as soon as this returns.
        val saved = try {
            TextStore.saveIncoming(context, row)
        } catch (e: Exception) {
            Log.e(TAG, "An incoming text could not be saved", e)
            false
        }
        val sender = showNumber(address)
        TextSession.tell(context, if (saved) sender else "$sender (could not be saved, copy it now)", body)
        TextSession.refresh(context)
    }
}

/** Fetching picture messages takes a whole messaging app, so the owner is told instead. */
class PictureMessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TextSession.tell(
            context,
            "A picture message is waiting",
            "Hushline cannot fetch it. Finish editing soon. If it does not arrive after that, ask the sender to send it again.",
        )
        TextSession.refresh(context)
    }
}

/** The "decline with a message" replies on the incoming call screen. Hushline never sends texts. */
class QuickReplyService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TextSession.tell(this, "Your reply was not sent", "Hushline cannot send texts. Finish editing first.")
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

/** Opened when another app wants to write a text. */
class ComposeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Toast.makeText(this, "Finish editing texts before sending one", Toast.LENGTH_LONG).show()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

/** Reminds the owner from time to time, and tidies up when Android says the messaging app has changed. */
class SessionReceiver : BroadcastReceiver() {
    @SuppressLint("UnsafeProtectedBroadcastReceiver") // It only looks at the real state, whoever sends it.
    override fun onReceive(context: Context, intent: Intent) {
        TextSession.refresh(context, alert = intent.action == null)
        val pending = goAsync()
        (context.applicationContext as HushlineApp).scope.launch {
            try {
                TextSession.checkHandedBack(context)
            } finally {
                pending.finish()
            }
        }
    }
}
