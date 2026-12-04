package com.macdonald.hushline.core

import java.time.Instant
import java.time.ZoneId

enum class PauseLength {
    ONE_HOUR, UNTIL_TOMORROW, UNTIL_RESUMED;

    /** When a pause that starts at [nowMillis] ends. "Tomorrow" starts at midnight on the phone's clock. */
    fun endMillis(nowMillis: Long, zone: ZoneId): Long = when (this) {
        ONE_HOUR -> nowMillis + 3_600_000
        UNTIL_TOMORROW ->
            Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        UNTIL_RESUMED -> Long.MAX_VALUE
    }
}

/** "1 h 5 min", rounded up so that it never says 0 while a pause is still running. */
fun timeLeft(millis: Long): String {
    val minutes = (millis.coerceAtLeast(0) + 59_999) / 60_000
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes min"
        minutes % 60 == 0L -> "$hours h"
        else -> "$hours h ${minutes % 60} min"
    }
}
