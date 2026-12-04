package com.macdonald.hushline.core

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RuleInputTest {
    private val original = Locale.getDefault()

    @Before fun useEnglish() = Locale.setDefault(Locale.UK)

    @After fun restoreLocale() = Locale.setDefault(original)

    private fun check(text: String, others: List<String> = emptyList()) = RuleInput.check(text, others)

    @Test fun `every way of typing a country code gives the same rule`() {
        for (text in listOf("+213", "00213", "213", " +2 13 ")) {
            assertEquals(text, RuleInput.Valid("+213", "Algeria", blocksHome = false), check(text))
        }
    }

    @Test fun `accepted input really blocks a matching call`() {
        val rule = check("213") as RuleInput.Valid
        val config = ScreeningConfig(listOf(PrefixRule(rule.prefix)))
        assertTrue(CallDecider.decide("+213551234567", true, config, 0) is Decision.Block)
    }

    @Test fun `longer prefixes and local numbers are accepted`() {
        assertEquals(RuleInput.Valid("+21355", "Algeria", false), check("+21355"))
        assertEquals(RuleInput.Valid("+263771234567", "Zimbabwe", false), check("077 123 4567"))
    }

    @Test fun `unfinished or made up codes are refused`() {
        assertEquals(RuleInput.UnknownCode("+2"), check("+2"))
        assertEquals(RuleInput.UnknownCode("+21"), check("+21"))
        assertEquals(RuleInput.UnknownCode("+999"), check("999"))
        assertEquals(RuleInput.UnknownCode("+0"), check("0"))
    }

    @Test fun `empty, wordy and overlong input is refused`() {
        assertEquals(RuleInput.Empty, check("  "))
        assertEquals(RuleInput.NotANumber, check("Algeria"))
        assertEquals(RuleInput.NotANumber, check("+"))
        assertEquals(RuleInput.NotANumber, check("+2135512345678901"))
    }

    @Test fun `duplicates are caught in any spelling`() {
        assertEquals(RuleInput.Duplicate("+213"), check("00213", listOf("+213")))
    }

    @Test fun `blocking the whole home country is flagged`() {
        assertTrue((check("+263") as RuleInput.Valid).blocksHome)
        assertEquals(false, (check("+26377") as RuleInput.Valid).blocksHome)
    }

    @Test fun `finds the country with the longest matching code`() {
        assertEquals("Bahamas", Countries.nameFor("+12421234567"))
        assertEquals("United States / Canada", Countries.nameFor("+12125550100"))
        assertEquals("United Kingdom", Countries.nameFor("+447700900123"))
        assertNull(Countries.nameFor("0771234567"))
        assertNull(Countries.nameFor("999"))
    }

    @Test fun `every country has a name and a usable code`() {
        for (country in Countries.all) {
            assertTrue("$country", country.name.length > 2)
            assertTrue("$country", check(country.code) is RuleInput.Valid)
        }
    }

    @Test fun `search works by name and by code`() {
        assertEquals(listOf("+213"), Countries.search("alger").map { it.code })
        assertEquals(listOf("+213"), Countries.search("00213").map { it.code })
        assertTrue(Countries.search("21").map { it.code }.containsAll(listOf("+211", "+212", "+213", "+216", "+218")))
        assertEquals(Countries.all, Countries.search(" "))
    }
}
