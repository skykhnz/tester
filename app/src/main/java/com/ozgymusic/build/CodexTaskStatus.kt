package com.ozgymusic.build

import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal val codexTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")

internal fun codexTaskStatus(state: String, next: String, pcTime: String, lastRun: String, result: Long): String = when {
    state == "Running" -> "Command running · resume unverified"
    state == "Disabled" -> "Disabled"
    next.isNotBlank() && (pcTime.isBlank() || next > pcTime) -> "Scheduled · $next"
    next.isNotBlank() && (lastRun.isBlank() || lastRun < next) -> "Awaiting Windows execution"
    lastRun.isNotBlank() && result == 0L -> "Command executed · resume unverified"
    lastRun.isNotBlank() -> "Command result $result · check execution log"
    next.isNotBlank() -> "Awaiting Windows execution"
    else -> "No upcoming execution"
}

internal fun codexRefreshDelay(pcTime: String, nextTimes: List<String>): Long {
    val now = runCatching { LocalDateTime.parse(pcTime, codexTimeFormat) }.getOrNull() ?: return 60_000L
    return if (nextTimes.any { value ->
        val next = runCatching { LocalDateTime.parse(value, codexTimeFormat) }.getOrNull()
        next != null && Duration.between(now, next).seconds in -120L..300L
    }) 10_000L else 60_000L
}
