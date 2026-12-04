package com.macdonald.hushline.screening

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.format.DateFormat
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.MainActivity
import com.macdonald.hushline.core.PauseLength
import com.macdonald.hushline.data.pauseUntil
import com.macdonald.hushline.data.toAppSettings
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The quick settings button. Lit means calls are being blocked. One tap pauses for an hour, the next resumes. */
class PauseTileService : TileService() {
    private val app get() = application as HushlineApp

    override fun onStartListening() = refresh()

    override fun onClick() {
        if (!holdsScreeningRole(this)) {
            openApp()
            return
        }
        app.scope.launch {
            val now = System.currentTimeMillis()
            val paused = now < app.dao.settings().toAppSettings().pausedUntilMillis
            app.dao.pauseUntil(if (paused) 0 else PauseLength.ONE_HOUR.endMillis(now, ZoneId.systemDefault()))
            refresh()
        }
    }

    private fun refresh() {
        app.scope.launch {
            val until = app.dao.settings().toAppSettings().pausedUntilMillis
            val on = holdsScreeningRole(this@PauseTileService)
            val paused = System.currentTimeMillis() < until
            withContext(Dispatchers.Main) {
                // Null once the panel has been closed.
                val tile = qsTile ?: return@withContext
                tile.state = if (on && !paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.subtitle = when {
                    !on -> "Screening is off"
                    !paused -> "Blocking"
                    until == Long.MAX_VALUE -> "Paused"
                    else -> "Paused until ${DateFormat.getTimeFormat(this@PauseTileService).format(Date(until))}"
                }
                tile.updateTile()
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
