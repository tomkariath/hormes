package com.example.hormestaskmanager.domain

import java.time.LocalDate

sealed interface DayState {
  data object NotDue : DayState

  data object Done : DayState

  /**
   * It was due on this day and wasn't done that day, even if it was done later. Also used for the
   * days before a task was added, so a new task has no blanks.
   */
  data object Missed : DayState

  /** The count of a times-per-day entry that isn't complete. It can be 0 today. */
  data class Partial(val done: Int, val required: Int) : DayState

  /** The user chose not to do it. */
  data object Skipped : DayState

  /** Waiting to be done today, because it is due or overdue. */
  data object Pending : DayState
}

data class DayCell(
  val date: LocalDate,
  val state: DayState,
  val doneCount: Int = 0,
  /** More than 1 for an X-times-a-day task. */
  val requiredCount: Int = 1,
)

object RecentDays {

  /** Today and the 3 days before it, latest first. */
  const val DAYS = 4

  fun dates(today: LocalDate): List<LocalDate> =
    (0 until DAYS).map { today.minusDays(it.toLong()) }

  /**
   * What happened on each of [dates], none of which is after [today]. [createdOn] is when the task
   * was added. A completion counts on the day it was made, so a task due on Monday and done on
   * Wednesday is missed on Monday and done on Wednesday.
   *
   * No single day of an X-times-a-week or X-times-a-month entry is due, so its days are either done or not due, and today
   * is pending until the full count is reached. [anyDay] is whether the current rule is like that.
   */
  fun cells(
    occurrences: List<Occurrence>,
    createdOn: LocalDate,
    today: LocalDate,
    timesPerDay: Int = 1,
    dates: List<LocalDate> = dates(today),
    anyDay: Boolean = false,
  ): List<DayCell> {
    val (spans, single) = occurrences.partition { it.hasSpan }
    val byDueDate = single.associateBy { it.dueDate }
    val open = occurrences.firstOrNull { it.status == OccurrenceStatus.OPEN }
    return dates.map { date ->
      val due = byDueDate[date]
      val inSpan = anyDay || spans.any { it.spans(date) }
      val state =
        when {
          occurrences.any { it.isDoneOn(date) } -> DayState.Done
          due?.status == OccurrenceStatus.SKIPPED || spans.any { date in it.skippedOn } ->
            DayState.Skipped
          due != null && due.requiredCount > 1 && (due.doneCount > 0 || date == today) ->
            DayState.Partial(due.doneCount, due.requiredCount)
          date == today && open != null && open.isInToday(today) -> DayState.Pending
          due != null -> DayState.Missed
          inSpan -> DayState.NotDue
          date < createdOn && date < today -> DayState.Missed
          else -> DayState.NotDue
        }
      DayCell(date, state, due?.doneCount ?: 0, due?.requiredCount ?: if (inSpan) 1 else timesPerDay)
    }
  }
}
