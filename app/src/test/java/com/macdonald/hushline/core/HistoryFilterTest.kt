package com.macdonald.hushline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryFilterTest {
    private val sim1 = CallAccount("com.android.phone/x", "1")
    private val sim2 = CallAccount("com.android.phone/x", "2")
    private fun call(id: Long, number: String, name: String? = null, kind: CallKind? = CallKind.INCOMING, at: Long = id, sim: CallAccount? = sim1) =
        HistoryCall(id, number, name, kind, at, 0, sim)

    private val calls = listOf(
        call(1, "+213551234567", kind = CallKind.BLOCKED),
        call(2, "00213661234567", kind = CallKind.MISSED),
        call(3, "0771234567", name = "Tendai", sim = sim2),
        call(4, "+263771234567", kind = CallKind.OUTGOING),
        call(5, ""),
        call(6, "0213123456", kind = null),
    )

    private fun ids(filter: HistoryFilter) = filter.apply(calls, "+263").map { it.id }
    private fun find(text: String) = ids(HistoryFilter(text))

    @Test fun `no filter shows everything`() = assertEquals(listOf(1L, 2, 3, 4, 5, 6), ids(HistoryFilter()))

    @Test fun `a code finds numbers that start with it however they were written`() {
        assertEquals(listOf(1L, 2), find("+213"))
        assertEquals(listOf(1L, 2), find("00213"))
        assertEquals(listOf(3L, 4, 6), find("+263"))
    }

    @Test fun `digits are found anywhere and local numbers in both spellings`() {
        assertEquals(listOf(1L, 2, 3, 4), find("1234567"))
        assertEquals(listOf(3L, 4), find("077 123 4567"))
    }

    @Test fun `words are looked for in the name`() {
        assertEquals(listOf(3L), find("tend"))
        assertEquals(emptyList<Long>(), find("nobody"))
    }

    @Test fun `type, SIM and dates combine`() {
        assertEquals(listOf(1L), ids(HistoryFilter("+213", kind = CallKind.BLOCKED)))
        assertEquals(listOf(3L), ids(HistoryFilter(account = sim2)))
        assertEquals(listOf(2L, 3), ids(HistoryFilter(fromMillis = 2, untilMillis = 4)))
    }

    @Test fun `numbers are cleaned but not changed`() {
        assertEquals("0771234567", CallEdit.cleanNumber(" 077 123-4567 "))
        assertEquals("+213551234567", CallEdit.cleanNumber("+213 (55) 123.4567"))
        assertEquals("*123#", CallEdit.cleanNumber("*123#"))
        for (bad in listOf("", " ", "+", "bank", "12+3")) assertNull(bad, CallEdit.cleanNumber(bad))
    }

    @Test fun `durations read naturally`() {
        assertEquals("0 s", durationLabel(0))
        assertEquals("59 s", durationLabel(59))
        assertEquals("2 min", durationLabel(120))
        assertEquals("1 h 1 s", durationLabel(3601))
    }
}
