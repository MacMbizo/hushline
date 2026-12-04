package com.macdonald.hushline.core

/** With [silence], a matching call is not cut off: it shows on screen without ringing. */
data class PrefixRule(
    val prefix: String,
    val label: String = "",
    val enabled: Boolean = true,
    val silence: Boolean = false,
)

data class ScreeningConfig(
    val rules: List<PrefixRule>,
    val alwaysAllow: Set<String> = emptySet(),
    val pausedUntilMillis: Long = 0,
    val blockForeign: Boolean = false,
    val homeCode: String = PhoneNumbers.DEFAULT_HOME_CODE,
    /** Whole calling codes that [blockForeign] lets through. A rule still beats them. */
    val trustedCodes: Set<String> = emptySet(),
)

sealed interface Decision {
    enum class AllowReason { OUTGOING, PAUSED, NO_NUMBER, ALWAYS_ALLOWED, NO_MATCH }

    data class Allow(val reason: AllowReason) : Decision

    /** [rule] is null when the "block all foreign numbers" switch was the reason. */
    data class Block(val number: String, val rule: PrefixRule?) : Decision {
        val silence: Boolean get() = rule?.silence == true
    }
}

object CallDecider {
    fun decide(rawNumber: String?, incoming: Boolean, config: ScreeningConfig, nowMillis: Long): Decision {
        if (!incoming) return Decision.Allow(Decision.AllowReason.OUTGOING)
        if (nowMillis < config.pausedUntilMillis) return Decision.Allow(Decision.AllowReason.PAUSED)

        fun normalize(value: String) = PhoneNumbers.normalize(value, config.homeCode)

        val number = rawNumber?.let(::normalize) ?: return Decision.Allow(Decision.AllowReason.NO_NUMBER)
        if (config.alwaysAllow.any { normalize(it) == number }) {
            return Decision.Allow(Decision.AllowReason.ALWAYS_ALLOWED)
        }

        // The longest match is the most specific one, so it is the one worth showing in the log.
        val rule = config.rules
            .filter { rule -> rule.enabled && normalize(rule.prefix)?.let { number.startsWith(it) } == true }
            .maxByOrNull { normalize(it.prefix)?.length ?: 0 }
        if (rule != null) return Decision.Block(number, rule)

        if (config.blockForeign && isForeign(number, config)) return Decision.Block(number, null)
        return Decision.Allow(Decision.AllowReason.NO_MATCH)
    }

    /** Compares whole calling codes, because +1 876 (Jamaica) is foreign to someone whose home is +1. */
    private fun isForeign(number: String, config: ScreeningConfig): Boolean {
        if (!number.startsWith("+")) return false
        return Countries.codeFor(number)?.let { it != config.homeCode && it !in config.trustedCodes }
            ?: !number.startsWith(config.homeCode)
    }
}
