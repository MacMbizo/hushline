package com.macdonald.hushline.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ChangeKind { ADD, EDIT, DELETE }

/** One change Hushline made to the phone's call history, newest undone first. */
@Entity(tableName = "history_changes")
data class HistoryChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ChangeKind,
    val atMillis: Long,
    val count: Int,
)

/** A call as it was before the change. [json] is an empty object for a call that did not exist yet. */
@Entity(tableName = "history_changed_rows", indices = [Index("changeId"), Index("rowId")])
data class HistoryChangedRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val changeId: Long,
    /** The id in the phone's call history. */
    val rowId: Long,
    val json: String,
)
