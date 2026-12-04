package com.macdonald.hushline.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.BaseColumns
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import android.util.Log
import com.macdonald.hushline.core.TextEdit
import com.macdonald.hushline.core.TextFolder
import com.macdonald.hushline.core.TextMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "Hushline"

/**
 * Reads and changes the phone's own texts. Works only while Hushline is the messaging app.
 *
 * Two things differ from the call history:
 * - Google Messages keeps its own copy and does not notice when the words of a text change. It does notice texts that come
 *   and go, so an edit adds a corrected copy and then deletes the original.
 * - Android gives the id of a deleted text to a later one. An id alone is therefore never trusted: before anything is
 *   deleted, its time, sender and words are compared too. Saved texts lose their id as soon as they are deleted.
 */
class TextStore(private val context: Context, private val dao: HushlineDao) {
    private val resolver = context.contentResolver

    suspend fun load(): List<TextMessage> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            BaseColumns._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.TYPE, Sms.DATE, Sms.READ, Sms.SUBSCRIPTION_ID,
        )
        resolver.query(Sms.CONTENT_URI, columns, null, null, "${Sms.DATE} DESC")?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        TextMessage(
                            id = cursor.getLong(0),
                            threadId = cursor.getLong(1),
                            address = cursor.getString(2).orEmpty(),
                            body = cursor.getString(3).orEmpty(),
                            folder = TextFolder.of(cursor.getInt(4)),
                            atMillis = cursor.getLong(5),
                            read = cursor.getInt(6) != 0,
                            sim = if (cursor.isNull(7)) null else cursor.getInt(7).takeIf { it >= 0 },
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    /** Returns how many were deleted. */
    suspend fun delete(messages: Collection<TextMessage>): Int = exclusively {
        val rows = rowsOf(messages)
        if (rows.isEmpty()) return@exclusively 0
        val change = dao.recordChange(change(ChangeKind.DELETE, rows.size), rows)
        var deleted = 0
        for (ids in rows.map { it.first }.chunked(CHUNK)) {
            deleted += resolver.delete(Sms.CONTENT_URI, idIn(ids), null)
            dao.rowsGone(change, ids.toSet())
        }
        if (deleted == 0) dao.forgetChange(change)
        deleted
    }

    /** Returns false if the text is gone or Android refused the new one. The original is then untouched. */
    suspend fun edit(before: TextMessage, edit: TextEdit): Boolean = exclusively {
        val (oldId, old) = rowsOf(listOf(before)).firstOrNull() ?: return@exclusively false
        val change = dao.recordChange(change(ChangeKind.EDIT, 1), listOf(oldId to old))
        val edited = edit.appliedTo(old, before)
        val newId = insert(context, edited)
        if (newId == null) {
            dao.forgetChange(change)
            return@exclusively false
        }
        dao.addChangedRow(change, newId, edited.asAdded())
        if (resolver.delete(Sms.CONTENT_URI, idIn(listOf(oldId)), null) == 0) {
            // Two copies would be worse than no change.
            resolver.delete(Sms.CONTENT_URI, idIn(listOf(newId)), null)
            dao.forgetChange(change)
            return@exclusively false
        }
        dao.rowsGone(change, setOf(oldId))
        true
    }

    suspend fun add(edit: TextEdit): Boolean = exclusively {
        val row = edit.toNewRow()
        val id = insert(context, row) ?: return@exclusively false
        dao.recordChange(change(ChangeKind.ADD, 1), listOf(id to row.asAdded()))
        true
    }

    /** Undoes the newest change, but only if it is [expected] when that is given. Returns what to tell the owner. */
    suspend fun undoLast(expected: Long? = null): String = exclusively {
        val change = dao.lastChange(ChangeSource.TEXTS) ?: return@exclusively "Nothing to undo"
        if (expected != null && change.id != expected) {
            return@exclusively "There is a newer change. Undo them in order from “Changes”."
        }
        val saved = dao.changedRows(change.id).map { it to historyRowOf(it.json) }
        val present = rows(saved.map { it.first.rowId }.filter { it > 0 }).toMap()
        fun isStillThere(row: HistoryChangedRowEntity, content: HistoryRow) =
            present[row.rowId]?.isSameTextAs(content) == true

        // First put back what was taken away, then take away what was added, so a crash cannot lose a text.
        var missing = 0
        val threads = HashMap<Long, Long>()
        for ((row, content) in saved.filter { !it.second.isAdded() }) {
            val id = if (isStillThere(row, content)) row.rowId else insert(context, content, threads)
            if (id == null) missing++ else dao.rowRestored(row, id)
        }
        // Still on the undo list, so nothing is lost.
        if (missing > 0) {
            return@exclusively "$missing of ${change.count} texts could not be put back. They are still saved here."
        }
        var gone = 0
        for ((row, content) in saved.filter { it.second.isAdded() }) {
            if (!isStillThere(row, content) || resolver.delete(Sms.CONTENT_URI, idIn(listOf(row.rowId)), null) == 0) gone++
        }
        dao.forgetChange(change.id)
        if (gone == 0) "Undone" else "That text had already been changed or deleted elsewhere"
    }

    /** The texts that are still exactly what the owner saw. */
    private fun rowsOf(messages: Collection<TextMessage>): List<Pair<Long, HistoryRow>> {
        val seen = messages.associateBy { it.id }
        return rows(seen.keys).filter { (id, row) ->
            val message = seen.getValue(id)
            row.isSameTextAs(mapOf(Sms.DATE to message.atMillis, Sms.ADDRESS to message.address, Sms.BODY to message.body))
        }
    }

    private fun rows(ids: Collection<Long>): List<Pair<Long, HistoryRow>> = ids.chunked(CHUNK).flatMap { chunk ->
        resolver.query(Sms.CONTENT_URI, null, idIn(chunk), null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            buildList { while (cursor.moveToNext()) add(cursor.getLong(idColumn) to cursor.toRow()) }
        }.orEmpty()
    }

    private fun change(kind: ChangeKind, count: Int) =
        HistoryChangeEntity(kind = kind, atMillis = System.currentTimeMillis(), count = count, source = ChangeSource.TEXTS)

    private suspend fun <T> exclusively(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { LOCK.withLock { block() } }

    companion object {
        private val LOCK = Mutex()
        private const val CHUNK = 200
        private val THREADS: Uri = Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()

        private fun idIn(ids: List<Long>) = "${BaseColumns._ID} IN (${ids.joinToString(",")})"

        /** Files a text that has just arrived. Returns false if Android refused it. */
        fun saveIncoming(context: Context, row: HistoryRow): Boolean = insert(context, row) != null

        /**
         * Returns the new id, or null if Android refused. [threads] remembers which conversation each old one became, so
         * that putting back many texts does not look it up every time.
         */
        private fun insert(context: Context, row: HistoryRow, threads: MutableMap<Long, Long> = HashMap()): Long? {
            val values = row.forInsert().toMutableMap()
            val thread = (values[Sms.THREAD_ID] as? Number)?.toLong()
            // Android removes a conversation with its last text, so find or make the right one again.
            val known = thread?.let(threads::get)
            if (known != null) {
                values[Sms.THREAD_ID] = known
            } else if (thread == null || !threadExists(context, thread)) {
                values.remove(Sms.THREAD_ID)
                val address = values[Sms.ADDRESS]?.toString()
                if (!address.isNullOrEmpty()) {
                    runCatching { Threads.getOrCreateThreadId(context, address) }.onSuccess { values[Sms.THREAD_ID] = it }
                }
            }
            (values[Sms.THREAD_ID] as? Number)?.let { if (thread != null) threads[thread] = it.toLong() }
            return tryInsert(context, values) ?: tryInsert(context, values.filterKeys(STANDARD_TEXT_COLUMNS::contains))
        }

        private fun threadExists(context: Context, id: Long): Boolean = runCatching {
            context.contentResolver
                .query(THREADS, arrayOf(BaseColumns._ID), "${BaseColumns._ID} = ?", arrayOf(id.toString()), null)
                ?.use { it.moveToFirst() }
        }.getOrNull() ?: false

        private fun tryInsert(context: Context, values: HistoryRow): Long? = try {
            context.contentResolver.insert(Sms.CONTENT_URI, values.toContentValues())
                ?.let(ContentUris::parseId)?.takeIf { it > 0 }
        } catch (e: Exception) {
            Log.w(TAG, "Could not insert ${values.size} columns into the texts: ${e.javaClass.simpleName}")
            null
        }
    }
}
