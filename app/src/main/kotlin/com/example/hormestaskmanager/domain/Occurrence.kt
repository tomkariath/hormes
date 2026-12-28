package com.example.hormestaskmanager.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class OccurrenceStatus {
  /** Not finished yet. Due in the future, today, or overdue. A task has at most one. */
  OPEN,
  ON_TIME,
  LATE,
  MISSED,
  /** A times-per-day day, or a times-per-week week, that ended with at least one completion. */
  CLOSED,
}

/**
 * One due date of a repeating task.
 *
 * A times-per-day entry stays [OccurrenceStatus.OPEN] all day, even once [doneCount] reaches
 * [requiredCount], so extra completions can still be counted. It is closed when the day ends.
 *
 * A times-per-week entry works the same way for the week from [dueDate] to [lastDay]. It also knows
 * on which days it was done, in [weekDays], and [doneCount] is the number of those days.
 */
data class Occurrence(
  val dueDate: LocalDate,
  val status: OccurrenceStatus = OccurrenceStatus.OPEN,
  val doneCount: Int = 0,
  val requiredCount: Int = 1,
  val completedOn: LocalDate? = null,
  /** The database row, or 0 if it is not stored yet. */
  val id: Long = 0,
  /** The days a times-per-week entry was done on. Null for every other entry. */
  val weekDays: Set<DayOfWeek>? = null,
) {
  init {
    require(doneCount >= 0) { "doneCount must not be negative, was $doneCount" }
    require(requiredCount >= 1) { "requiredCount must be at least 1, was $requiredCount" }
    require(weekDays == null || weekDays.size == doneCount) {
      "doneCount must be the number of weekDays, was $doneCount for $weekDays"
    }
  }

  /** How much of the entry is done, from 0.0 to 1.0. Extra completions don't count. */
  val doneFraction: Double
    get() = minOf(1.0, doneCount.toDouble() / requiredCount)

  val isWeekly: Boolean
    get() = weekDays != null

  /** The last day on which the entry can be done without being late. */
  val lastDay: LocalDate
    get() = if (isWeekly) dueDate.endOfWeek() else dueDate

  fun isOverdue(today: LocalDate): Boolean = status == OccurrenceStatus.OPEN && lastDay < today

  /** Whether a times-per-week entry is for the week of [date]. */
  fun isWeekOf(date: LocalDate): Boolean = isWeekly && date in dueDate..lastDay

  /** Whether the task was completed on [date], whichever day it was due. */
  fun isDoneOn(date: LocalDate): Boolean =
    if (weekDays != null) isWeekOf(date) && date.dayOfWeek in weekDays
    else completedOn == date || (completedOn == null && dueDate == date && doneCount >= requiredCount)

  /** Whether there is nothing left to do [today]. A times-per-week entry is done once a day. */
  fun isDoneFor(today: LocalDate): Boolean =
    if (isWeekly) isDoneOn(today) else doneCount >= requiredCount

  /** How much of what the entry asks for [today] is done, from 0.0 to 1.0. */
  fun fractionFor(today: LocalDate): Double =
    if (isWeekly) (if (isDoneOn(today)) 1.0 else 0.0) else doneFraction

  /** When this open entry asks for something again, or null if that is today or earlier. */
  fun nextDue(today: LocalDate): LocalDate? =
    when {
      dueDate > today -> dueDate
      !isWeekly -> null
      doneCount >= requiredCount -> lastDay.plusDays(1)
      isDoneOn(today) -> today.plusDays(1)
      else -> null
    }

  /** A times-per-week entry with [date] added or taken away. */
  fun withDay(date: LocalDate, done: Boolean): Occurrence {
    val days = checkNotNull(weekDays) { "not a times-per-week entry" }
    val changed = if (done) days + date.dayOfWeek else days - date.dayOfWeek
    return copy(weekDays = changed, doneCount = changed.size)
  }

  /** The dates in [weekDays]. */
  fun weekDates(): List<LocalDate> =
    if (weekDays.isNullOrEmpty()) emptyList()
    else generateSequence(dueDate) { it.plusDays(1) }.takeWhile { it <= lastDay }
      .filter { it.dayOfWeek in weekDays }.toList()
}
