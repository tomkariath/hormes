package com.example.hormestaskmanager.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * How much of Today was done at the end of each day. It is worked out from the tasks as they are now,
 * so correcting a past day changes it, and a deleted task no longer counts.
 */
class ProgressHistory(
  tasks: List<TaskWithHistory>,
  val today: LocalDate,
  zone: ZoneId,
) {
  private class Item(val task: TaskWithHistory, val createdOn: LocalDate)

  // Good to Do items are never part of Today.
  private val items =
    tasks
      .filter { it.task.kind != TaskKind.GOOD_TO_DO }
      .map { Item(it, it.task.createdAt.atZone(zone).toLocalDate()) }

  /** The first day that something was in Today, or [today] if there is none before it. */
  val firstDay: LocalDate =
    items
      .mapNotNull { item ->
        val due = item.task.task.dueDate ?: item.task.occurrences.minOfOrNull { it.dueDate }
        due?.let { maxOf(it, item.createdOn) }
      }
      .filter { it <= today }
      .minOrNull() ?: today

  /** From 0.0 to 1.0, or null if nothing was due on [date]. */
  fun on(date: LocalDate): Double? {
    if (date > today) return null
    return TodayProgress.of(
      items.filter { it.createdOn <= date }.mapNotNull { it.task.fractionOn(date) }
    )
  }

  fun days(month: YearMonth): List<ProgressDay> =
    (1..month.lengthOfMonth()).map { month.atDay(it) }.map { ProgressDay(it, on(it)) }

  /**
   * The average of the last [days] days before today, which isn't over yet. Days on which nothing
   * was due are left out. Null if there are no others.
   */
  fun average(days: Int): Double? =
    (1..days)
      .map { today.minusDays(it.toLong()) }
      .mapNotNull { on(it) }
      .takeIf { it.isNotEmpty() }
      ?.average()
}

data class ProgressDay(val date: LocalDate, val progress: Double?)

/** How much of the task was done on [date], or null if it wasn't in Today then. */
private fun TaskWithHistory.fractionOn(date: LocalDate): Double? {
  if (task.schedule == null) {
    val due = task.dueDate ?: return null
    val done = task.completedOn
    return when {
      due > date || (done != null && done < date) -> null
      done == date -> 1.0
      else -> 0.0
    }
  }
  if (isSkippedOn(date)) {
    // It wasn't in Today, unless it was done anyway or the day was corrected later.
    if (occurrences.any { it.isDoneOn(date) }) return 1.0
    return occurrences
      .firstOrNull { it.dueDate == date && it.status == OccurrenceStatus.CLOSED && !it.hasSpan }
      ?.doneFraction
  }
  // Like on Today, the latest entry decides if there are two.
  return occurrences.indices.reversed().firstNotNullOfOrNull { index ->
    // An entry that isn't done stays until the next one is due.
    val replacedOn = occurrences.getOrNull(index + 1)?.dueDate
    val entry = occurrences[index]
    // A skipped entry was in Today only until the day it was skipped.
    val skippedOn =
      if (entry.status == OccurrenceStatus.SKIPPED) {
        skips.filter { it.lastDay >= entry.dueDate }.minOfOrNull { it.firstDay }
      } else null
    val left = skippedOn != null && date >= skippedOn
    entry.fractionOn(date, isCurrent = !left && (replacedOn == null || date < replacedOn))
  }
}

private fun Occurrence.fractionOn(date: LocalDate, isCurrent: Boolean): Double? {
  if (isDoneOn(date)) return 1.0
  if (date < dueDate || !isCurrent) return null
  if (hasSpan) {
    val before = doneOn.count { it < date }
    return if (date <= lastDay && before < requiredCount) 0.0 else null
  }
  if (date == dueDate) return if (completedOn == null) doneFraction else 0.0
  val doneOn = completedOn ?: dueDate.takeIf { doneCount >= requiredCount }
  return if (doneOn == null || date < doneOn) 0.0 else null
}
