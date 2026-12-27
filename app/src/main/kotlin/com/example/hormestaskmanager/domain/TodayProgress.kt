package com.example.hormestaskmanager.domain

import java.time.LocalDate

object TodayProgress {

  /**
   * The share of today's items that is done, from 0.0 to 1.0, or null if there are none. Pass one
   * fraction per item: [Occurrence.doneFraction] for a routine, 0.0 or 1.0 for a one-time task.
   */
  fun of(doneFractions: List<Double>): Double? =
    doneFractions.takeIf { it.isNotEmpty() }?.average()
}

/** Whether the entry belongs in Today: due or overdue, or completed today. */
fun Occurrence.isInToday(today: LocalDate): Boolean =
  if (status == OccurrenceStatus.OPEN) dueDate <= today else completedOn == today
