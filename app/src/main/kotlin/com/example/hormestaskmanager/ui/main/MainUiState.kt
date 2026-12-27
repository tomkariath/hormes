package com.example.hormestaskmanager.ui.main

import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.ScoreCalculator
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.TodayProgress
import com.example.hormestaskmanager.domain.WeekStrip
import com.example.hormestaskmanager.domain.isInToday
import java.time.LocalDate

/** A routine in Today, with the entry that is due or was completed today. */
data class RoutineItem(
  val task: Task,
  val rule: RepeatRule,
  val entry: Occurrence,
  /** Null for a new routine. */
  val score: Double?,
  val strip: List<DayCell>,
) {
  /** An X-times-a-day entry stays open all day, so its count decides. */
  val done: Boolean
    get() = entry.doneCount >= entry.requiredCount
}

data class MainUiState(
  val today: LocalDate,
  /** How much of Today is done, or null if there is nothing in it. */
  val progress: Double?,
  /** One-time tasks due today or overdue, by due date. */
  val todayOneTime: List<Task>,
  /** Routines due today or overdue: new ones first, then the lowest score. */
  val todayRoutines: List<RoutineItem>,
  /** One-time tasks from Today that were completed today, latest first. */
  val doneToday: List<Task>,
  /** Routines completed today, in the same order as [todayRoutines]. */
  val doneRoutines: List<RoutineItem>,
  /** All open one-time tasks, by due date. Those without one come last. */
  val openOneTime: List<Task>,
  /** All completed one-time tasks, latest first. */
  val completedOneTime: List<Task>,
  private val allTasks: List<Task>,
) {
  fun findTask(id: Long): Task? = allTasks.firstOrNull { it.id == id }
}

fun mainUiState(tasks: List<TaskWithHistory>, today: LocalDate): MainUiState {
  val (completed, open) =
    tasks.map { it.task }.filter { it.kind == TaskKind.ONE_TIME }.partition { it.completedAt != null }
  val openSorted =
    open.sortedWith(
      compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }.thenBy { it.createdAt }.thenBy { it.id }
    )
  val completedSorted = completed.sortedByDescending { it.completedAt }

  fun Task.isDue() = dueDate != null && dueDate <= today
  val todayOneTime = openSorted.filter { it.isDue() }
  val doneToday = completedSorted.filter { it.isDue() && it.completedOn == today }

  val routines =
    tasks
      .filter { it.task.kind == TaskKind.ROUTINE }
      .mapNotNull { it.toRoutineItem(today) }
      .sortedWith(ScoreCalculator.order({ it.score }, { it.task.title }))
  val (doneRoutines, todayRoutines) = routines.partition { it.done }

  return MainUiState(
    today = today,
    progress =
      TodayProgress.of(
        todayOneTime.map { 0.0 } + doneToday.map { 1.0 } + routines.map { it.entry.doneFraction }
      ),
    todayOneTime = todayOneTime,
    todayRoutines = todayRoutines,
    doneToday = doneToday,
    doneRoutines = doneRoutines,
    openOneTime = openSorted,
    completedOneTime = completedSorted,
    allTasks = tasks.map { it.task },
  )
}

/** Null if the routine isn't in Today. */
private fun TaskWithHistory.toRoutineItem(today: LocalDate): RoutineItem? {
  val rule = task.schedule?.rule ?: return null
  val entry = occurrences.lastOrNull { it.isInToday(today) } ?: return null
  return RoutineItem(
    task = task,
    rule = rule,
    entry = entry,
    score = ScoreCalculator.score(occurrences, today),
    strip = WeekStrip.cells(occurrences, today),
  )
}
