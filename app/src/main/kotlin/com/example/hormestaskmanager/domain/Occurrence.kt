package com.example.hormestaskmanager.domain

import java.time.LocalDate

enum class OccurrenceStatus {
  /** Not finished yet. Due in the future, today, or overdue. A task has at most one. */
  OPEN,
  ON_TIME,
  LATE,
  MISSED,
  /** A times-per-day day, or a week or month of X times, that ended with at least one completion. */
  CLOSED,
  /** The user chose not to do it. It doesn't count for or against the task. */
  SKIPPED,
}

/**
 * One due date of a repeating task.
 *
 * A times-per-day entry stays [OccurrenceStatus.OPEN] all day, even once [doneCount] reaches
 * [requiredCount], so extra completions can still be counted. It is closed when the day ends.
 *
 * An X-times-a-week or X-times-a-month entry has a [span]. It works the same way for the days from
 * [dueDate] to [lastDay]. It also knows on which days it was done, in [doneOn], and [doneCount] is the
 * number of those days.
 */
data class Occurrence(
  val dueDate: LocalDate,
  val status: OccurrenceStatus = OccurrenceStatus.OPEN,
  val doneCount: Int = 0,
  val requiredCount: Int = 1,
  val completedOn: LocalDate? = null,
  /** The database row, or 0 if it is not stored yet. */
  val id: Long = 0,
  /** Whether the entry is for a week or a month. Null if it is for one due date. */
  val span: Span? = null,
  /** The days an entry with a [span] was done on. Empty for every other entry. */
  val doneOn: Set<LocalDate> = emptySet(),
  /** The days of an entry with a [span] on which the user won't do it. Its target stays the same. */
  val skippedOn: Set<LocalDate> = emptySet(),
) {
  init {
    require(doneCount >= 0) { "doneCount must not be negative, was $doneCount" }
    require(requiredCount >= 1) { "requiredCount must be at least 1, was $requiredCount" }
    require(if (span == null) doneOn.isEmpty() else doneOn.size == doneCount) {
      "doneCount must be the number of days in a span, was $doneCount for $doneOn"
    }
  }

  /** How much of the entry is done, from 0.0 to 1.0. Extra completions don't count. */
  val doneFraction: Double
    get() = minOf(1.0, doneCount.toDouble() / requiredCount)

  val hasSpan: Boolean
    get() = span != null

  /** The last day on which the entry can be done without being late. */
  val lastDay: LocalDate
    get() = span?.lastDay(dueDate) ?: dueDate

  fun isOverdue(today: LocalDate): Boolean = status == OccurrenceStatus.OPEN && lastDay < today

  /** Whether [date] is in the week or month of an entry with a [span]. */
  fun spans(date: LocalDate): Boolean = hasSpan && date in dueDate..lastDay

  /** Whether the task was completed on [date], whichever day it was due. */
  fun isDoneOn(date: LocalDate): Boolean =
    if (hasSpan) date in doneOn
    else completedOn == date || (completedOn == null && dueDate == date && doneCount >= requiredCount)

  /** Whether there is nothing left to do [today]. An entry with a [span] is done once a day. */
  fun isDoneFor(today: LocalDate): Boolean =
    if (hasSpan) isDoneOn(today) else doneCount >= requiredCount

  /** How much of what the entry asks for [today] is done, from 0.0 to 1.0. */
  fun fractionFor(today: LocalDate): Double =
    if (hasSpan) (if (isDoneOn(today)) 1.0 else 0.0) else doneFraction

  /** When this open entry asks for something again, or null if that is today or earlier. */
  fun nextDue(today: LocalDate): LocalDate? =
    when {
      dueDate > today -> dueDate
      !hasSpan -> null
      doneCount >= requiredCount -> lastDay.plusDays(1)
      isDoneOn(today) -> today.plusDays(1)
      else -> null
    }

  /** An entry with a [span], with [date] added or taken away. */
  fun withDay(date: LocalDate, done: Boolean): Occurrence {
    check(hasSpan) { "not an entry for a week or month" }
    val changed = if (done) doneOn + date else doneOn - date
    return copy(doneOn = changed, doneCount = changed.size)
  }
}
