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

/**
 * A repeating task with the entry to show: the one that is due or was completed today, or else the
 * next one.
 */
data class RoutineItem(
  val task: Task,
  val rule: RepeatRule,
  val entry: Occurrence,
  /** Null for a new routine. */
  val score: Double?,
  val strip: List<DayCell>,
  /** When it is due again, if that is after today. */
  val nextDue: LocalDate?,
) {
  /** An X-times-a-day entry stays open all day, so its count decides. */
  val done: Boolean
    get() = entry.doneCount >= entry.requiredCount
}

/** Good to Do items. They are never part of Today. */
data class GoodToDoState(
  /** Scheduled items that are due or overdue: new ones first, then the lowest score. */
  val due: List<RoutineItem>,
  /** Open items without a schedule, oldest first. */
  val open: List<Task>,
  /** Scheduled items that are done for today or not due yet, by next due date. */
  val comingUp: List<RoutineItem>,
  /** Completed items without a schedule, latest first. */
  val completed: List<Task>,
) {
  val isEmpty: Boolean
    get() = due.isEmpty() && open.isEmpty() && comingUp.isEmpty() && completed.isEmpty()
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
  val goodToDo: GoodToDoState,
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
      .filter { it.entry.isInToday(today) }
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
    goodToDo = goodToDoState(tasks.filter { it.task.kind == TaskKind.GOOD_TO_DO }, today),
    allTasks = tasks.map { it.task },
  )
}

private fun goodToDoState(tasks: List<TaskWithHistory>, today: LocalDate): GoodToDoState {
  val (scheduled, plain) = tasks.partition { it.task.schedule != null }
  val (comingUp, due) =
    scheduled
      .mapNotNull { it.toRoutineItem(today) }
      .sortedWith(ScoreCalculator.order({ it.score }, { it.task.title }))
      .partition { it.done || it.entry.dueDate > today }
  val (completed, open) = plain.map { it.task }.partition { it.completedAt != null }
  return GoodToDoState(
    due = due,
    open = open.sortedWith(compareBy({ it.createdAt }, { it.id })),
    // A finished X-times-a-day item has no later entry yet, but it is due again tomorrow.
    comingUp = comingUp.sortedBy { it.nextDue ?: today.plusDays(1) },
    completed = completed.sortedByDescending { it.completedAt },
  )
}

/** Null if the task has no schedule. */
internal fun TaskWithHistory.toRoutineItem(today: LocalDate): RoutineItem? {
  val rule = task.schedule?.rule ?: return null
  val entry = occurrences.lastOrNull { it.isInToday(today) } ?: open ?: return null
  return RoutineItem(
    task = task,
    rule = rule,
    entry = entry,
    score = ScoreCalculator.score(occurrences, today),
    strip = WeekStrip.cells(occurrences, today),
    nextDue = open?.dueDate?.takeIf { it > today },
  )
}
