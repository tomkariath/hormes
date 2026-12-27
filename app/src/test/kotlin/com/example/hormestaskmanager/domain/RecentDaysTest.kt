package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.CLOSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentDaysTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun ago(days: Int): LocalDate = today.minusDays(days.toLong())

  private fun states(vararg entries: Occurrence, start: LocalDate = ago(30)) =
    RecentDays.cells(entries.toList(), start, today).map { it.state }

  @Test
  fun coversTodayAndThreeDaysBefore_todayFirst() {
    assertEquals((0..3).map(::ago), RecentDays.cells(emptyList(), today, today).map { it.date })
  }

  @Test
  fun showsDoneMissedAndPending() {
    assertEquals(
      listOf(DayState.Pending, DayState.Missed, DayState.Done, DayState.NotDue),
      states(
        Occurrence(ago(2), ON_TIME, 1, completedOn = ago(2)),
        Occurrence(ago(1), MISSED),
        Occurrence(today, OPEN),
      ),
    )
  }

  @Test
  fun timesPerDay_showsTheCount_untilItIsComplete() {
    fun entry(days: Int, status: OccurrenceStatus, done: Int) =
      Occurrence(ago(days), status, doneCount = done, requiredCount = 3)
    val past = arrayOf(entry(3, MISSED, 0), entry(2, CLOSED, 2), entry(1, CLOSED, 4))
    val expected = listOf(DayState.Done, DayState.Partial(2, 3), DayState.Missed)
    assertEquals(listOf(DayState.Partial(0, 3)) + expected, states(*past, entry(0, OPEN, 0)))
    assertEquals(listOf(DayState.Done) + expected, states(*past, entry(0, OPEN, 3)))
  }

  @Test
  fun overdue_isMissedOnItsDay_andPendingToday() {
    val expected = listOf(DayState.Pending, DayState.NotDue, DayState.Missed, DayState.NotDue)
    assertEquals(expected, states(Occurrence(ago(2), OPEN)))
    assertEquals(DayState.Pending, states(Occurrence(ago(9), OPEN)).first())
  }

  @Test
  fun doneLate_isMissedOnItsDay_andDoneWhenCompleted() {
    val next = Occurrence(ago(-5), OPEN)
    assertEquals(
      listOf(DayState.Done, DayState.NotDue, DayState.Missed, DayState.NotDue),
      states(Occurrence(ago(2), LATE, 1, completedOn = today), next),
    )
    assertEquals(
      listOf(DayState.NotDue, DayState.NotDue, DayState.Done, DayState.Missed),
      states(Occurrence(ago(3), LATE, 1, completedOn = ago(2)), next),
    )
  }

  @Test
  fun daysBeforeTheTaskStarted_areMissed_notBlank() {
    val missed = List(3) { DayState.Missed }
    assertEquals(listOf(DayState.Pending) + missed, states(Occurrence(today), start = today))
    // Not due until later, so only today is blank.
    assertEquals(listOf(DayState.NotDue) + missed, states(Occurrence(ago(-4)), start = today))
    // Two days after it was added, the days since then weren't due.
    assertEquals(
      listOf(DayState.NotDue, DayState.NotDue, DayState.NotDue, DayState.Missed),
      states(Occurrence(ago(-2)), start = ago(2)),
    )
  }

  @Test
  fun editingTheRule_doesNotAddMissedDays_toATaskWithHistory() {
    val done = Occurrence(ago(9), ON_TIME, 1, completedOn = ago(9))
    assertEquals(
      listOf(DayState.Pending) + List(3) { DayState.NotDue },
      states(done, Occurrence(today), start = today),
    )
  }

  @Test
  fun progress_countsPartials_andIsNullWithNothingDue() {
    val halfDone = Occurrence(today, OPEN, doneCount = 1, requiredCount = 2)
    assertEquals(0.5, TodayProgress.of(listOf(1.0, 0.0, halfDone.doneFraction))!!, 1e-9)
    assertNull(TodayProgress.of(emptyList()))
  }

  @Test
  fun isInToday_isDueOverdueOrCompletedToday() {
    assertTrue(Occurrence(today).isInToday(today))
    assertTrue(Occurrence(ago(2)).isInToday(today))
    assertTrue(Occurrence(ago(2), LATE, doneCount = 1, completedOn = today).isInToday(today))
    assertFalse(Occurrence(ago(-1)).isInToday(today))
    assertFalse(Occurrence(ago(2), LATE, doneCount = 1, completedOn = ago(1)).isInToday(today))
    assertFalse(Occurrence(ago(1), MISSED).isInToday(today))
  }
}
