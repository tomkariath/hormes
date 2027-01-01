package com.example.hormestaskmanager.ui.main

import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.ProgressHistory
import com.example.hormestaskmanager.domain.RecentDays
import com.example.hormestaskmanager.domain.Reconciler
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.ScoreCalculator
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.TodayProgress
import com.example.hormestaskmanager.domain.isInToday
import com.example.hormestaskmanager.ui.info.TaskInfo
import com.example.hormestaskmanager.ui.info.toTaskInfo
import java.time.LocalDate
import java.time.ZoneId

/**
 * A repeating task with the entry to show: the one that is due or was completed today, or else the
 * next one.
 */
data class RoutineItem(
  val task: Task,
  val entry: Occurrence,
  /** Null for a new routine. */
  val score: Double?,
  val days: List<DayCell>,
  /** When it is due again, if that is after today. */
  val nextDue: LocalDate?,
  /** Whether nothing is left to do today, or for an entry that was due earlier. */
  val done: Boolean,
  val checklist: Checklist,
)

/** Good to Do items. They repeat like routines but are never part of Today. */
data class GoodToDoState(
  /**
   * Due or overdue items (new ones first, then the lowest score), then those that aren't due yet and
   * weren't done last time, by due date.
   */
  val notCompleted: List<RoutineItem>,
  /** Done, and not due again yet, by next due date. */
  val completed: List<RoutineItem>,
)

data class MainUiState(
  val today: LocalDate,
  /** How much of Today is done, or null if there is nothing in it. */
  val progress: Double?,
  /** One-time tasks due today or overdue, by due date. The user's own order isn't used here. */
  val todayOneTime: List<Task>,
  /** Routines due today or overdue: new ones first, then the lowest score. */
  val todayRoutines: List<RoutineItem>,
  /** One-time tasks from Today that were completed today, latest first. */
  val doneToday: List<Task>,
  /** Routines completed today, in the same order as [todayRoutines]. */
  val doneRoutines: List<RoutineItem>,
  /**
   * All open one-time tasks, by due date and then in the user's own order. Those without a date come
   * last.
   */
  val openOneTime: List<Task>,
  /** All completed one-time tasks, latest first. */
  val completedOneTime: List<Task>,
  val goodToDo: GoodToDoState,
  private val allTasks: List<TaskWithHistory>,
) {
  private fun find(id: Long) = allTasks.firstOrNull { it.task.id == id }

  fun findTask(id: Long): Task? = find(id)?.task

  /** Null for a one-time task, which has no history. */
  fun findInfo(id: Long): TaskInfo? = find(id)?.toTaskInfo(today)

  /** When a task in Today is due again if it is skipped for [days] days from today. */
  fun dueAfterSkip(id: Long, days: Int): LocalDate? =
    find(id)?.let {
      Reconciler.dueAfterSkip(it.task.schedule?.rule, it.open, today.plusDays(days - 1L))
    }

  fun progressHistory() = ProgressHistory(allTasks, today, ZoneId.systemDefault())
}

fun mainUiState(tasks: List<TaskWithHistory>, today: LocalDate): MainUiState {
  val (completed, open) =
    tasks.map { it.task }.filter { it.kind == TaskKind.ONE_TIME }.partition { it.completedAt != null }
  val byDueDate = compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }
  val byAge = compareBy<Task> { it.createdAt }.thenBy { it.id }
  val completedSorted = completed.sortedByDescending { it.completedAt }

  fun Task.isDue() = dueDate != null && dueDate <= today
  val todayOneTime = open.filter { it.isDue() }.sortedWith(byDueDate.then(byAge))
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
        todayOneTime.map { 0.0 } + doneToday.map { 1.0 } + routines.map { it.entry.fractionFor(today) }
      ),
    todayOneTime = todayOneTime,
    todayRoutines = todayRoutines,
    doneToday = doneToday,
    doneRoutines = doneRoutines,
    openOneTime =
      open.sortedWith(byDueDate.thenBy(nullsLast()) { it.position }.then(byAge)),
    completedOneTime = completedSorted,
    goodToDo = goodToDoState(tasks.filter { it.task.kind == TaskKind.GOOD_TO_DO }, today),
    allTasks = tasks,
  )
}

private fun goodToDoState(tasks: List<TaskWithHistory>, today: LocalDate): GoodToDoState {
  val (completed, notCompleted) =
    tasks
      .mapNotNull { task -> task.toRoutineItem(today)?.let { task to it } }
      .sortedWith(ScoreCalculator.order({ it.second.score }, { it.second.task.title }))
      .partition { (task, item) ->
        item.done ||
          (item.entry.dueDate > today && task.wasDoneLastTime()) ||
          (item.entry.hasSpan && item.entry.doneCount >= item.entry.requiredCount)
      }
  // Sorting is stable, so items that are due keep their order by score.
  return GoodToDoState(
    notCompleted = notCompleted.map { it.second }.sortedBy { maxOf(it.entry.dueDate, today) },
    // A finished X-times-a-day item has no later entry yet, but it is due again tomorrow.
    completed = completed.map { it.second }.sortedBy { it.nextDue ?: today.plusDays(1) },
  )
}

/** Whether the latest finished entry was done, leaving out skipped ones. False for a task without one. */
private fun TaskWithHistory.wasDoneLastTime(): Boolean =
  occurrences
    .filter { it.status != OccurrenceStatus.OPEN && it.status != OccurrenceStatus.SKIPPED }
    .maxByOrNull { it.dueDate }
    ?.let { it.doneCount >= it.requiredCount } ?: false

/** The day the task was added. */
internal val Task.createdOn: LocalDate
  get() = createdAt.atZone(ZoneId.systemDefault()).toLocalDate()

/** Null if the task has no schedule. */
internal fun TaskWithHistory.toRoutineItem(today: LocalDate): RoutineItem? {
  val rule = task.schedule?.rule ?: return null
  val entry = shownEntry(today) ?: return null
  return RoutineItem(
    task = task,
    entry = entry,
    score = ScoreCalculator.score(occurrences, today),
    days =
      RecentDays.cells(
        occurrences = occurrences,
        createdOn = task.createdOn,
        today = today,
        timesPerDay = (rule as? RepeatRule.TimesPerDay)?.times ?: 1,
        anyDay = rule is RepeatRule.TimesPerSpan,
      ),
    nextDue = nextDue(today),
    done = entry.isDoneFor(today),
    checklist = Checklist(task.steps, Round.of(entry, today)),
  )
}
