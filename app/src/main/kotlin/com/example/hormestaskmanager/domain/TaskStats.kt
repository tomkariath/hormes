package com.example.hormestaskmanager.domain

import java.time.LocalDate

/** What the history of a repeating task adds up to. */
data class TaskStats(
  /** From 0.0 to 1.0, or null for a new task. See [ScoreCalculator]. */
  val score: Double?,
  /** How many of the latest due dates in a row were done. Weeks or months, for X times in one. */
  val currentStreak: Int,
  val bestStreak: Int,
  /** Every completion. An X-times-a-day task can have several on one day. */
  val timesDone: Int,
  /** Due dates, or weeks or months, in which nothing was done. */
  val timesMissed: Int,
) {
  companion object {

    /**
     * A streak counts due dates, so it works for every repeat rule. Doing a task late keeps it, but
     * an X-times-a-day entry needs its full count. An entry that can still be done, even if it is
     * overdue, neither adds to a streak nor ends it. Nor does a skipped one.
     */
    fun of(occurrences: List<Occurrence>, today: LocalDate): TaskStats {
      var current = 0
      var best = 0
      for (entry in occurrences.sortedBy { it.dueDate }) {
        when {
          entry.doneCount >= entry.requiredCount -> current++
          entry.status != OccurrenceStatus.OPEN && entry.status != OccurrenceStatus.SKIPPED ->
            current = 0
        }
        best = maxOf(best, current)
      }
      return TaskStats(
        score = ScoreCalculator.score(occurrences, today),
        currentStreak = current,
        bestStreak = best,
        timesDone = occurrences.sumOf { it.doneCount },
        timesMissed = occurrences.count { it.status == OccurrenceStatus.MISSED },
      )
    }
  }
}
