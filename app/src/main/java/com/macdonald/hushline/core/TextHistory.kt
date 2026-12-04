package com.macdonald.hushline.core

/** Where Android files a text. The codes are Android's own. */
enum class TextFolder(val code: Int, val label: String, val canBeChosen: Boolean) {
    INBOX(1, "Received", true),
    SENT(2, "Sent", true),
    DRAFT(3, "Draft", false),
    FAILED(5, "Not sent", true),

    // A messaging app may still send what it finds in these two, so nothing is ever put there.
    OUTBOX(4, "Sending", false),
    QUEUED(6, "Waiting to send", false),
    ;

    companion object {
        fun of(code: Int): TextFolder? = entries.find { it.code == code }
    }
}

/** One plain text (SMS) in the phone's own store. */
data class TextMessage(
    val id: Long,
    val threadId: Long,
    /** A number, or a name such as a bank's. Empty for some drafts. */
    val address: String,
    val body: String,
    val folder: TextFolder?,
    val atMillis: Long,
    val read: Boolean,
    /** Android's id for the SIM, or null when it is not known. */
    val sim: Int?,
)

data class TextFilter(
    val text: String = "",
    val folder: TextFolder? = null,
    val sim: Int? = null,
    val threadId: Long? = null,
    /** First moment included. */
    val fromMillis: Long? = null,
    /** First moment no longer included. */
    val untilMillis: Long? = null,
) {
    /** [nameOf] gives the name known for an address, if any. */
    fun apply(texts: List<TextMessage>, homeCode: String, nameOf: (String) -> String? = { null }): List<TextMessage> {
        val query = text.trim()
        val matchesSender = senderMatcher(query, homeCode)
        // A phone holds thousands of texts from a few senders.
        val senders = HashMap<String, Boolean>()
        // "+213" is about who sent it. Looking inside the texts too would make deleting by prefix dangerous.
        val inBody = !isCodeQuery(query, homeCode)
        return texts.filter { message ->
            (folder == null || message.folder == folder) &&
                (sim == null || message.sim == sim) &&
                (threadId == null || message.threadId == threadId) &&
                (fromMillis == null || message.atMillis >= fromMillis) &&
                (untilMillis == null || message.atMillis < untilMillis) &&
                (
                    query.isEmpty() ||
                        senders.getOrPut(message.address) { matchesSender(message.address, nameOf(message.address)) } ||
                        (inBody && message.body.contains(query, ignoreCase = true))
                    )
        }
    }
}

/** What the owner can set on a text. */
data class TextEdit(
    val address: String,
    val body: String,
    val folder: TextFolder?,
    val atMillis: Long,
    val read: Boolean,
    val sim: Int?,
) {
    fun isSameAs(message: TextMessage): Boolean =
        this == TextEdit(message.address, message.body, message.folder, message.atMillis, message.read, message.sim)

    companion object {
        /** A number without spaces and dashes, or a sender's name as it was typed. Null if there is nothing usable. */
        fun cleanAddress(text: String): String? =
            CallEdit.cleanNumber(text) ?: text.trim().takeIf { it.length in 1..40 && it.any(Char::isLetter) && '\n' !in it }
    }
}
