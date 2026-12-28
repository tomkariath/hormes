package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.CLOSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScoreCalculatorTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun entry(daysAgo: Int, status: OccurrenceStatus, done: Int = 0, required: Int = 1) =
    Occurrence(today.minusDays(daysAgo.toLong()), status, done, required)

  private fun assertScore(expected: Double, vararg entries: Occurrence) =
    assertEquals(expected, ScoreCalculator.score(entries.toList(), today)!!, 1e-9)

  @Test
  fun noHistory_isNew() {
    assertNull(ScoreCalculator.score(emptyList(), today))
    assertNull(ScoreCalculator.score(listOf(entry(0, OPEN)), today))
    assertNull(ScoreCalculator.score(listOf(entry(-3, OPEN)), today))
  }

  @Test
  fun averagesTheEntries() {
    assertScore(1.0, entry(3, ON_TIME), entry(2, ON_TIME), entry(1, ON_TIME))
    assertScore(0.5, entry(3, ON_TIME), entry(2, LATE), entry(1, MISSED))
  }

  @Test
  fun onlyTheLastSevenCount_inAnyInputOrder() {
    val old = (8..12).map { entry(it, MISSED) }
    val recent = (1..7).map { entry(it, ON_TIME) }
    assertScore(1.0, *(old + recent).toTypedArray())
    assertScore(1.0, *(recent + old).toTypedArray())
  }

  @Test
  fun today_countsOnlyOnceCompleted() {
    assertScore(0.0, entry(1, MISSED), entry(0, OPEN))
    assertScore(0.5, entry(1, MISSED), entry(0, ON_TIME))
  }

  @Test
  fun anUncountedOpenEntry_doesNotUseUpTheWindow() {
    val entries = listOf(entry(0, OPEN), entry(7, MISSED)) + (1..6).map { entry(it, ON_TIME) }
    assertScore(6.0 / 7, *entries.toTypedArray())
  }

  @Test
  fun overdueOpenEntry_countsZero() {
    assertScore(0.5, entry(8, ON_TIME), entry(1, OPEN))
  }

  @Test
  fun timesPerDay_countsTheFraction_cappedAtOne() {
    assertScore(2.0 / 3, entry(1, CLOSED, done = 2, required = 3))
    assertScore(1.0, entry(1, CLOSED, done = 4, required = 3))
  }

  @Test
  fun timesPerDay_today_isExcludedUntilComplete() {
    assertNull(ScoreCalculator.score(listOf(entry(0, OPEN, done = 2, required = 3)), today))
    assertScore(1.0, entry(0, OPEN, done = 3, required = 3))
  }

  @Test
  fun order_isNewThenLowestScoreThenTitle() {
    val items = listOf("Walk" to 1.0, "read" to 0.5, "Zen" to null, "Cook" to 0.5, "Art" to null)
    val sorted = items.sortedWith(ScoreCalculator.order({ it.second }, { it.first }))
    assertEquals(listOf("Art", "Zen", "Cook", "read", "Walk"), sorted.map { it.first })
  }

  @Test
  fun timesPerWeek_countsTheWeekOnceItIsFullOrOver() {
    val sunday = LocalDate.parse("2027-01-03")
    val tuesday = sunday.plusDays(2)
    val none = Occurrence(sunday, requiredCount = 2, weekDays = emptySet())
    val one = none.withDay(sunday, true)
    assertNull(ScoreCalculator.score(listOf(one), tuesday))
    assertEquals(1.0, ScoreCalculator.score(listOf(one.withDay(tuesday, true)), tuesday)!!, 0.0)
    val closed = one.copy(status = OccurrenceStatus.CLOSED)
    assertEquals(0.5, ScoreCalculator.score(listOf(closed), sunday.plusDays(7))!!, 0.0)
  }
}
