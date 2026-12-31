package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.SKIPPED
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipTest {

  /** Day 0 is a Monday. */
  private val day0 = LocalDate.parse("2027-01-04")

  private fun day(n: Int): LocalDate = day0.plusDays(n.toLong())

  @Test
  fun everyFewDays_countsFromTheSkippedDueDate() {
    val changes = Reconciler.skip(RepeatRule.EveryNDays(3), Occurrence(day(0), id = 1), day(4))
    assertEquals(
      listOf(
        Change.Update(Occurrence(day(0), SKIPPED, id = 1)),
        Change.Insert(Occurrence(day(3), SKIPPED)),
        Change.Insert(Occurrence(day(6))),
      ),
      changes,
    )
  }

  @Test
  fun skippedEntries_dontChangeTheScoreOrStreak() {
    val entries = listOf(Occurrence(day(0), ON_TIME, 1), Occurrence(day(2), ON_TIME, 1))
    val skipped = entries + Occurrence(day(1), SKIPPED)
    assertEquals(TaskStats.of(entries, day(3)), TaskStats.of(skipped, day(3)))
    assertNull(ScoreCalculator.score(listOf(Occurrence(day(0), SKIPPED)), day(1)))
    val missed = entries + Occurrence(day(1), MISSED)
    assertEquals(1, TaskStats.of(missed, day(3)).currentStreak)
  }

  @Test
  fun recentDays_showSkippedDays() {
    val week =
      Occurrence(day(0), span = Span.WEEK).withSkips(listOf(Skip(day(1), day(2)))).withDay(day(2), true)
    fun states(vararg entries: Occurrence) =
      RecentDays.cells(entries.toList(), day(0), day(3)).map { it.state }
    // Today first. A day it was done anyway counts as done.
    assertEquals(
      listOf(DayState.NotDue, DayState.Skipped, DayState.Skipped, DayState.NotDue),
      states(Occurrence(day(1), SKIPPED), Occurrence(day(2), SKIPPED), Occurrence(day(9))),
    )
    assertEquals(listOf(DayState.Done, DayState.Skipped), states(week).subList(1, 3))
  }

  @Test
  fun reminders_leaveOutSkippedDays_intoTheNextWeek() {
    val skips = listOf(Skip(day(1), day(7)))
    val task =
      Task(
        id = 1,
        kind = TaskKind.ROUTINE,
        title = "Gym",
        notes = null,
        createdAt = Instant.EPOCH,
        dueDate = null,
        completedAt = null,
        completedOn = null,
        reminderMinute = 540,
        schedule = Schedule(RepeatRule.TimesPerWeek(3), day(0)),
      )
    val open = Occurrence(day(0), requiredCount = 3, span = Span.WEEK).withSkips(skips)
    val gym = TaskWithHistory(task, listOf(open), skips)
    assertTrue(gym.needsReminder(day(0).atTime(9, 0)))
    assertFalse(gym.needsReminder(day(1).atTime(9, 0)))
    assertEquals(day(8).atTime(9, 0), gym.nextReminderAt(day(0).atTime(10, 0)))
  }
}
