package com.example.hormestaskmanager.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressHistoryTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun ago(days: Int): LocalDate = today.minusDays(days.toLong())

  private fun once(created: Int, due: Int?, done: Int? = null) =
    TaskWithHistory(
      Task(
        id = 1,
        kind = TaskKind.ONE_TIME,
        title = "Task",
        notes = null,
        createdAt = ago(created).atTime(9, 0).toInstant(ZoneOffset.UTC),
        dueDate = due?.let(::ago),
        completedAt = done?.let { ago(it).atTime(10, 0).toInstant(ZoneOffset.UTC) },
        completedOn = done?.let(::ago),
        reminderMinute = null,
        schedule = null,
      ),
      emptyList(),
    )

  private fun history(vararg tasks: TaskWithHistory) =
    ProgressHistory(tasks.toList(), today, ZoneOffset.UTC)

  @Test
  fun withoutTasks_thereIsNoProgress() {
    val history = history()
    assertEquals(today, history.firstDay)
    assertNull(history.on(today))
    assertNull(history.average(30))
  }

  @Test
  fun oneTimeTask_countsFromItsDueDate_untilItIsDone() {
    val history = history(once(created = 9, due = 4, done = 2), once(created = 9, due = null))
    assertEquals(listOf(null, 0.0, 0.0, 1.0, null, null), (5 downTo 0).map { history.on(ago(it)) })
    assertEquals(ago(4), history.firstDay)
  }

  @Test
  fun taskAddedAfterItsDueDate_countsFromTheDayItWasAdded() {
    val history = history(once(created = 1, due = 5))
    assertNull(history.on(ago(2)))
    assertEquals(0.0, history.on(ago(1))!!, 0.0)
  }

  @Test
  fun averages_leaveOutTodayAndEmptyDays() {
    // 0% four and three days ago, 100% two days ago, nothing yesterday, and 0% today.
    val history = history(once(created = 9, due = 4, done = 2), once(created = 0, due = 0))
    assertEquals(1.0 / 3, history.average(7)!!, 1e-9)
    assertEquals(1.0, history.average(2)!!, 1e-9)
    assertNull(history.average(1))
  }

  @Test
  fun month_hasEveryDay_andNothingForDaysToCome() {
    val days = history(once(created = 9, due = 0)).days(YearMonth.from(today))
    assertEquals(31, days.size)
    assertEquals(listOf(today), days.filter { it.progress != null }.map { it.date })
  }
}
