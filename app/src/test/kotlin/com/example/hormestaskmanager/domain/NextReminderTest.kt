package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextReminderTest {

  /** A Monday. */
  private val today = LocalDate.parse("2027-01-04")
  private val before = today.atTime(8, 0)
  private val nine = today.atTime(9, 0)

  private fun task(
    rule: RepeatRule? = null,
    due: LocalDate? = null,
    done: Boolean = false,
    minute: Int? = 540,
    vararg entries: Occurrence,
  ) =
    TaskWithHistory(
      Task(
        id = 1,
        kind = if (rule == null) TaskKind.ONE_TIME else TaskKind.ROUTINE,
        title = "Task",
        notes = null,
        createdAt = Instant.EPOCH,
        dueDate = due,
        completedAt = if (done) Instant.EPOCH else null,
        completedOn = if (done) today else null,
        reminderMinute = minute,
        schedule = rule?.let { Schedule(it, today) },
      ),
      entries.toList(),
    )

  private fun routine(rule: RepeatRule, vararg entries: Occurrence) = task(rule, entries = entries)

  @Test
  fun oneTime_remindsOnceOnItsDueDate() {
    assertEquals(nine, task(due = today).nextReminderAt(before))
    assertNull(task(due = today).nextReminderAt(nine))
    assertNull(task(due = today, done = true).nextReminderAt(before))
    assertNull(task(due = null).nextReminderAt(before))
    assertNull(task(due = today, minute = null).nextReminderAt(before))
  }

  @Test
  fun routine_remindsWhenDue_thenOnTheNextDueDate() {
    val daily = routine(RepeatRule.Daily, Occurrence(today))
    assertEquals(nine, daily.nextReminderAt(before))
    assertEquals(nine.plusDays(1), daily.nextReminderAt(nine))
    val done =
      routine(
        RepeatRule.Daily,
        Occurrence(today, ON_TIME, 1, completedOn = today),
        Occurrence(today.plusDays(1)),
      )
    assertEquals(nine.plusDays(1), done.nextReminderAt(before))
  }

  @Test
  fun overdueRoutine_waitsForTheNextDueDate() {
    val mondays = routine(RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY)), Occurrence(today.minusDays(7)))
    assertEquals(nine, mondays.nextReminderAt(before))
    assertEquals(nine.plusDays(7), mondays.nextReminderAt(nine.plusDays(2)))
    val everyThree = routine(RepeatRule.EveryNDays(3), Occurrence(today.minusDays(1)))
    assertEquals(nine.plusDays(2), everyThree.nextReminderAt(before))
  }

  @Test
  fun timesPerDay_remindsUntilTheCountIsReached() {
    fun water(done: Int) =
      routine(RepeatRule.TimesPerDay(3), Occurrence(today, doneCount = done, requiredCount = 3))
    assertEquals(nine, water(2).nextReminderAt(before))
    assertEquals(nine.plusDays(1), water(3).nextReminderAt(before))
    assertTrue(water(2).needsReminder(nine))
    assertFalse(water(3).needsReminder(nine))
  }

  @Test
  fun needsReminder_onlyIfDueAndNotDone() {
    val now: LocalDateTime = nine
    assertTrue(task(due = today).needsReminder(now))
    assertFalse(task(due = today.plusDays(1)).needsReminder(now))
    assertFalse(task(due = today, done = true).needsReminder(now))
    assertFalse(task(due = today, minute = null).needsReminder(now))
    assertFalse(routine(RepeatRule.Daily, Occurrence(today.plusDays(1))).needsReminder(now))
  }

  @Test
  fun timesPerWeek_remindsDaily_untilTheWeekIsFull() {
    // Today is a Monday, and the next week starts on Sunday, 6 days later.
    val rule = RepeatRule.TimesPerWeek(2)
    val none = Occurrence(today.minusDays(1), requiredCount = 2, span = Span.WEEK)
    assertEquals(nine, routine(rule, none).nextReminderAt(before))
    assertTrue(routine(rule, none).needsReminder(nine))
    val one = none.withDay(today, true)
    assertEquals(nine.plusDays(1), routine(rule, one).nextReminderAt(before))
    assertFalse(routine(rule, one).needsReminder(nine))
    val full = one.withDay(today.minusDays(1), true)
    assertEquals(nine.plusDays(6), routine(rule, full).nextReminderAt(before))
    assertFalse(routine(rule, full).needsReminder(nine.plusDays(1)))
  }

  @Test
  fun timesPerMonth_remindsDaily_untilTheMonthIsFull() {
    val rule = RepeatRule.TimesPerMonth(1)
    val none = Occurrence(today.withDayOfMonth(1), span = Span.MONTH)
    assertEquals(nine, routine(rule, none).nextReminderAt(before))
    val full = none.withDay(today, true)
    assertEquals(
      today.withDayOfMonth(1).plusMonths(1),
      routine(rule, full).nextReminderAt(before)!!.toLocalDate(),
    )
    assertFalse(routine(rule, full).needsReminder(nine))
  }
}
