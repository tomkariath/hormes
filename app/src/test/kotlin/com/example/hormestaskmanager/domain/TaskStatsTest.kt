package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.CLOSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskStatsTest {

  private val today = LocalDate.parse("2027-01-20")

  private fun ago(days: Int): LocalDate = today.minusDays(days.toLong())

  private fun done(days: Int) = Occurrence(ago(days), ON_TIME, 1, completedOn = ago(days))

  private fun missed(days: Int) = Occurrence(ago(days), MISSED)

  private fun stats(vararg entries: Occurrence) = TaskStats.of(entries.toList(), today)

  @Test
  fun newTask_hasNoScoreAndNoStreak() {
    assertEquals(TaskStats(null, 0, 0, 0, 0), stats(Occurrence(today)))
  }

  @Test
  fun missEndsTheStreak_andTheBestOneIsKept() {
    val stats = stats(done(6), done(5), done(4), missed(3), done(2), done(1), Occurrence(today))
    assertEquals(2, stats.currentStreak)
    assertEquals(3, stats.bestStreak)
    assertEquals(5, stats.timesDone)
    assertEquals(1, stats.timesMissed)
    assertEquals(0, stats(done(2), missed(1), Occurrence(today)).currentStreak)
  }

  @Test
  fun orderOfTheEntriesDoesNotMatter() {
    assertEquals(1, stats(done(1), missed(2), done(4), done(3)).currentStreak)
  }

  @Test
  fun lateCompletion_keepsTheStreak() {
    val late = Occurrence(ago(8), LATE, 1, completedOn = ago(6))
    assertEquals(3, stats(done(15), late, done(1)).currentStreak)
  }

  @Test
  fun overdueEntry_doesNotEndTheStreakYet() {
    val stats = stats(done(9), done(5), Occurrence(ago(2), OPEN))
    assertEquals(2, stats.currentStreak)
    assertEquals(0, stats.timesMissed)
  }

  @Test
  fun timesPerDay_needsTheFullCount_butEveryCompletionIsCounted() {
    fun entry(days: Int, status: OccurrenceStatus, done: Int) =
      Occurrence(ago(days), status, doneCount = done, requiredCount = 3)
    val past = arrayOf(entry(3, CLOSED, 3), entry(2, CLOSED, 2), entry(1, CLOSED, 4))
    val partToday = stats(*past, entry(0, OPEN, 1))
    assertEquals(1, partToday.currentStreak)
    assertEquals(10, partToday.timesDone)
    assertEquals(0, partToday.timesMissed)
    assertEquals(2, stats(*past, entry(0, OPEN, 3)).currentStreak)
  }
}
