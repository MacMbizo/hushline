package com.macdonald.hushline.core

/** Plain Kotlin only: no Android imports here, so everything can be unit tested. */
object PhoneNumbers {
    const val DEFAULT_HOME_CODE = "+263"

    private const val SEPARATORS = "-.()/"

    /**
     * Turns a number as the network sent it into one comparable form, or null if it is not a phone number.
     *
     * - `+213...` and `00213...` become `+213...`
     * - a single leading zero is a national number: `077...` becomes `+26377...`, `0213...` becomes `+263213...`
     * - anything else (`213...`, short codes) is left as bare digits and never treated as international
     */
    fun normalize(raw: String?, homeCode: String = DEFAULT_HOME_CODE): String? {
        if (raw == null) return null
        val body = raw.trim().removePrefix("tel:").substringBefore(';').substringBefore(',')
        val digits = StringBuilder()
        var plus = false
        for (c in body) {
            val digit = Character.digit(c, 10)
            when {
                digit >= 0 -> digits.append(digit)
                c == '+' && !plus && digits.isEmpty() -> plus = true
                c in SEPARATORS || c.isWhitespace() || Character.getType(c) == Character.FORMAT.toInt() -> Unit
                else -> return null
            }
        }
        val number = digits.toString()
        return when {
            number.isEmpty() -> null
            plus -> "+$number"
            number.startsWith("00") -> number.drop(2).takeIf { it.isNotEmpty() }?.let { "+$it" }
            number.startsWith("0") && number.length > 1 -> homeCode + number.drop(1)
            else -> number
        }
    }
}
