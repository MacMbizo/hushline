package com.macdonald.hushline.data

import android.provider.BaseColumns
import android.provider.Telephony.Sms
import com.macdonald.hushline.core.TextEdit
import com.macdonald.hushline.core.TextFolder
import com.macdonald.hushline.core.TextMessage

val STANDARD_TEXT_COLUMNS: Set<String> = setOf(
    Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.TYPE, Sms.DATE, Sms.DATE_SENT, Sms.READ, Sms.SEEN, Sms.SUBSCRIPTION_ID,
    Sms.STATUS, Sms.PROTOCOL, Sms.LOCKED, Sms.SERVICE_CENTER, Sms.ERROR_CODE, Sms.REPLY_PATH_PRESENT,
)

/** Marks a saved row as one Hushline added, which undo has to remove instead of put back. */
private const val ADDED = "hushline_added"

private val IDENTITY = listOf(Sms.DATE, Sms.ADDRESS, Sms.BODY)
private val WAITING = setOf(TextFolder.OUTBOX.code.toString(), TextFolder.QUEUED.code.toString())

fun HistoryRow.asAdded(): HistoryRow = filterKeys(IDENTITY::contains) + (ADDED to 1)

fun HistoryRow.isAdded(): Boolean = ADDED in this

fun HistoryRow.isSameTextAs(other: HistoryRow): Boolean =
    IDENTITY.all { this[it]?.toString().orEmpty() == other[it]?.toString().orEmpty() }

/** The whole original with the owner's changes, so columns only this phone's maker knows are kept. */
fun TextEdit.appliedTo(old: HistoryRow, before: TextMessage): HistoryRow = old + buildMap<String, Any?> {
    if (address != before.address) {
        put(Sms.ADDRESS, address)
        // Another sender means another conversation.
        put(Sms.THREAD_ID, null)
    }
    put(Sms.BODY, body)
    if (folder != null) put(Sms.TYPE, folder.code)
    if (atMillis != before.atMillis) {
        put(Sms.DATE, atMillis)
        if (((old[Sms.DATE_SENT] as? Number)?.toLong() ?: 0) > 0) put(Sms.DATE_SENT, atMillis)
    }
    put(Sms.READ, if (read) 1 else 0)
    if (sim != null) put(Sms.SUBSCRIPTION_ID, sim)
}

/** A complete new entry. It is marked as seen, so it does not set off a notification. */
fun TextEdit.toNewRow(): HistoryRow = buildMap {
    put(Sms.ADDRESS, address)
    put(Sms.BODY, body)
    put(Sms.TYPE, requireNotNull(folder).code)
    put(Sms.DATE, atMillis)
    put(Sms.DATE_SENT, if (folder == TextFolder.INBOX) atMillis else 0L)
    put(Sms.READ, if (read) 1 else 0)
    put(Sms.SEEN, 1)
    if (sim != null) put(Sms.SUBSCRIPTION_ID, sim)
}

/** What may be written when a text is added or put back. */
fun HistoryRow.forInsert(): HistoryRow = buildMap {
    for ((column, value) in this@forInsert) {
        when {
            // Empty columns get their defaults. The id and the creator are Android's to fill in.
            value == null || column == BaseColumns._ID || column == Sms.CREATOR || column == ADDED -> Unit
            // Google Messages' link to its own copy, which it has deleted by now.
            column == Sms.SUBJECT && value.toString().startsWith("proto:") -> Unit
            // A messaging app might send what it finds waiting, so a text that was on its way comes back as not sent.
            column == Sms.TYPE && value.toString() in WAITING -> put(column, TextFolder.FAILED.code)
            else -> put(column, value)
        }
    }
}
