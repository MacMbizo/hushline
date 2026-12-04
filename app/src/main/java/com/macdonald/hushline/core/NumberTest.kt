package com.macdonald.hushline.core

/** What would happen if [number] called, for the "Test a number" screen. Pause is left out, so rules can be checked during one. */
sealed interface NumberTest {
    data object Empty : NumberTest
    data object NotANumber : NumberTest

    /** [looksUnfinished] is true for long bare digits such as `213551234567`, which are never treated as international. */
    data class Allowed(val number: String, val alwaysAllowed: Boolean, val looksUnfinished: Boolean) : NumberTest

    /** [rule] is null when the foreign-numbers switch is the reason. */
    data class Blocked(val number: String, val rule: PrefixRule?) : NumberTest

    companion object {
        private const val LONGEST_SHORT_CODE = 6

        fun run(text: String, config: ScreeningConfig): NumberTest {
            if (text.isBlank()) return Empty
            val number = PhoneNumbers.normalize(text, config.homeCode) ?: return NotANumber
            return when (val decision = CallDecider.decide(text, true, config.copy(pausedUntilMillis = 0), 0)) {
                is Decision.Block -> Blocked(decision.number, decision.rule)
                is Decision.Allow -> Allowed(
                    number,
                    alwaysAllowed = decision.reason == Decision.AllowReason.ALWAYS_ALLOWED,
                    looksUnfinished = !number.startsWith("+") && number.length > LONGEST_SHORT_CODE,
                )
            }
        }
    }
}
