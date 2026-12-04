package com.macdonald.hushline.core

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseTest {
    private val harare = ZoneId.of("Africa/Harare")
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, harare).toInstant().toEpochMilli()

    @Test fun `each length ends when it says`() {
        val now = at(4, 22, 30)
        assertEquals(at(4, 23, 30), PauseLength.ONE_HOUR.endMillis(now, harare))
        assertEquals(at(5, 0), PauseLength.UNTIL_TOMORROW.endMillis(now, harare))
        assertEquals(Long.MAX_VALUE, PauseLength.UNTIL_RESUMED.endMillis(now, harare))
    }

    @Test fun `blocking starts again by itself when the pause ends`() {
        val end = PauseLength.ONE_HOUR.endMillis(at(4, 12), harare)
        val config = ScreeningConfig(listOf(PrefixRule("+213")), pausedUntilMillis = end)
        fun decide(now: Long) = CallDecider.decide("+213551234567", true, config, now)
        assertEquals(Decision.Allow(Decision.AllowReason.PAUSED), decide(end - 1))
        assertTrue(decide(end) is Decision.Block)
    }

    @Test fun `time left is rounded up`() {
        assertEquals("1 min", timeLeft(1))
        assertEquals("59 min", timeLeft(59 * 60_000L))
        assertEquals("1 h", timeLeft(3_600_000))
        assertEquals("1 h 5 min", timeLeft(3_600_000 + 4 * 60_000L + 1))
    }
}
