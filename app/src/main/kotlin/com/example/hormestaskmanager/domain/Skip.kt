package com.example.hormestaskmanager.domain

import java.time.LocalDate

/**
 * The days, both included, on which the user won't do a repeating task. It is not in Today then and
 * doesn't remind.
 */
data class Skip(val firstDay: LocalDate, val lastDay: LocalDate) {
  init {
    require(lastDay >= firstDay) { "lastDay must not be before $firstDay, was $lastDay" }
  }

  operator fun contains(date: LocalDate): Boolean = date in firstDay..lastDay
}

/** An entry for a week or month, with the days in it that are skipped. Others are unchanged. */
fun Occurrence.withSkips(skips: List<Skip>): Occurrence =
  if (!hasSpan) this
  else
    copy(
      skippedOn =
        generateSequence(dueDate) { it.plusDays(1) }
          .takeWhile { it <= lastDay }
          .filterTo(mutableSetOf()) { date -> skips.any { date in it } }
    )
