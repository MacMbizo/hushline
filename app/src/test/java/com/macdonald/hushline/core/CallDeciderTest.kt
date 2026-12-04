package com.macdonald.hushline.core

import com.macdonald.hushline.core.Decision.AllowReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallDeciderTest {
    private val algeria = PrefixRule("+213", "Algeria")
    private val config = ScreeningConfig(rules = listOf(algeria))
    private val now = 1_000_000L

    private fun decide(raw: String?, config: ScreeningConfig = this.config, incoming: Boolean = true) =
        CallDecider.decide(raw, incoming, config, now)

    private fun assertBlocked(raw: String, config: ScreeningConfig = this.config) =
        assertTrue("$raw should be blocked", decide(raw, config) is Decision.Block)

    private fun assertAllowed(reason: AllowReason, raw: String?, config: ScreeningConfig = this.config) =
        assertEquals("$raw", Decision.Allow(reason), decide(raw, config))

    @Test fun `normalizes every international spelling to one form`() {
        val spellings = listOf(
            "+213551234567", "00213551234567", "+213 55-123 (4567)", "tel:+213.551.234.567", "+213551234567;ext=1",
        )
        for (raw in spellings) assertEquals(raw, "+213551234567", PhoneNumbers.normalize(raw))
    }

    @Test fun `national numbers take the home code`() {
        assertEquals("+263771234567", PhoneNumbers.normalize("077 123 4567"))
        assertEquals("+263213123456", PhoneNumbers.normalize("0213123456"))
        assertEquals("+27821234567", PhoneNumbers.normalize("0821234567", homeCode = "+27"))
    }

    @Test fun `bare digits stay bare`() {
        assertEquals("213551234567", PhoneNumbers.normalize("213551234567"))
        assertEquals("999", PhoneNumbers.normalize("999"))
    }

    @Test fun `things that are not numbers are null`() {
        for (raw in listOf(null, "", "  ", "+", "00", "Unknown", "user@example.com")) {
            assertNull("$raw", PhoneNumbers.normalize(raw))
        }
    }

    @Test fun `blocks the prefix however it is written`() {
        assertBlocked("+213551234567")
        assertBlocked("00213551234567")
        assertBlocked("+213 55 123-4567")
        assertBlocked("+213551234567", ScreeningConfig(listOf(PrefixRule("00213"))))
    }

    @Test fun `does not mistake local numbers for the blocked country`() {
        assertAllowed(AllowReason.NO_MATCH, "0213123456")
        assertAllowed(AllowReason.NO_MATCH, "213551234567")
        assertAllowed(AllowReason.NO_MATCH, "+263771234567")
        assertAllowed(AllowReason.NO_MATCH, "+21255123456")
    }

    @Test fun `a home rule matches national format too`() {
        val home = ScreeningConfig(listOf(PrefixRule("+263771234567")))
        assertBlocked("0771234567", home)
        assertBlocked("+263771234567", home)
    }

    @Test fun `hidden numbers and outgoing calls are allowed`() {
        assertAllowed(AllowReason.NO_NUMBER, null)
        assertAllowed(AllowReason.NO_NUMBER, "")
        assertEquals(Decision.Allow(AllowReason.OUTGOING), decide("+213551234567", incoming = false))
    }

    @Test fun `always allow beats a rule in any spelling`() {
        val allowed = config.copy(alwaysAllow = setOf("00213 551 234 567"))
        assertAllowed(AllowReason.ALWAYS_ALLOWED, "+213551234567", allowed)
        assertBlocked("+213551234568", allowed)
    }

    @Test fun `pause allows calls until it ends`() {
        assertAllowed(AllowReason.PAUSED, "+213551234567", config.copy(pausedUntilMillis = now + 1))
        assertBlocked("+213551234567", config.copy(pausedUntilMillis = now))
    }

    @Test fun `longer prefixes only block their own range and are the ones reported`() {
        val mobile = PrefixRule("+21355")
        assertAllowed(AllowReason.NO_MATCH, "+213661234567", ScreeningConfig(listOf(mobile)))
        val decision = decide("+213551234567", ScreeningConfig(listOf(algeria, mobile)))
        assertEquals(Decision.Block("+213551234567", mobile), decision)
    }

    @Test fun `switched off and unusable rules block nothing`() {
        val rules = listOf(algeria.copy(enabled = false), PrefixRule(""), PrefixRule("+"))
        assertAllowed(AllowReason.NO_MATCH, "+213551234567", ScreeningConfig(rules))
    }

    @Test fun `foreign compares whole calling codes`() {
        val us = ScreeningConfig(emptyList(), blockForeign = true, homeCode = "+1")
        assertBlocked("+18765551234", us)
        assertAllowed(AllowReason.NO_MATCH, "+12125551234", us)
        val southAfrica = us.copy(homeCode = "+27")
        assertAllowed(AllowReason.NO_MATCH, "0821234567", southAfrica)
        assertBlocked("+263771234567", southAfrica)
    }

    @Test fun `trusted countries pass the foreign switch but not a rule`() {
        val config = ScreeningConfig(listOf(PrefixRule("+2782")), blockForeign = true, trustedCodes = setOf("+27", "+1"))
        assertAllowed(AllowReason.NO_MATCH, "+27111234567", config)
        assertBlocked("+27821234567", config)
        assertBlocked("+447700900123", config)
        assertBlocked("+18765551234", config)
    }

    @Test fun `the most specific rule decides between reject and silence`() {
        val config = ScreeningConfig(listOf(PrefixRule("+213"), PrefixRule("+21355", silence = true)))
        assertTrue((decide("+213551234567", config) as Decision.Block).silence)
        assertTrue(!(decide("+213661234567", config) as Decision.Block).silence)
    }

    @Test fun `always allow beats the foreign switch`() {
        val config = ScreeningConfig(emptyList(), setOf("+447700900123"), blockForeign = true)
        assertAllowed(AllowReason.ALWAYS_ALLOWED, "+447700900123", config)
    }

    @Test fun `foreign switch spares home numbers in every format`() {
        val foreign = ScreeningConfig(emptyList(), blockForeign = true)
        assertEquals(Decision.Block("+447700900123", null), decide("+447700900123", foreign))
        for (raw in listOf("+263771234567", "00263771234567", "0771234567", "999")) {
            assertAllowed(AllowReason.NO_MATCH, raw, foreign)
        }
    }
}
