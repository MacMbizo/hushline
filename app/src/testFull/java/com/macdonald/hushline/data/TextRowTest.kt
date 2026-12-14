package com.macdonald.hushline.data

import com.macdonald.hushline.core.TextEdit
import com.macdonald.hushline.core.TextFilter
import com.macdonald.hushline.core.TextFolder
import com.macdonald.hushline.core.TextMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRowTest {
    private val before = TextMessage(7, 3, "+213551234567", "You won", TextFolder.INBOX, 1_000, false, 1)
    private val same = TextEdit(before.address, before.body, before.folder, before.atMillis, before.read, before.sim)
    private val old: HistoryRow = mapOf(
        "_id" to 7L, "thread_id" to 3L, "address" to before.address, "body" to before.body, "type" to 1L, "date" to 1_000L,
        "date_sent" to 900L, "read" to 0L, "sub_id" to 1L, "creator" to "messages", "subject" to "proto:abc",
        "maker_column" to "kept", "person" to null,
    )

    @Test fun `an unchanged text is recognised`() {
        assertTrue(same.isSameAs(before))
        assertFalse(same.copy(body = "You lost").isSameAs(before))
    }

    @Test fun `an edit keeps everything else, also the maker's columns`() {
        val row = same.copy(body = "Hello").appliedTo(old, before)
        assertEquals("Hello", row["body"])
        assertEquals(old - "body" - "read" - "type" - "sub_id", row - "body" - "read" - "type" - "sub_id")
    }

    @Test fun `another sender means another conversation`() {
        val row = same.copy(address = "0771234567").appliedTo(old, before)
        assertNull(row["thread_id"])
        assertEquals("0771234567", row["address"])
    }

    @Test fun `a new time also moves the time it was sent`() {
        assertEquals(5_000L, same.copy(atMillis = 5_000).appliedTo(old, before)["date_sent"])
        assertEquals(0L, same.copy(atMillis = 5_000).appliedTo(old + ("date_sent" to 0L), before)["date_sent"])
    }

    @Test fun `ids, creators, empty columns and Google's link are not written`() {
        assertEquals(old.keys - setOf("_id", "creator", "subject", "person"), old.forInsert().keys)
        assertEquals("Holiday", (old + ("subject" to "Holiday")).forInsert()["subject"])
    }

    @Test fun `nothing is ever put where it could be sent`() {
        for (waiting in listOf<Any>(4L, 6L, 4, 6)) assertEquals(5, (old + ("type" to waiting)).forInsert()["type"])
        assertEquals(1L, old.forInsert()["type"])
        assertTrue(TextFolder.entries.filter { it.canBeChosen }.none { it.code in setOf(4, 6) })
    }

    @Test fun `a text is recognised by time, sender and words, also after saving`() {
        val added = historyRowOf(old.asAdded().toJson())
        assertTrue(added.isAdded())
        assertFalse(old.isAdded())
        assertTrue(old.isSameTextAs(added))
        assertFalse(old.isSameTextAs(added + ("body" to "Other")))
        assertFalse(old.isSameTextAs(added + ("date" to 1_001L)))
        assertFalse("hushline_added" in added.forInsert())
    }

    @Test fun `an added text does not notify`() = assertEquals(1, same.toNewRow()["seen"])

    @Test fun `senders can be numbers or names`() {
        assertEquals("0771234567", TextEdit.cleanAddress("077 123 4567"))
        assertEquals("EcoCash", TextEdit.cleanAddress(" EcoCash "))
        for (bad in listOf("", "  ", "+", "a\nb")) assertNull(bad, TextEdit.cleanAddress(bad))
    }

    @Test fun `a code is only looked for in the sender, words also in the text`() {
        val texts = listOf(
            before,
            before.copy(id = 8, address = "EcoCash", body = "Call +213551234567 now", threadId = 4),
            before.copy(id = 9, address = "0771234567", body = "lunch?", threadId = 5, folder = TextFolder.SENT),
        )
        fun find(filter: TextFilter) = filter.apply(texts, "+263") { if (it == "0771234567") "Tendai" else null }.map { it.id }
        assertEquals(listOf(7L), find(TextFilter("+213")))
        assertEquals(listOf(7L, 8), find(TextFilter("5512")))
        assertEquals(listOf(8L), find(TextFilter("ecoc")))
        assertEquals(listOf(9L), find(TextFilter("LUNCH")))
        assertEquals(listOf(9L), find(TextFilter("tendai")))
        assertEquals(listOf(9L), find(TextFilter("+263")))
        assertEquals(listOf(8L), find(TextFilter(threadId = 4)))
        assertEquals(listOf(9L), find(TextFilter(folder = TextFolder.SENT)))
    }
}
