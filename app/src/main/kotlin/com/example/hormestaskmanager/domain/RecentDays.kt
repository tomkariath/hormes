package com.example.hormestaskmanager.domain

import java.time.LocalDate

sealed interface DayState {
  data object NotDue : DayState

  data object Done : DayState

  /**
   * It was due on this day and wasn't done that day, even if it was done later. Also used for the
   * days before a task started, so a new task has no blanks.
   */
  data object Missed : DayState

  /** The count of a times-per-day entry that isn't complete. It can be 0 today. */
  data class Partial(val done: Int, val required: Int) : DayState

  /** Waiting to be done today, because it is due or overdue. */
  data object Pending : DayState
}

data class DayCell(val date: LocalDate, val state: DayState)

object RecentDays {

  /** Today and the 3 days before it, latest first. */
  const val DAYS = 4

  fun dates(today: LocalDate): List<LocalDate> =
    (0 until DAYS).map { today.minusDays(it.toLong()) }

  /**
   * What happened on each of [dates]. [startDate] is when the current rule started. A completion counts on the day it was made, so
   * a task due on Monday and done on Wednesday is missed on Monday and done on Wednesday.
   */
  fun cells(
    occurrences: List<Occurrence>,
    startDate: LocalDate,
    today: LocalDate,
  ): List<DayCell> {
    // Editing the rule moves the start date, but the history can go back further.
    val firstDay = occurrences.minOfOrNull { it.dueDate }?.let { minOf(it, startDate) } ?: startDate
    val byDueDate = occurrences.associateBy { it.dueDate }
    val completedOn = occurrences.mapNotNullTo(mutableSetOf()) { it.completedOn }
    val open = occurrences.firstOrNull { it.status == OccurrenceStatus.OPEN }
    return dates(today).map { date ->
      val due = byDueDate[date]
      val state =
        when {
          date in completedOn -> DayState.Done
          due != null && due.doneCount >= due.requiredCount && due.completedOn == null ->
            DayState.Done
          due != null && due.requiredCount > 1 && (due.doneCount > 0 || date == today) ->
            DayState.Partial(due.doneCount, due.requiredCount)
          date == today && open != null && open.dueDate <= today -> DayState.Pending
          due != null -> DayState.Missed
          date < firstDay && date < today -> DayState.Missed
          else -> DayState.NotDue
        }
      DayCell(date, state)
    }
  }
}
