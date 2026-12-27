package com.example.hormestaskmanager.domain

import java.time.LocalDate

sealed interface DayState {
  data object NotDue : DayState

  data object OnTime : DayState

  data object Late : DayState

  data object Missed : DayState

  /** Some of a times-per-day entry is done. */
  data class Partial(val done: Int, val required: Int) : DayState

  /** Due and not done yet, today or overdue. */
  data object Pending : DayState
}

data class DayCell(val date: LocalDate, val state: DayState)

object WeekStrip {

  const val DAYS = 7

  /** The last 7 calendar days, oldest first, ending with [today]. */
  fun cells(occurrences: List<Occurrence>, today: LocalDate): List<DayCell> {
    val byDate = occurrences.associateBy { it.dueDate }
    return (DAYS - 1 downTo 0).map { daysAgo ->
      val date = today.minusDays(daysAgo.toLong())
      DayCell(date, byDate[date]?.dayState() ?: DayState.NotDue)
    }
  }

  private fun Occurrence.dayState(): DayState =
    when (status) {
      OccurrenceStatus.ON_TIME -> DayState.OnTime
      OccurrenceStatus.LATE -> DayState.Late
      OccurrenceStatus.MISSED -> DayState.Missed
      OccurrenceStatus.OPEN,
      OccurrenceStatus.CLOSED ->
        when {
          doneCount >= requiredCount -> DayState.OnTime
          doneCount > 0 -> DayState.Partial(doneCount, requiredCount)
          status == OccurrenceStatus.OPEN -> DayState.Pending
          else -> DayState.Missed
        }
    }
}
