package com.example.hormestaskmanager.ui.main

import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainUiStateTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun task(id: Long, due: Int?, doneDaysAgo: Long? = null, kind: TaskKind = TaskKind.ONE_TIME) =
    Task(
      id = id,
      kind = kind,
      title = "Task $id",
      notes = null,
      createdAt = Instant.ofEpochMilli(id),
      dueDate = due?.let { today.plusDays(it.toLong()) },
      completedAt =
        doneDaysAgo?.let { today.minusDays(it).atTime(9, id.toInt()).toInstant(ZoneOffset.UTC) },
      completedOn = doneDaysAgo?.let { today.minusDays(it) },
      reminderMinute = null,
      schedule = null,
    )

  private fun state(vararg tasks: Task) =
    mainUiState(tasks.map { TaskWithHistory(it, emptyList()) }, today)

  private fun List<Task>.ids() = map { it.id }

  @Test
  fun openTasks_areSortedByDueDate_withUndatedLast() {
    val state = state(task(1, null), task(2, 3), task(3, -2), task(4, 0), task(5, 3))
    assertEquals(listOf(3L, 4L, 2L, 5L, 1L), state.openOneTime.ids())
  }

  @Test
  fun today_hasOnlyOverdueAndDueToday() {
    val state = state(task(1, null), task(2, 1), task(3, 0), task(4, -2))
    assertEquals(listOf(4L, 3L), state.todayOneTime.ids())
  }

  @Test
  fun doneToday_hasOnlyTodaysItems_completedToday_latestFirst() {
    val state =
      state(task(1, 0, 0), task(2, -3, 0), task(3, -3, 1), task(4, 5, 0), task(5, null, 0))
    assertEquals(listOf(2L, 1L), state.doneToday.ids())
    assertEquals(listOf(5L, 4L, 2L, 1L, 3L), state.completedOneTime.ids())
    assertEquals(emptyList<Long>(), state.todayOneTime.ids())
  }

  @Test
  fun otherKinds_areLeftOut() {
    val state = state(task(1, null, kind = TaskKind.GOOD_TO_DO))
    assertEquals(emptyList<Long>(), state.openOneTime.ids())
    assertNull(state.findTask(1))
  }
}
