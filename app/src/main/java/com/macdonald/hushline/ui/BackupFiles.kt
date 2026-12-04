package com.macdonald.hushline.ui

import android.net.Uri
import android.util.Log
import com.macdonald.hushline.HushlineApp
import com.macdonald.hushline.data.Backup
import com.macdonald.hushline.data.BackupException
import com.macdonald.hushline.data.toAppSettings
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Far more than any real backup, so that picking a huge file by mistake cannot use up the memory. */
private const val MAX_CHARS = 2_000_000

/** Returns what to tell the owner. */
suspend fun writeBackup(app: HushlineApp, uri: Uri): String = withContext(Dispatchers.IO) {
    try {
        val json = Backup.of(app.dao.rules(), app.dao.allowed(), app.dao.settings().toAppSettings()).toJson()
        // "wt" empties the file first, in case it replaces a longer one.
        val stream = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No stream")
        stream.bufferedWriter().use { it.write(json) }
        "Backup saved"
    } catch (e: Exception) {
        Log.e("Hushline", "Backup failed", e)
        "The backup could not be saved. Try another folder."
    }
}

suspend fun readBackup(app: HushlineApp, uri: Uri): Backup = withContext(Dispatchers.IO) {
    val text = try {
        app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            val text = StringBuilder()
            val buffer = CharArray(8_192)
            while (text.length < MAX_CHARS) {
                val read = reader.read(buffer)
                if (read < 0) break
                text.appendRange(buffer, 0, read)
            }
            text.toString()
        }
    } catch (e: Exception) {
        Log.e("Hushline", "Reading the backup failed", e)
        null
    }
    Backup.parse(text ?: throw BackupException("The file could not be opened"))
}
