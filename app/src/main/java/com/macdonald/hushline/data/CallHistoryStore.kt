package com.macdonald.hushline.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.BaseColumns
import android.provider.CallLog.Calls
import android.util.Log
import com.macdonald.hushline.core.CallAccount
import com.macdonald.hushline.core.CallEdit
import com.macdonald.hushline.core.CallKind
import com.macdonald.hushline.core.HistoryCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "Hushline"

val CALL_HISTORY_PERMISSIONS = arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)

fun canEditCallHistory(context: Context): Boolean =
    CALL_HISTORY_PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/**
 * Reads and changes the phone's own call history. Call screening does not use this class.
 *
 * Edits and deletions are written to the undo list first and only then made, so a crash in between cannot lose a call.
 */
class CallHistoryStore(private val context: Context, private val dao: HushlineDao) {
    private val resolver = context.contentResolver

    suspend fun load(): List<HistoryCall> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            BaseColumns._ID, Calls.NUMBER, Calls.CACHED_NAME, Calls.TYPE, Calls.DATE, Calls.DURATION,
            Calls.PHONE_ACCOUNT_COMPONENT_NAME, Calls.PHONE_ACCOUNT_ID,
        )
        resolver.query(Calls.CONTENT_URI, columns, null, null, "${Calls.DATE} DESC")?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.toCall()) }
        }.orEmpty()
    }

    private fun Cursor.toCall(): HistoryCall {
        val component = getString(6)
        val accountId = getString(7)
        return HistoryCall(
            id = getLong(0),
            number = getString(1).orEmpty(),
            name = getString(2)?.ifBlank { null },
            kind = CallKind.of(getInt(3)),
            atMillis = getLong(4),
            durationSeconds = getLong(5),
            account = if (component != null && accountId != null) CallAccount(component, accountId) else null,
        )
    }

    /** Returns how many were deleted. */
    suspend fun delete(ids: Collection<Long>): Int = exclusively {
        val rows = ids.chunked(CHUNK).flatMap(::rows)
        if (rows.isEmpty()) return@exclusively 0
        val change = dao.recordChange(HistoryChangeEntity(kind = ChangeKind.DELETE, atMillis = now(), count = rows.size), rows)
        val deleted = rows.map { it.first }.chunked(CHUNK).sumOf { resolver.delete(Calls.CONTENT_URI, idIn(it), null) }
        if (deleted == 0) dao.forgetChange(change)
        deleted
    }

    /** Returns false if the call is no longer in the history. */
    suspend fun edit(before: HistoryCall, edit: CallEdit): Boolean = exclusively {
        val values = edit.changesTo(before)
        if (values.isEmpty()) return@exclusively true
        val rows = rows(listOf(before.id))
        if (rows.isEmpty()) return@exclusively false
        val change = dao.recordChange(HistoryChangeEntity(kind = ChangeKind.EDIT, atMillis = now(), count = 1), rows)
        val updated = try {
            update(before.id, values)
        } catch (e: Exception) {
            dao.forgetChange(change)
            throw e
        }
        if (!updated) dao.forgetChange(change)
        updated
    }

    suspend fun add(edit: CallEdit): Boolean = exclusively {
        val id = insert(edit.toNewRow()) ?: return@exclusively false
        dao.recordChange(HistoryChangeEntity(kind = ChangeKind.ADD, atMillis = now(), count = 1), listOf(id to emptyMap()))
        true
    }

    /** Undoes the newest change, but only if it is [expected] when that is given. Returns what to tell the owner. */
    suspend fun undoLast(expected: Long? = null): String = exclusively {
        val change = dao.lastChange() ?: return@exclusively "Nothing to undo"
        if (expected != null && change.id != expected) {
            return@exclusively "There is a newer change. Undo them in order from “Changes”."
        }
        val saved = dao.changedRows(change.id)
        var missing = 0
        when (change.kind) {
            ChangeKind.ADD -> saved.forEach {
                if (resolver.delete(Calls.CONTENT_URI, idIn(listOf(it.rowId)), null) == 0) missing++
            }
            ChangeKind.EDIT -> saved.forEach {
                val before = historyRowOf(it.json).filterKeys(EDITED_COLUMNS::contains)
                if (!update(it.rowId, before)) missing++
            }
            ChangeKind.DELETE -> {
                // If the deletion stopped halfway, some of these calls never went away and must not be added twice.
                val present = saved.map { it.rowId }.chunked(CHUNK).flatMap(::rows).toMap()
                saved.forEach {
                    val row = historyRowOf(it.json)
                    val id = if (present[it.rowId]?.isSameCallAs(row) == true) it.rowId else insert(row)
                    if (id == null) {
                        missing++
                    } else {
                        // One at a time, so stopping halfway and undoing again cannot put a call back twice.
                        dao.rowRestored(it, id)
                    }
                }
            }
        }
        when {
            missing == 0 || change.kind != ChangeKind.DELETE -> {
                dao.forgetChange(change.id)
                if (missing == 0) "Undone" else "That call is no longer in the history"
            }
            // Still on the undo list, so nothing is lost.
            else -> "$missing of ${saved.size} calls could not be put back. They are still saved here."
        }
    }

    private fun rows(ids: List<Long>): List<Pair<Long, HistoryRow>> =
        resolver.query(Calls.CONTENT_URI, null, idIn(ids), null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            buildList { while (cursor.moveToNext()) add(cursor.getLong(idColumn) to cursor.toRow()) }
        }.orEmpty()

    private fun Cursor.toRow(): HistoryRow = (0 until columnCount).associate { i ->
        getColumnName(i) to when (getType(i)) {
            Cursor.FIELD_TYPE_INTEGER -> getLong(i)
            Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
            Cursor.FIELD_TYPE_STRING -> getString(i)
            else -> null
        }
    }

    private fun HistoryRow.isSameCallAs(other: HistoryRow): Boolean =
        listOf(Calls.DATE, Calls.NUMBER).all { this[it]?.toString() == other[it]?.toString() }

    private fun update(id: Long, values: HistoryRow): Boolean =
        resolver.update(Calls.CONTENT_URI, values.toContentValues(), idIn(listOf(id)), null) > 0

    /** Returns the new id, or null if Android refused. */
    private fun insert(row: HistoryRow): Long? {
        // Empty columns get their defaults, and the id is Android's to choose.
        val values = row.filter { (column, value) -> value != null && column != BaseColumns._ID }
        return tryInsert(values) ?: tryInsert(values.filterKeys(STANDARD_COLUMNS::contains))
    }

    private fun tryInsert(values: HistoryRow): Long? = try {
        resolver.insert(Calls.CONTENT_URI, values.toContentValues())?.let(ContentUris::parseId)?.takeIf { it > 0 }
    } catch (e: Exception) {
        // Some columns of this phone's maker may be read-only. The caller then tries the standard ones alone.
        Log.w(TAG, "Could not insert ${values.size} columns into the call history: ${e.javaClass.simpleName}")
        null
    }

    private fun HistoryRow.toContentValues() = ContentValues().also { target ->
        forEach { (column, value) ->
            when (value) {
                null -> target.putNull(column)
                is Number -> if (value is Double) target.put(column, value) else target.put(column, value.toLong())
                else -> target.put(column, value.toString())
            }
        }
    }

    private suspend fun <T> exclusively(block: suspend () -> T): T = withContext(Dispatchers.IO) { LOCK.withLock { block() } }

    companion object {
        private val LOCK = Mutex()
        private const val CHUNK = 200
        private val STANDARD_COLUMNS = EDITED_COLUMNS + setOf(
            Calls.COUNTRY_ISO, Calls.FEATURES, Calls.NEW, Calls.IS_READ, Calls.POST_DIAL_DIGITS, Calls.VIA_NUMBER,
        )

        private fun now() = System.currentTimeMillis()
        private fun idIn(ids: List<Long>) = "${BaseColumns._ID} IN (${ids.joinToString(",")})"

        /**
         * Deletes the history entries of calls Hushline itself rejected since [sinceMillis]. They stay in Hushline's list,
         * so they are not put on the undo list. Returns how many were deleted.
         */
        fun removeRejected(context: Context, sinceMillis: Long): Int {
            if (!canEditCallHistory(context)) return 0
            return context.contentResolver.delete(
                Calls.CONTENT_URI,
                "${Calls.TYPE} = ${Calls.BLOCKED_TYPE} AND ${Calls.DATE} >= ? AND ${Calls.CALL_SCREENING_COMPONENT_NAME} LIKE ?",
                arrayOf(sinceMillis.toString(), "${context.packageName}/%"),
            )
        }
    }
}
