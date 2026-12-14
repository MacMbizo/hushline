package com.macdonald.hushline.screening

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import com.macdonald.hushline.FlavorExtras
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.core.CallDecider
import com.macdonald.hushline.core.Decision
import com.macdonald.hushline.data.BlockedCallEntity
import com.macdonald.hushline.data.pruneBlocked
import com.macdonald.hushline.data.screeningConfig
import com.macdonald.hushline.data.toAppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** If anything goes wrong here, the call goes through. An error must never block a genuine call. */
class HushlineScreeningService : CallScreeningService() {

    override fun onScreenCall(details: Call.Details) {
        val app = application as HushlineApp
        val raw = details.handle?.schemeSpecificPart
        val incoming = details.callDirection == Call.Details.DIRECTION_INCOMING

        // Not a child of the waiting coroutine, so a stuck database cannot hold up the timeout.
        val pending = app.scope.async {
            CallDecider.decide(raw, incoming, app.dao.screeningConfig(), System.currentTimeMillis())
        }

        app.scope.launch(Dispatchers.Main.immediate) {
            val decision = try {
                withTimeoutOrNull(DECISION_TIMEOUT_MILLIS) { pending.await() }
            } catch (e: Exception) {
                Log.e(TAG, "Screening failed, letting the call through", e)
                null
            }
            val block = decision as? Decision.Block
            try {
                val response = when {
                    block == null -> allow()
                    block.silence -> silence()
                    else -> reject()
                }
                respondToCall(details, response)
            } catch (e: Exception) {
                Log.e(TAG, "Could not answer Android", e)
                return@launch
            }
            if (block != null) record(app, raw.orEmpty(), block)
        }
    }

    private fun record(app: HushlineApp, raw: String, block: Decision.Block) {
        app.scope.launch {
            val id = try {
                app.dao.logBlocked(
                    BlockedCallEntity(
                        rawHandle = raw,
                        number = block.number,
                        rulePrefix = block.rule?.prefix,
                        ruleLabel = block.rule?.label,
                        atMillis = System.currentTimeMillis(),
                        silenced = block.silence,
                    ),
                )
            } catch (e: Exception) {
                Log.e(TAG, "Call was blocked but could not be logged", e)
                0L
            }
            try {
                val settings = app.dao.settings().toAppSettings()
                app.dao.pruneBlocked(settings)
                // The phone already shows its own missed-call notice for a silenced call.
                if (settings.notifyBlocked && !block.silence && BlockedNotifier.isAllowed(app)) {
                    BlockedNotifier.show(app, id.toInt(), block.number)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Call was blocked but tidying up or notifying failed", e)
            }
            if (!block.silence) removeFromHistory(app)
        }
    }

    /** Android adds the rejected call to its history a moment after this service has answered, so look more than once. */
    private suspend fun removeFromHistory(app: HushlineApp) {
        if (!FlavorExtras.hasPhoneLogTools) return
        try {
            val since = app.dao.settings().toAppSettings().removeFromHistorySince ?: return
            repeat(HISTORY_TRIES) {
                delay(HISTORY_WAIT_MILLIS)
                if (FlavorExtras.removeRejectedFromHistory(app, since) > 0) return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Call was blocked but could not be removed from the history", e)
        }
    }

    private fun allow() = CallResponse.Builder().build()

    private fun silence() = CallResponse.Builder().setSilenceCall(true).build()

    private fun reject() = CallResponse.Builder()
        .setDisallowCall(true)
        .setRejectCall(true)
        .setSkipNotification(true)
        .setSkipCallLog(false)
        .build()

    private companion object {
        const val TAG = "Hushline"
        const val HISTORY_TRIES = 5
        const val HISTORY_WAIT_MILLIS = 1_500L

        /** Android gives up after 5 seconds. */
        const val DECISION_TIMEOUT_MILLIS = 3_500L
    }
}
