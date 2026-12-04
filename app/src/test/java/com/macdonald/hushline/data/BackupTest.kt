package com.macdonald.hushline.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val rules = listOf(
        RuleEntity(prefix = "+213", label = "Wangiri \"scam\" ñ", enabled = true),
        RuleEntity(prefix = "+21655", label = "", enabled = false, silence = true),
    )
    private val allowed = listOf(AllowedNumberEntity(number = "+213551234567", label = "Bank"))
    private val settings = AppSettings(
        blockForeign = true,
        homeCode = "+27",
        notifyBlocked = true,
        trustedCodes = setOf("+263", "+44"),
        keepDays = 90,
    )

    private fun file(rules: String = "[]", allow: String = "[]", home: String = "+263", version: Int = 1) =
        """{"app":"hushline","version":$version,"rules":$rules,"alwaysAllow":$allow,"settings":{"homeCode":"$home"}}"""

    @Test fun `comes back exactly as it was saved`() {
        val back = Backup.parse(Backup.of(rules, allowed, settings).toJson())
        assertEquals(rules, back.rules)
        assertEquals(allowed, back.allowed)
        assertEquals(settings, back.settings.toAppSettings())
        assertEquals(0, back.skipped)
    }

    @Test fun `a pause is never saved`() {
        val back = Backup.parse(Backup.of(rules, allowed, settings.copy(pausedUntilMillis = Long.MAX_VALUE)).toJson())
        assertEquals(0L, back.settings.toAppSettings().pausedUntilMillis)
    }

    @Test fun `leaves out entries the editors would refuse`() {
        val back = Backup.parse(
            file(
                rules = """[{"prefix":"+2"},{"prefix":""},{"prefix":"+213"},{"prefix":"00213"}]""",
                allow = """[{"number":"bank"},{"number":"0771234567"}]""",
            ),
        )
        assertEquals(listOf("+213"), back.rules.map { it.prefix })
        assertEquals(listOf("+263771234567"), back.allowed.map { it.number })
        assertEquals(4, back.skipped)
        assertNull(back.settings.toAppSettings().keepDays)
    }

    @Test fun `refuses files that are not a usable backup`() {
        val bad = listOf(
            "", "hello", "[]", "{}", """{"app":"other","version":1}""",
            file(home = "+2"), file(version = 2), file().dropLast(9),
        )
        for (text in bad) assertThrows(text, BackupException::class.java) { Backup.parse(text) }
    }

    @Test fun `keeps blocked calls for the chosen number of days`() {
        val day = 86_400_000L
        assertNull(AppSettings().oldestKept(100 * day))
        assertEquals(70 * day, AppSettings(keepDays = 30).oldestKept(100 * day))
    }
}
