package com.macdonald.hushline.core

/** The kinds of call Android keeps in the phone's history. The codes are Android's own. */
enum class CallKind(val code: Int, val label: String, val canHaveDuration: Boolean) {
    INCOMING(1, "Incoming", true),
    OUTGOING(2, "Outgoing", true),
    MISSED(3, "Missed", false),
    REJECTED(5, "Rejected", false),
    BLOCKED(6, "Blocked", false),
    ELSEWHERE(7, "Answered elsewhere", true),
    ;

    companion object {
        fun of(code: Int): CallKind? = entries.find { it.code == code }
    }
}

/** The SIM or calling app a call went through. */
data class CallAccount(val component: String, val id: String)

/** One entry in the phone's own call history. */
data class HistoryCall(
    val id: Long,
    /** Empty when the caller hid the number. */
    val number: String,
    val name: String?,
    /** Null for a kind only this phone's maker knows. */
    val kind: CallKind?,
    val atMillis: Long,
    val durationSeconds: Long,
    val account: CallAccount?,
)

data class HistoryFilter(
    val text: String = "",
    val kind: CallKind? = null,
    val account: CallAccount? = null,
    /** First moment included. */
    val fromMillis: Long? = null,
    /** First moment no longer included. */
    val untilMillis: Long? = null,
) {
    fun apply(calls: List<HistoryCall>, homeCode: String): List<HistoryCall> {
        val matches = senderMatcher(text.trim(), homeCode)
        return calls.filter { call ->
            (kind == null || call.kind == kind) &&
                (account == null || call.account == account) &&
                (fromMillis == null || call.atMillis >= fromMillis) &&
                (untilMillis == null || call.atMillis < untilMillis) &&
                matches(call.number, call.name)
        }
    }
}

/** True for `+213` and `00213`, which are about where a number starts. */
fun isCodeQuery(query: String, homeCode: String): Boolean =
    (query.startsWith("+") || query.startsWith("00")) && PhoneNumbers.normalize(query, homeCode) != null

/**
 * Compares a number and the name known for it. `+213` and `00213` find numbers that start that way, however the network
 * wrote them. Other digits are found anywhere in the number, and anything else is looked for in the name.
 */
fun senderMatcher(query: String, homeCode: String): (number: String, name: String?) -> Boolean {
    if (query.isEmpty()) return { _, _ -> true }
    val number = PhoneNumbers.normalize(query, homeCode)
        // A text can come from a name instead of a number.
        ?: return { sender, name ->
            name?.contains(query, ignoreCase = true) == true || sender.contains(query, ignoreCase = true)
        }
    if (isCodeQuery(query, homeCode)) {
        return { sender, _ -> PhoneNumbers.normalize(sender, homeCode)?.startsWith(number) == true }
    }
    val digits = query.filter(Char::isDigit)
    return { sender, name ->
        sender.filter(Char::isDigit).contains(digits) ||
            (number.startsWith("+") && PhoneNumbers.normalize(sender, homeCode)?.startsWith(number) == true) ||
            name?.contains(query, ignoreCase = true) == true
    }
}

/** What the owner can set on a call. */
data class CallEdit(
    val number: String,
    val kind: CallKind?,
    val atMillis: Long,
    val durationSeconds: Long,
    val account: CallAccount?,
) {
    companion object {
        /** The number as it will be stored, without spaces and dashes, or null if it cannot be dialled. */
        fun cleanNumber(text: String): String? {
            val number = text.filterNot { it.isWhitespace() || it in "-.()/" }
            return number.takeIf { Regex("""\+?[0-9*#]{1,30}""").matches(it) }
        }
    }
}

/** "1 h 2 min 5 s" */
fun durationLabel(seconds: Long): String {
    val parts = listOf(seconds / 3600 to "h", seconds / 60 % 60 to "min", seconds % 60 to "s").filter { it.first > 0 }
    return if (parts.isEmpty()) "0 s" else parts.joinToString(" ") { "${it.first} ${it.second}" }
}
