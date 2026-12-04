package com.macdonald.hushline.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AllowInputTest {
    private fun check(text: String, others: List<String> = emptyList()) = AllowInput.check(text, others)

    @Test fun `every spelling is saved in the form calls are compared in`() {
        assertEquals(AllowInput.Valid("+213551234567", "Algeria"), check("+213 55 123-4567"))
        assertEquals(AllowInput.Valid("+213551234567", "Algeria"), check("00213551234567"))
        assertEquals(AllowInput.Valid("+263771234567", "Zimbabwe"), check("077 123 4567"))
    }

    @Test fun `refuses entries that could never match a blocked call`() {
        assertEquals(AllowInput.Empty, check("  "))
        assertEquals(AllowInput.NotANumber, check("bank"))
        assertEquals(AllowInput.NeedsCode, check("213551234567"))
        assertEquals(AllowInput.TooShort, check("+213"))
        assertEquals(AllowInput.NotANumber, check("+2135512345678901"))
    }

    @Test fun `spots a duplicate however it is written`() {
        assertEquals(AllowInput.Duplicate("+263771234567"), check("0771234567", listOf("+263771234567")))
    }

    @Test fun `a saved entry lets its caller through a matching rule`() {
        val saved = (check("00213 551 234 567") as AllowInput.Valid).number
        val config = ScreeningConfig(listOf(PrefixRule("+213")), alwaysAllow = setOf(saved))
        val allowed = CallDecider.decide("+213551234567", true, config, 0)
        assertEquals(Decision.Allow(Decision.AllowReason.ALWAYS_ALLOWED), allowed)
        assertEquals(true, CallDecider.decide("+213551234568", true, config, 0) is Decision.Block)
    }
}
