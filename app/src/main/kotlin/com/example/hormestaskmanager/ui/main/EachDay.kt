package com.example.hormestaskmanager.ui.main

import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

private val LONGEST_WAIT = Duration.ofMinutes(1)

/**
 * Calls [onDay] with today's date now and again each time the date changes, until cancelled. It
 * wakes at midnight, and every minute in case the phone's date or time zone is changed.
 */
suspend fun eachDay(clock: Clock, onDay: (LocalDate) -> Unit) {
  var last: LocalDate? = null
  while (true) {
    val now = LocalDateTime.now(clock)
    val today = now.toLocalDate()
    if (today != last) {
      last = today
      onDay(today)
    }
    val untilMidnight = Duration.between(now, today.plusDays(1).atStartOfDay())
    // One more millisecond, because the rest of the current one is cut off.
    delay(minOf(untilMidnight, LONGEST_WAIT).toMillis() + 1)
  }
}
