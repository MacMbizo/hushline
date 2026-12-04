package com.macdonald.hushline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberTestTest {
    private val algeria = PrefixRule("+213", "Wangiri")
    private val config = ScreeningConfig(listOf(algeria), alwaysAllow = setOf("+213550000000"))
    private fun run(text: String, config: ScreeningConfig = this.config) = NumberTest.run(text, config)

    @Test fun `names the rule that blocks`() {
        assertEquals(NumberTest.Blocked("+213551234567", algeria), run("00213 55 123 4567"))
        assertEquals(NumberTest.Blocked("+447700900123", null), run("+447700900123", config.copy(blockForeign = true)))
    }

    @Test fun `says why a number gets through`() {
        assertEquals(NumberTest.Allowed("+213550000000", alwaysAllowed = true, looksUnfinished = false), run("+213550000000"))
        assertEquals(NumberTest.Allowed("+263771234567", alwaysAllowed = false, looksUnfinished = false), run("0771234567"))
        assertEquals(NumberTest.Allowed("999", alwaysAllowed = false, looksUnfinished = false), run("999"))
    }

    @Test fun `points out a missing plus`() {
        assertEquals(NumberTest.Allowed("213551234567", alwaysAllowed = false, looksUnfinished = true), run("213551234567"))
    }

    @Test fun `still checks the rules during a pause`() {
        assertTrue(run("+213551234567", config.copy(pausedUntilMillis = Long.MAX_VALUE)) is NumberTest.Blocked)
    }

    @Test fun `empty and nonsense input`() {
        assertEquals(NumberTest.Empty, run(" "))
        assertEquals(NumberTest.NotANumber, run("hello"))
    }
}
