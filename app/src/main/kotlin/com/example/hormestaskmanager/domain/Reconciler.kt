package com.example.hormestaskmanager.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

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
    if (open != null && open.spans(today)) {
      if (newRule is RepeatRule.TimesPerSpan && newRule.span == open.span) {
        val target = newRule.newEntry(open.dueDate).requiredCount
        return if (target == open.requiredCount) emptyList()
        else listOf(Change.Update(open.copy(requiredCount = target)))
      }
      if (open.doneCount > 0) {
        // The week or month ends early. It counts as what was done, because the rest of it never came.
        val ended = open.copy(status = OccurrenceStatus.CLOSED, requiredCount = open.doneCount)
        val others = occurrences.filter { it != open } + ended
        return listOf(Change.Update(ended)) + replaceRule(newRule, others, today)
      }
    }
    val finished = occurrences.filter { it.status != OccurrenceStatus.OPEN }
    val finishedDates = finished.flatMapTo(mutableSetOf()) { it.doneOn + it.dueDate }

    val lastDone = finished.flatMap { it.doneOn + listOfNotNull(it.completedOn) }.maxOrNull()
    val afterLastDone =
      lastDone?.takeIf { newRule.countsFromCompletion }?.let { newRule.nextDueAfter(it) }
    var due = newRule.firstDueOnOrAfter(maxOf(today, afterLastDone ?: today))
    while (due in finishedDates) {
      due =
        if (newRule.countsFromCompletion) newRule.nextDueAfter(due)
        // A week or month can start on any day, so this is not always its next due date.
        else newRule.firstDueOnOrAfter(due.plusDays(1))
    }

    var entry = newRule.newEntry(due)
    if (open == null) return listOf(Change.Insert(entry))
    if (open.dueDate == due) {
      // Going from 3 to 4 times a day must not lose what was already done today.
      if (newRule is RepeatRule.TimesPerDay) entry = entry.copy(doneCount = open.doneCount)
      if (newRule is RepeatRule.TimesPerSpan && open.doneCount > 0) entry = entry.withDay(due, true)
      entry = entry.copy(id = open.id)
      return if (entry == open) emptyList() else listOf(Change.Update(entry))
    }
    return listOf(Change.Delete(open), Change.Insert(entry))
  }

  /**
   * Takes back a completion from [today] that was made before the task became X times a week or
   * month, on the same day. The week or month then starts today instead of tomorrow. Empty if there is nothing to take back.
   */
  fun undoBeforeSpan(
    rule: RepeatRule.TimesPerSpan,
    occurrences: List<Occurrence>,
    today: LocalDate,
  ): List<Change> {
    val open = openEntry(occurrences) ?: return emptyList()
    val last = occurrences.lastOrNull { !it.hasSpan && it.completedOn == today }
    if (last == null || open.dueDate <= today) return emptyList()
    val undone =
      if (last.dueDate == today) Change.Delete(last)
      else
        Change.Update(
          last.copy(status = OccurrenceStatus.MISSED, doneCount = 0, completedOn = null)
        )
    return listOf(Change.Delete(open), undone, Change.Insert(rule.newEntry(today)))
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
      requiredCount =
        when (this) {
          is RepeatRule.TimesPerDay -> times
          // A week or month that starts late can't ask for more days than it has.
          is RepeatRule.TimesPerSpan ->
            minOf(times, ChronoUnit.DAYS.between(due, span.lastDay(due)).toInt() + 1)
          else -> 1
        },
      span = (this as? RepeatRule.TimesPerSpan)?.span,
    )

  private fun Occurrence.ended(): Occurrence =
    copy(status = if (doneCount > 0) OccurrenceStatus.CLOSED else OccurrenceStatus.MISSED)
}
