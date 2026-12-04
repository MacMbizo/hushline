package com.macdonald.hushline.data

import com.macdonald.hushline.core.CallAccount
import com.macdonald.hushline.core.CallEdit
import com.macdonald.hushline.core.CallKind
import com.macdonald.hushline.core.HistoryCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRowTest {
    private val sim = CallAccount("com.android.phone/x", "1")
    private val before = HistoryCall(7, "+213551234567", "Old name", CallKind.BLOCKED, 1_000, 0, sim)
    private val same = CallEdit(before.number, before.kind, before.atMillis, before.durationSeconds, before.account)

    @Test fun `a saved row comes back with every column, empty ones too`() {
        val row: HistoryRow = mapOf(
            "_id" to 7L, "number" to "+213551234567", "date" to 1_796_000_000_000L, "name" to null,
            "maker_note" to "a \"quoted\" ñ", "ratio" to 0.5,
        )
        val back = historyRowOf(row.toJson())
        assertEquals(row.keys, back.keys)
        // JSON does not remember whether a whole number was an Int or a Long.
        for ((column, value) in row) {
            if (value is Long) assertEquals(value, (back[column] as Number).toLong())
            else if (value is Double) assertEquals(value, (back[column] as Number).toDouble(), 0.0)
            else assertEquals(value, back[column])
        }
    }

    @Test fun `an unchanged call writes nothing`() = assertTrue(same.changesTo(before).isEmpty())

    @Test fun `only what changed is written`() {
        assertEquals(mapOf("date" to 2_000L), same.copy(atMillis = 2_000).changesTo(before))
    }

    @Test fun `a new number forgets whose number it was`() {
        val changes = same.copy(number = "0771234567").changesTo(before)
        assertEquals("0771234567", changes["number"])
        assertTrue("name" in changes && changes["name"] == null)
        assertFalse("date" in changes)
    }

    @Test fun `a new type forgets that it was blocked`() {
        val changes = same.copy(kind = CallKind.INCOMING).changesTo(before)
        assertEquals(1, changes["type"])
        assertEquals(0, changes["block_reason"])
    }

    @Test fun `undo covers every column an edit can write`() {
        val everything = CallEdit("0", CallKind.OUTGOING, 5, 6, CallAccount("other", "2")).changesTo(before)
        assertTrue(EDITED_COLUMNS.containsAll(everything.keys))
    }

    @Test fun `an added call does not notify`() {
        val row = same.copy(kind = CallKind.MISSED).toNewRow()
        assertEquals(0, row["new"])
        assertEquals(1, row["is_read"])
    }
}
