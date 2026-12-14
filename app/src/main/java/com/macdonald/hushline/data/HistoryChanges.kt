package com.macdonald.hushline.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONObject

/** Every column of one call or text, including ones only the phone's maker knows, so it can be put back as it was. */
typealias HistoryRow = Map<String, Any?>

fun HistoryRow.toJson(): String =
    JSONObject().also { json -> forEach { (column, value) -> json.put(column, value ?: JSONObject.NULL) } }.toString()

fun historyRowOf(json: String): HistoryRow {
    val saved = JSONObject(json)
    return saved.keys().asSequence().associateWith { column -> saved.get(column).takeIf { it != JSONObject.NULL } }
}

enum class ChangeKind { ADD, EDIT, DELETE }

/** Calls and texts each have their own undo list. */
enum class ChangeSource { CALLS, TEXTS }

/** One change Hushline made to the phone's call history or texts, newest undone first. */
@Entity(tableName = "history_changes")
data class HistoryChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ChangeKind,
    val atMillis: Long,
    val count: Int,
    @ColumnInfo(defaultValue = "CALLS") val source: ChangeSource = ChangeSource.CALLS,
)

/** A call or text as it was before the change. How one that did not exist yet is written is up to its store. */
@Entity(tableName = "history_changed_rows", indices = [Index("changeId"), Index("rowId")])
data class HistoryChangedRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val changeId: Long,
    /** The id in the phone's own store. Negative for a text that Hushline has deleted from it. */
    val rowId: Long,
    val json: String,
)
