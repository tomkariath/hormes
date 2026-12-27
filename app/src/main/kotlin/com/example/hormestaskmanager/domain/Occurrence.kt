package com.example.hormestaskmanager.domain

import java.time.LocalDate

enum class OccurrenceStatus {
  /** Not finished yet. Due in the future, today, or overdue. A task has at most one. */
  OPEN,
  ON_TIME,
  LATE,
  MISSED,
  /** A times-per-day day that ended with at least one completion. */
  CLOSED,
}

/**
 * One due date of a repeating task.
 *
 * A times-per-day entry stays [OccurrenceStatus.OPEN] all day, even once [doneCount] reaches
 * [requiredCount], so extra completions can still be counted. It is closed when the day ends.
 */
data class Occurrence(
  val dueDate: LocalDate,
  val status: OccurrenceStatus = OccurrenceStatus.OPEN,
  val doneCount: Int = 0,
  val requiredCount: Int = 1,
  val completedOn: LocalDate? = null,
  /** The database row, or 0 if it is not stored yet. */
  val id: Long = 0,
) {
  init {
    require(doneCount >= 0) { "doneCount must not be negative, was $doneCount" }
    require(requiredCount >= 1) { "requiredCount must be at least 1, was $requiredCount" }
  }

  /** How much of the entry is done, from 0.0 to 1.0. Extra completions don't count. */
  val doneFraction: Double
    get() = minOf(1.0, doneCount.toDouble() / requiredCount)
}
