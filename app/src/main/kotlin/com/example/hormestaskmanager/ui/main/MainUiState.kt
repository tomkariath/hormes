package com.example.hormestaskmanager.ui.main

import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.LocalDate

data class MainUiState(
  val today: LocalDate,
  /** One-time tasks due today or overdue, by due date. */
  val todayOneTime: List<Task>,
  /** One-time tasks from Today that were completed today, latest first. */
  val doneToday: List<Task>,
  /** All open one-time tasks, by due date. Those without one come last. */
  val openOneTime: List<Task>,
  /** All completed one-time tasks, latest first. */
  val completedOneTime: List<Task>,
) {
  fun findTask(id: Long): Task? =
    openOneTime.firstOrNull { it.id == id } ?: completedOneTime.firstOrNull { it.id == id }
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
  return MainUiState(
    today = today,
    todayOneTime = openSorted.filter { it.isDue() },
    doneToday = completedSorted.filter { it.isDue() && it.completedOn == today },
    openOneTime = openSorted,
    completedOneTime = completedSorted,
  )
}
