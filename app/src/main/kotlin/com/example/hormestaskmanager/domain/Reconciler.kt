package com.example.hormestaskmanager.domain

import java.time.LocalDate

/** A change to a task's stored occurrences. */
sealed interface Change {
  data class Insert(val occurrence: Occurrence) : Change

  data class Update(val occurrence: Occurrence) : Change

  data class Delete(val occurrence: Occurrence) : Change
}

/**
 * Brings a repeating task's occurrences up to date. The result depends only on the arguments, so it
 * can run at any time, and running it twice on the same day changes nothing the second time.
 */
object Reconciler {

  /** The most missed entries added in one run. Older ones are skipped. */
  const val MAX_BACKFILL = 366

  /**
   * Closes the open entry if a newer due date has arrived, adds a missed entry for every due date
   * in between, and makes sure there is one open entry. That entry may be due in the future.
   *
   * @param startDate the first day the rule applies: the start date, or the day it was last edited.
   */
  fun reconcile(
    rule: RepeatRule,
    startDate: LocalDate,
    occurrences: List<Occurrence>,
    today: LocalDate,
  ): List<Change> {
    val open = openEntry(occurrences)
    val changes = mutableListOf<Change>()

    var due: LocalDate
    if (open != null) {
      due = rule.nextDueAfter(open.dueDate)
      if (due > today) return emptyList()
      changes += Change.Update(open.ended())
    } else {
      due = firstDueWithoutOpenEntry(rule, startDate, occurrences)
    }

    val missed = ArrayDeque<LocalDate>()
    while (true) {
      val next = rule.nextDueAfter(due)
      if (next > today) break
      missed.addLast(due)
      if (missed.size > MAX_BACKFILL) missed.removeFirst()
      due = next
    }
    missed.mapTo(changes) {
      Change.Insert(rule.newEntry(it).copy(status = OccurrenceStatus.MISSED))
    }
    changes += Change.Insert(rule.newEntry(due))
    return changes
  }

  /**
   * Replaces the open entry after the rule was edited, counting from [today], or from the last
   * completion if the new rule does that and the date is still to come. History is kept, and
   * a day that already has a finished entry is not made due again. Call [reconcile] with the old
   * rule first, so that anything already missed is recorded.
   */
  fun replaceRule(
    newRule: RepeatRule,
    occurrences: List<Occurrence>,
    today: LocalDate,
  ): List<Change> {
    val open = openEntry(occurrences)
    val finishedDates =
      occurrences.filter { it.status != OccurrenceStatus.OPEN }.mapTo(mutableSetOf()) { it.dueDate }

    val lastDone = occurrences.mapNotNull { it.completedOn }.maxOrNull()
    val afterLastDone =
      lastDone?.takeIf { newRule.countsFromCompletion }?.let { newRule.nextDueAfter(it) }
    var due = newRule.firstDueOnOrAfter(maxOf(today, afterLastDone ?: today))
    while (due in finishedDates) due = newRule.nextDueAfter(due)

    var entry = newRule.newEntry(due)
    if (open == null) return listOf(Change.Insert(entry))
    if (open.dueDate == due) {
      // Going from 3 to 4 times a day must not lose what was already done today.
      if (newRule is RepeatRule.TimesPerDay) entry = entry.copy(doneCount = open.doneCount)
      entry = entry.copy(id = open.id)
      return if (entry == open) emptyList() else listOf(Change.Update(entry))
    }
    return listOf(Change.Delete(open), Change.Insert(entry))
  }

  private fun openEntry(occurrences: List<Occurrence>): Occurrence? {
    val open = occurrences.filter { it.status == OccurrenceStatus.OPEN }
    check(open.size <= 1) { "a task can have only one open entry, found ${open.size}" }
    return open.firstOrNull()
  }

  private fun firstDueWithoutOpenEntry(
    rule: RepeatRule,
    startDate: LocalDate,
    occurrences: List<Occurrence>,
  ): LocalDate {
    val last = occurrences.maxByOrNull { it.dueDate }
    val next = last?.let { rule.nextDueAfter(rule.countFrom(it)) }
    return if (next != null && next >= startDate) next else rule.firstDueOnOrAfter(startDate)
  }

  private fun RepeatRule.countFrom(finished: Occurrence): LocalDate =
    if (countsFromCompletion) finished.completedOn ?: finished.dueDate
    else finished.dueDate

  private fun RepeatRule.newEntry(due: LocalDate) =
    Occurrence(
      dueDate = due,
      requiredCount = if (this is RepeatRule.TimesPerDay) times else 1,
    )

  private fun Occurrence.ended(): Occurrence =
    copy(status = if (doneCount > 0) OccurrenceStatus.CLOSED else OccurrenceStatus.MISSED)
}
