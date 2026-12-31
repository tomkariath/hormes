package com.example.hormestaskmanager.ui.main

import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Span
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.ui.search.searchResults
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
  fun ownOrder_appliesWithinADueDate_andNotOnToday() {
    val state =
      state(
        task(1, 0),
        task(2, 0).copy(position = 1),
        task(3, 0).copy(position = 0),
        task(4, null),
        task(5, null).copy(position = 0),
        task(6, -1).copy(position = 5),
      )
    // A task that wasn't moved comes after those that were.
    assertEquals(listOf(6L, 3L, 2L, 1L, 5L, 4L), state.openOneTime.ids())
    assertEquals(listOf(6L, 1L, 2L, 3L), state.todayOneTime.ids())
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
  fun timesPerWeek_isDoneForTheDay_andStaysAwayOnceFull() {
    // Today is a Wednesday.
    val none = Occurrence(today.minusDays(3), requiredCount = 2, span = Span.WEEK)
    fun gym(entry: Occurrence) =
      mainUiState(listOf(routine(1, "Gym", entry, rule = RepeatRule.TimesPerWeek(2))), today)
    assertEquals(1, gym(none.withDay(today.minusDays(1), true)).todayRoutines.size)

    val doneToday = gym(none.withDay(today, true))
    assertEquals(1.0, doneToday.progress!!, 0.0)
    assertEquals(today.plusDays(1), doneToday.doneRoutines.single().nextDue)

    val full = none.withDay(today.minusDays(1), true).withDay(today.minusDays(2), true)
    assertNull(gym(full).progress)
    val next = TaskWithHistory(routine(1, "Gym", full, rule = RepeatRule.TimesPerWeek(2)).task, listOf(full))
    assertEquals(today.plusDays(4), next.toRoutineItem(today)!!.nextDue)
  }

  @Test
  fun otherKinds_areLeftOut() {
    val state = state(task(1, null, kind = TaskKind.GOOD_TO_DO))
    assertEquals(emptyList<Long>(), state.openOneTime.ids())
    assertNull(state.progress)
  }

  private fun routine(
    id: Long,
    title: String,
    vararg entries: Occurrence,
    rule: RepeatRule = RepeatRule.Daily,
  ) =
    TaskWithHistory(
      task(id, null, kind = TaskKind.ROUTINE).copy(title = title, schedule = Schedule(rule, today)),
      entries.toList(),
    )

  @Test
  fun routines_areSortedNewFirstThenByScore_andLeftOutWhenNotDue() {
    val yesterday = today.minusDays(1)
    val state =
      mainUiState(
        listOf(
          routine(1, "Good", Occurrence(yesterday, ON_TIME, 1), Occurrence(today)),
          routine(2, "Bad", Occurrence(yesterday, MISSED), Occurrence(today)),
          routine(3, "New", Occurrence(today)),
          routine(4, "Overdue", Occurrence(yesterday)),
          routine(5, "Later", Occurrence(today.plusDays(2))),
        ),
        today,
      )
    assertEquals(listOf("New", "Bad", "Overdue", "Good"), state.todayRoutines.map { it.task.title })
    assertEquals("Later", state.findTask(5)!!.title)
  }

  @Test
  fun finishedRoutines_moveToDone_andProgressCountsPartials() {
    val done = Occurrence(today, ON_TIME, 1, completedOn = today)
    val threeTimes = RepeatRule.TimesPerDay(3)
    val state =
      mainUiState(
        listOf(
          routine(1, "Done", done, Occurrence(today.plusDays(1))),
          routine(2, "Water", Occurrence(today, doneCount = 1, requiredCount = 3), rule = threeTimes),
          routine(3, "Walk", Occurrence(today, doneCount = 3, requiredCount = 3), rule = threeTimes),
          TaskWithHistory(task(4, 0), emptyList()),
        ),
        today,
      )
    assertEquals(listOf("Water"), state.todayRoutines.map { it.task.title })
    assertEquals(listOf("Done", "Walk"), state.doneRoutines.map { it.task.title })
    assertEquals((1 + 1.0 / 3 + 1 + 0) / 4, state.progress!!, 1e-9)
  }

  @Test
  fun goodToDo_isGrouped_andNeverInToday() {
    fun good(id: Long, title: String, vararg entries: Occurrence, rule: RepeatRule = RepeatRule.Daily) =
      routine(id, title, *entries, rule = rule).let {
        it.copy(task = it.task.copy(kind = TaskKind.GOOD_TO_DO))
      }
    val doneToday = Occurrence(today, ON_TIME, 1, completedOn = today)
    val twice = RepeatRule.TimesPerDay(2)
    val state =
      mainUiState(
        listOf(
          good(1, "Next week", Occurrence(today.plusDays(7))),
          good(2, "Done", doneToday, Occurrence(today.plusDays(3))),
          good(3, "Counted", Occurrence(today, doneCount = 2, requiredCount = 2), rule = twice),
          good(4, "Overdue", Occurrence(today.minusDays(1))),
          good(5, "Due", Occurrence(today)),
          good(
            6,
            "Done last week",
            Occurrence(today.minusDays(6), ON_TIME, 1, completedOn = today.minusDays(6)),
            Occurrence(today.plusDays(1)),
          ),
          good(7, "Missed", Occurrence(today.minusDays(2), MISSED), Occurrence(today.plusDays(5))),
        ),
        today,
      )
    val goodToDo = state.goodToDo
    assertEquals(
      listOf("Due", "Overdue", "Missed", "Next week"),
      goodToDo.notCompleted.map { it.task.title },
    )
    assertEquals(
      listOf("Counted", "Done last week", "Done"),
      goodToDo.completed.map { it.task.title },
    )
    assertEquals(today.plusDays(3), goodToDo.completed.last().nextDue)

    assertNull(state.progress)
    assertEquals(0, state.todayRoutines.size + state.doneRoutines.size + state.doneToday.size)
    assertEquals(0, state.openOneTime.size + state.completedOneTime.size)
  }

  @Test
  fun searchResults_areGroupedByList_andIncludeRoutinesNotDue() {
    val matches =
      listOf(
        TaskWithHistory(task(1, null, kind = TaskKind.GOOD_TO_DO), emptyList()),
        TaskWithHistory(task(2, 3), emptyList()),
        routine(3, "Later", Occurrence(today.plusDays(2))),
        TaskWithHistory(task(4, null, 0), emptyList()),
      )
    val groups = searchResults("x", matches, today).groups
    assertEquals(TaskKind.entries, groups.map { it.first })
    assertEquals(listOf(listOf(3L), listOf(2L, 4L), listOf(1L)), groups.map { (_, items) -> items.map { it.task.id } })
    assertEquals(today.plusDays(2), groups.first().second.single().scheduled!!.nextDue)
    assertEquals(emptyList<Any>(), searchResults("x", emptyList(), today).groups)
  }

  @Test
  fun savedMessage_saysWhereATaskWent_onlyIfItIsElsewhere() {
    fun message(saved: TaskWithHistory, page: MainPage) = savedMessage(saved, page, today)
    val daily = routine(1, "Run", Occurrence(today))
    assertNull(message(daily, MainPage.TODAY))
    assertEquals(MainMessage.SavedIn(MainPage.TODAY), message(daily, MainPage.GOOD_TO_DO))

    val later = routine(2, "Bins", Occurrence(today.plusDays(2)))
    assertEquals(MainMessage.NextDue(today.plusDays(2)), message(later, MainPage.TODAY))

    val dueToday = TaskWithHistory(task(3, 0), emptyList())
    val undated = TaskWithHistory(task(4, null), emptyList())
    assertNull(message(dueToday, MainPage.TODAY))
    assertNull(message(dueToday, MainPage.ONE_TIME))
    assertNull(message(undated, MainPage.ONE_TIME))
    assertEquals(MainMessage.SavedIn(MainPage.ONE_TIME), message(undated, MainPage.TODAY))

    val good = later.copy(task = later.task.copy(kind = TaskKind.GOOD_TO_DO))
    assertNull(message(good, MainPage.GOOD_TO_DO))
    assertEquals(MainMessage.SavedIn(MainPage.GOOD_TO_DO), message(good, MainPage.TODAY))
  }
}
