package com.macdonald.hushline.data

import android.content.ContentValues
import android.database.Cursor
import android.provider.CallLog.Calls
import com.macdonald.hushline.core.CallEdit
import com.macdonald.hushline.core.HistoryCall
import org.json.JSONObject

/** Every column of one call or text, including ones only the phone's maker knows, so it can be put back as it was. */
typealias HistoryRow = Map<String, Any?>

fun HistoryRow.toJson(): String =
    JSONObject().also { json -> forEach { (column, value) -> json.put(column, value ?: JSONObject.NULL) } }.toString()

fun historyRowOf(json: String): HistoryRow {
    val saved = JSONObject(json)
    return saved.keys().asSequence().associateWith { column -> saved.get(column).takeIf { it != JSONObject.NULL } }
}

/** What Android and the Phone app remember about whose number it is. Wrong as soon as the number changes. */
private val ABOUT_THE_NUMBER: HistoryRow = mapOf(
    Calls.CACHED_NAME to null,
    Calls.CACHED_NUMBER_TYPE to null,
    Calls.CACHED_NUMBER_LABEL to null,
    Calls.CACHED_MATCHED_NUMBER to null,
    Calls.CACHED_NORMALIZED_NUMBER to null,
    Calls.CACHED_FORMATTED_NUMBER to null,
    Calls.CACHED_LOOKUP_URI to null,
    Calls.CACHED_PHOTO_ID to 0,
    Calls.CACHED_PHOTO_URI to null,
    Calls.GEOCODED_LOCATION to null,
    Calls.NUMBER_PRESENTATION to Calls.PRESENTATION_ALLOWED,
)

private val ABOUT_BLOCKING: HistoryRow = mapOf(
    Calls.BLOCK_REASON to Calls.BLOCK_REASON_NOT_BLOCKED,
    Calls.CALL_SCREENING_APP_NAME to null,
    Calls.CALL_SCREENING_COMPONENT_NAME to null,
)

/** Every column an edit may write, so undoing one puts back all of them. */
val EDITED_COLUMNS: Set<String> = ABOUT_THE_NUMBER.keys + ABOUT_BLOCKING.keys + setOf(
    Calls.NUMBER, Calls.TYPE, Calls.DATE, Calls.DURATION, Calls.PHONE_ACCOUNT_COMPONENT_NAME, Calls.PHONE_ACCOUNT_ID,
)

/** Only the columns that differ from [before], so the maker's own columns are left alone. */
fun CallEdit.changesTo(before: HistoryCall): HistoryRow = buildMap {
    if (number != before.number) {
        put(Calls.NUMBER, number)
        putAll(ABOUT_THE_NUMBER)
    }
    if (kind != null && kind != before.kind) {
        put(Calls.TYPE, kind.code)
        putAll(ABOUT_BLOCKING)
    }
    if (atMillis != before.atMillis) put(Calls.DATE, atMillis)
    if (durationSeconds != before.durationSeconds) put(Calls.DURATION, durationSeconds)
    if (account != null && account != before.account) {
        put(Calls.PHONE_ACCOUNT_COMPONENT_NAME, account.component)
        put(Calls.PHONE_ACCOUNT_ID, account.id)
    }
}

/** A complete new entry. It is marked as seen, so adding a missed call does not set off a notification. */
fun CallEdit.toNewRow(): HistoryRow = buildMap {
    put(Calls.NUMBER, number)
    put(Calls.NUMBER_PRESENTATION, Calls.PRESENTATION_ALLOWED)
    put(Calls.TYPE, requireNotNull(kind).code)
    put(Calls.DATE, atMillis)
    put(Calls.DURATION, durationSeconds)
    put(Calls.NEW, 0)
    put(Calls.IS_READ, 1)
    if (account != null) {
        put(Calls.PHONE_ACCOUNT_COMPONENT_NAME, account.component)
        put(Calls.PHONE_ACCOUNT_ID, account.id)
    }
}

fun Cursor.toRow(): HistoryRow = (0 until columnCount).associate { i ->
    getColumnName(i) to when (getType(i)) {
        Cursor.FIELD_TYPE_INTEGER -> getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
        Cursor.FIELD_TYPE_STRING -> getString(i)
        else -> null
    }
}

fun HistoryRow.toContentValues() = ContentValues().also { target ->
    forEach { (column, value) ->
        when (value) {
            null -> target.putNull(column)
            is Number -> if (value is Double) target.put(column, value) else target.put(column, value.toLong())
            else -> target.put(column, value.toString())
        }
    }
}
