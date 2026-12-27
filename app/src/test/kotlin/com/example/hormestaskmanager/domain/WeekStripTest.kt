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

class WeekStripTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun ago(days: Int): LocalDate = today.minusDays(days.toLong())

  private fun states(vararg entries: Occurrence) =
    WeekStrip.cells(entries.toList(), today).map { it.state }

  @Test
  fun coversTheLastSevenDays_oldestFirst() {
    assertEquals((6 downTo 0).map(::ago), WeekStrip.cells(emptyList(), today).map { it.date })
  }

  @Test
  fun weekly_hasOneCell_andSixNotDue() {
    val states =
      states(Occurrence(ago(9), MISSED), Occurrence(ago(2), LATE), Occurrence(ago(-5), OPEN))
    assertEquals(DayState.Late, states[4])
    assertEquals(6, states.count { it == DayState.NotDue })
  }

  @Test
  fun showsEveryState() {
    assertEquals(
      listOf(
        DayState.OnTime,
        DayState.Missed,
        DayState.Late,
        DayState.Partial(2, 3),
        DayState.OnTime,
        DayState.Pending,
        DayState.Partial(1, 3),
      ),
      states(
        Occurrence(ago(6), ON_TIME, doneCount = 1),
        Occurrence(ago(5), MISSED),
        Occurrence(ago(4), LATE, doneCount = 1),
        Occurrence(ago(3), CLOSED, doneCount = 2, requiredCount = 3),
        Occurrence(ago(2), CLOSED, doneCount = 4, requiredCount = 3),
        Occurrence(ago(1), OPEN),
        Occurrence(today, OPEN, doneCount = 1, requiredCount = 3),
      ),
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
