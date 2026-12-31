package com.example.hormestaskmanager.domain

import java.time.LocalDate

object ScoreCalculator {

  /** How many of the latest entries count. */
  const val WINDOW = 7

  /** The average of the last [WINDOW] entries, from 0.0 to 1.0, or null if the task is new. */
  fun score(occurrences: List<Occurrence>, today: LocalDate): Double? =
    occurrences
      .sortedByDescending { it.dueDate }
      .mapNotNull { it.points(today) }
      .take(WINDOW)
      .takeIf { it.isNotEmpty() }
      ?.average()

  /** New tasks first, then the lowest score, then by title. */
  fun <T> order(score: (T) -> Double?, title: (T) -> String): Comparator<T> =
    compareBy<T, Double?>(nullsFirst()) { score(it) }
      .thenBy(String.CASE_INSENSITIVE_ORDER) { title(it) }

  /** Null means the entry doesn't count yet. */
  private fun Occurrence.points(today: LocalDate): Double? =
    when (status) {
      OccurrenceStatus.ON_TIME -> 1.0
      OccurrenceStatus.LATE -> 0.5
      OccurrenceStatus.MISSED -> 0.0
      OccurrenceStatus.CLOSED -> doneFraction
      OccurrenceStatus.SKIPPED -> null
      OccurrenceStatus.OPEN ->
        when {
          lastDay < today -> doneFraction
          dueDate <= today && doneCount >= requiredCount -> 1.0
          else -> null
        }
    }
}
