package com.macdonald.hushline.core

/** Checks what someone typed as a prefix, so that a saved rule always does what it looks like it does. */
sealed interface RuleInput {
    data object Empty : RuleInput
    data object NotANumber : RuleInput
    data class UnknownCode(val prefix: String) : RuleInput
    data class Duplicate(val prefix: String) : RuleInput
    data class Valid(val prefix: String, val country: String, val blocksHome: Boolean) : RuleInput

    companion object {
        /** The longest number the international standard allows. */
        private const val MAX_DIGITS = 15

        fun check(
            text: String,
            otherPrefixes: Collection<String>,
            homeCode: String = PhoneNumbers.DEFAULT_HOME_CODE,
        ): RuleInput {
            if (text.isBlank()) return Empty
            val number = PhoneNumbers.normalize(text, homeCode) ?: return NotANumber
            // In a rule, unlike in a call, bare digits can only sensibly mean a country code.
            val prefix = if (number.startsWith("+")) number else "+$number"
            if (prefix.length - 1 > MAX_DIGITS) return NotANumber
            // Without this, a half-typed "+2" would block most of Africa.
            val country = Countries.nameFor(prefix) ?: return UnknownCode(prefix)
            if (prefix in otherPrefixes) return Duplicate(prefix)
            return Valid(prefix, country, blocksHome = homeCode.startsWith(prefix))
        }
    }
}
