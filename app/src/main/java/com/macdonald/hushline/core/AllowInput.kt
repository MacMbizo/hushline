package com.macdonald.hushline.core

/** Checks what someone typed as a number to always allow, so that a saved entry really matches its caller. */
sealed interface AllowInput {
    data object Empty : AllowInput
    data object NotANumber : AllowInput

    /** Bare digits such as `213551234567`. Rules only ever block `+` numbers, so this entry would do nothing. */
    data object NeedsCode : AllowInput
    data object TooShort : AllowInput
    data class Duplicate(val number: String) : AllowInput
    data class Valid(val number: String, val country: String?) : AllowInput

    companion object {
        private val DIGITS = 7..15

        fun check(
            text: String,
            otherNumbers: Collection<String>,
            homeCode: String = PhoneNumbers.DEFAULT_HOME_CODE,
        ): AllowInput {
            if (text.isBlank()) return Empty
            val number = PhoneNumbers.normalize(text, homeCode) ?: return NotANumber
            if (!number.startsWith("+")) return NeedsCode
            val digits = number.length - 1
            if (digits < DIGITS.first) return TooShort
            if (digits > DIGITS.last) return NotANumber
            if (number in otherNumbers) return Duplicate(number)
            return Valid(number, Countries.nameFor(number))
        }
    }
}
