package com.example.hormestaskmanager.domain

import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The first time after [now] that the task should remind the user, or null if there is none. It
 * reminds once per due date, at the reminder time, and not if that entry is already done. X times a
 * week or month has no due dates of its own, so it reminds on each day that it shows on Today. It
 * never reminds on a skipped day.
 */
fun TaskWithHistory.nextReminderAt(now: LocalDateTime): LocalDateTime? {
  val time = task.reminderMinute?.let { LocalTime.of(it / 60, it % 60) } ?: return null
  val rule = task.schedule?.rule
  if (rule == null) {
    if (task.completedAt != null) return null
    return task.dueDate?.atTime(time)?.takeIf { it > now }
  }
  val open = open ?: return null
  if (open.hasSpan) {
    // Every day until the full count is reached, then again from the next week or month.
    val full = open.doneCount >= open.requiredCount
    return generateSequence(maxOf(now.toLocalDate(), open.dueDate)) { it.plusDays(1) }
      .first { it.atTime(time) > now && !isSkippedOn(it) && (it > open.lastDay || (!full && !open.isDoneOn(it))) }
      .atTime(time)
  }
  var due = if (open.doneCount < open.requiredCount) open.dueDate else rule.nextDueAfter(open.dueDate)
  // If the entry is never done, the next one is due on the date that follows.
  while (due.atTime(time) <= now) due = rule.nextDueAfter(due)
  return due.atTime(time)
}

/** Whether a reminder still makes sense on [now]'s date: the task is due or overdue, and not done. */
fun TaskWithHistory.needsReminder(now: LocalDateTime): Boolean {
  if (task.reminderMinute == null) return false
  val today = now.toLocalDate()
  if (task.schedule == null) {
    return task.completedAt == null && task.dueDate != null && task.dueDate <= today
  }
  return open?.let { it.isInToday(today) && !it.isDoneFor(today) } ?: false
}
