package com.example.hormestaskmanager.domain

import java.time.LocalDate

/**
 * Corrects what was recorded for a day in the past. Each function returns the task's new
 * occurrences, where new ones have the id 0. Run the [Reconciler] afterwards, because the open entry
 * may be missing or out of date.
 */
class DayEditor(
  private val rule: RepeatRule,
  /** When the current rule started. */
  private val startDate: LocalDate,
  /** When the task was added. Nothing was due before this day. */
  private val createdOn: LocalDate,
) {

  /**
   * Records that the task was done on [date]. If nothing was due that day, this completes an earlier
   * entry late, or else adds an extra completion.
   */
  fun markDone(occurrences: List<Occurrence>, date: LocalDate): List<Occurrence> {
    if (occurrences.any { it.isDoneOn(date) }) return occurrences
    val own = occurrences.firstOrNull { it.dueDate == date && !it.isWeekly }
    if (own == null) markWeek(occurrences, date)?.let { return it }
    val earlier =
      occurrences
        .filter { it.dueDate < date }
        .maxByOrNull { it.dueDate }
        ?.takeIf {
          it.requiredCount == 1 &&
            !it.isWeekly &&
            (it.status == OccurrenceStatus.OPEN || it.status == OccurrenceStatus.MISSED)
        }
    val replaced = own ?: earlier
    if (replaced == null && rule is RepeatRule.TimesPerWeek) return occurrences + extraWeek(date)
    val done =
      (replaced ?: Occurrence(date)).copy(
        status = if (replaced == null || own != null) OccurrenceStatus.ON_TIME else OccurrenceStatus.LATE,
        doneCount = replaced?.requiredCount ?: 1,
        completedOn = date,
      )

    val result = occurrences.filter { it != replaced }.toMutableList()
    result += done
    // It was also done on a later day. Keep that day's completion as an extra one.
    val doneLater = own?.completedOn
    if (doneLater != null && result.none { it.dueDate == doneLater }) {
      result += extra(doneLater)
    }
    return result.withoutOutdatedOpen(done.dueDate)
  }

  /**
   * Adds [date] to its times-per-week entry. If that week's entry only starts later, because the task
   * was added during the week, it is extended back to [date]. Null if there is no such entry.
   */
  private fun markWeek(occurrences: List<Occurrence>, date: LocalDate): List<Occurrence>? {
    val weeks = occurrences.filter { it.isWeekly }
    val week =
      weeks.filter { it.isWeekOf(date) }.maxByOrNull { it.dueDate }
        ?: weeks
          .filter { rule is RepeatRule.TimesPerWeek && date < it.dueDate }
          .minByOrNull { it.dueDate }
          ?.takeIf { it.lastDay == date.endOfWeek() }
        ?: return null
    val done = week.copy(dueDate = minOf(week.dueDate, date)).withDay(date, true)
    val status = if (week.status == OccurrenceStatus.OPEN) week.status else OccurrenceStatus.CLOSED
    return occurrences - week + done.copy(status = status)
  }

  /** A week from before the task was added. It asks for no more than the one day. */
  private fun extraWeek(date: LocalDate) =
    Occurrence(date, OccurrenceStatus.CLOSED, doneCount = 1, weekDays = setOf(date.dayOfWeek))

  private fun unmarkWeek(week: Occurrence, date: LocalDate): Occurrence? {
    val changed = week.withDay(date, false)
    return when {
      week.status == OccurrenceStatus.OPEN || changed.doneCount > 0 -> changed
      week.lastDay < createdOn -> null
      else -> changed.copy(status = OccurrenceStatus.MISSED)
    }
  }

  /** Records that the task was not done on [date]. */
  fun markNotDone(occurrences: List<Occurrence>, date: LocalDate): List<Occurrence> =
    occurrences
      .filter { it.isDoneOn(date) }
      .fold(occurrences) { rows, entry ->
        val others = rows - entry
        when {
          entry.isWeekly -> others + listOfNotNull(unmarkWeek(entry, date))
          entry.dueDate == date && !wasDue(others, date) -> others.withoutOutdatedOpen(date)
          canReopen(others, entry) ->
            others.filter { it.status != OccurrenceStatus.OPEN } +
              entry.copy(status = OccurrenceStatus.OPEN, doneCount = 0, completedOn = null)
          else ->
            others +
              entry.copy(status = OccurrenceStatus.MISSED, doneCount = 0, completedOn = null)
        }
      }

  /** Sets the count of a times-per-day task on [date]. */
  fun setCount(occurrences: List<Occurrence>, date: LocalDate, count: Int): List<Occurrence> {
    require(count >= 0) { "count must not be negative, was $count" }
    // A week has days, not a count for one day.
    if (occurrences.any { it.isWeekly && it.dueDate == date }) return occurrences
    val own = occurrences.firstOrNull { it.dueDate == date }
    val others = occurrences.filter { it.dueDate != date }
    if (count == 0 && (own == null || date < createdOn)) return others
    val required = own?.requiredCount ?: (rule as? RepeatRule.TimesPerDay)?.times ?: 1
    val entry = own ?: Occurrence(date, requiredCount = required)
    return others +
      entry.copy(
        status = if (count > 0) OccurrenceStatus.CLOSED else OccurrenceStatus.MISSED,
        doneCount = count,
        completedOn = null,
      )
  }

  private fun extra(date: LocalDate) =
    Occurrence(date, OccurrenceStatus.ON_TIME, doneCount = 1, completedOn = date)

  /** False for an extra completion, which leaves nothing behind when it is removed. */
  private fun wasDue(others: List<Occurrence>, date: LocalDate): Boolean {
    if (date < createdOn) return false
    // From an earlier rule that isn't known any more.
    if (date < startDate) return true
    if (!rule.countsFromCompletion) return rule.firstDueOnOrAfter(date) == date
    val previous = others.filter { it.dueDate < date }.maxByOrNull { it.dueDate }
    val expected =
      previous?.let { rule.nextDueAfter(it.completedOn ?: it.dueDate) }?.takeIf { it >= startDate }
    return (expected ?: startDate) == date
  }

  /** The latest entry becomes due again, and the reconciler decides if it is overdue or missed. */
  private fun canReopen(others: List<Occurrence>, entry: Occurrence): Boolean =
    rule !is RepeatRule.TimesPerWeek &&
      entry.dueDate >= startDate &&
      others.none { it.status != OccurrenceStatus.OPEN && it.dueDate > entry.dueDate } &&
      others.none { it.status == OccurrenceStatus.OPEN && it.doneCount > 0 }

  /** If the rule counts from the latest completion, changing that one moves the next due date. */
  private fun List<Occurrence>.withoutOutdatedOpen(changed: LocalDate): List<Occurrence> {
    val isLatest = none { it.status != OccurrenceStatus.OPEN && it.dueDate > changed }
    return if (rule.countsFromCompletion && isLatest) {
      filter { it.status != OccurrenceStatus.OPEN }
    } else {
      this
    }
  }
}
