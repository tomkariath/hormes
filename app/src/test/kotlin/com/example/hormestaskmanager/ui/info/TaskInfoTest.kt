package com.example.hormestaskmanager.ui.info

import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskInfoTest {

  private val today = LocalDate.parse("2027-01-20")
  private val created = LocalDate.parse("2027-01-18")

  private fun task(schedule: Schedule?) =
    Task(
      id = 1,
      kind = if (schedule == null) TaskKind.ONE_TIME else TaskKind.ROUTINE,
      title = "Run",
      notes = null,
      createdAt = created.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
      dueDate = null,
      completedAt = null,
      completedOn = null,
      reminderMinute = null,
      schedule = schedule,
    )

  private fun info(vararg entries: Occurrence) =
    TaskWithHistory(task(Schedule(RepeatRule.Daily, created)), entries.toList())
      .toTaskInfo(today)!!

  private fun done(date: LocalDate) =
    Occurrence(date, OccurrenceStatus.ON_TIME, 1, completedOn = date)

  private val history =
    arrayOf(
      Occurrence(created, OccurrenceStatus.MISSED),
      done(created.plusDays(1)),
      Occurrence(today),
    )

  @Test
  fun oneTimeTask_hasNoInfo() {
    assertNull(TaskWithHistory(task(schedule = null), emptyList()).toTaskInfo(today))
  }

  @Test
  fun daysBeforeTheTaskWasAdded_andDaysToCome_areBlank() {
    val days = info(*history).days(YearMonth.of(2027, 1))
    assertEquals(31, days.size)
    val shown = days.filter { it.cell != null }
    assertEquals(listOf(18, 19, 20), shown.map { it.date.dayOfMonth })
    assertEquals(
      listOf(DayState.Missed, DayState.Done, DayState.Pending),
      shown.map { it.cell!!.state },
    )
  }

  @Test
  fun onlyPastDaysSinceTheTaskWasAdded_canBeChanged() {
    val days = info(*history).days(YearMonth.of(2027, 1))
    assertEquals(listOf(18, 19), days.filter { it.canChange }.map { it.date.dayOfMonth })
  }

  @Test
  fun dayFilledInBeforeTheTaskWasAdded_isShown() {
    val earlier = LocalDate.parse("2026-12-31")
    val info = info(done(earlier), *history)
    assertEquals(YearMonth.of(2026, 12), info.firstMonth)
    assertEquals(YearMonth.of(2027, 1), info.lastMonth)
    val day = info.days(info.firstMonth).last()
    assertEquals(DayState.Done, day.cell?.state)
    assertFalse(day.canChange)
    assertTrue(info.days(info.firstMonth).dropLast(1).all { it.cell == null })
  }
}
