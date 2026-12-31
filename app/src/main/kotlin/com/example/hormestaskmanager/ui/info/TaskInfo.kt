package com.example.hormestaskmanager.ui.info

import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.RecentDays
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.TaskStats
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.ui.main.RoutineItem
import com.example.hormestaskmanager.ui.main.createdOn
import com.example.hormestaskmanager.ui.main.toRoutineItem
import java.time.LocalDate
import java.time.YearMonth

/** What the info screen shows about a repeating task. */
data class TaskInfo(
  val item: RoutineItem,
  val rule: RepeatRule,
  val stats: TaskStats,
  val createdOn: LocalDate,
  val today: LocalDate,
  /** The last day on which the user won't do it, or null if it isn't skipped today. */
  val skippedThrough: LocalDate?,
  private val occurrences: List<Occurrence>,
) {
  /** The first month with anything to show. A day before the task was added can have been filled in. */
  val firstMonth: YearMonth =
    YearMonth.from(minOf(createdOn, today, occurrences.minOfOrNull { it.dueDate } ?: createdOn))

  val lastMonth: YearMonth = YearMonth.from(today)

  /**
   * Each day of [month]. The state is null for a day to come, and for a day before the task was added
   * unless it was done then.
   */
  fun days(month: YearMonth): List<CalendarDay> {
    val dates = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val past = dates.filter { it <= today }
    val cells =
      RecentDays.cells(
          occurrences = occurrences,
          createdOn = createdOn,
          today = today,
          timesPerDay = (rule as? RepeatRule.TimesPerDay)?.times ?: 1,
          dates = past,
          anyDay = rule is RepeatRule.TimesPerSpan,
        )
        .filter { it.date >= createdOn || it.state !in listOf(DayState.Missed, DayState.NotDue) }
        .associateBy { it.date }
    return dates.map { date ->
      CalendarDay(date, cells[date], canChange = date >= createdOn && date < today)
    }
  }
}

data class CalendarDay(val date: LocalDate, val cell: DayCell?, val canChange: Boolean)

/** Null for a one-time task, which has no history. */
fun TaskWithHistory.toTaskInfo(today: LocalDate): TaskInfo? {
  val rule = task.schedule?.rule ?: return null
  return TaskInfo(
    item = toRoutineItem(today) ?: return null,
    rule = rule,
    stats = TaskStats.of(occurrences, today),
    createdOn = task.createdOn,
    today = today,
    skippedThrough = skips.filter { today in it }.maxOfOrNull { it.lastDay },
    occurrences = occurrences,
  )
}
