package com.example.hormestaskmanager.domain

import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The first time after [now] that the task should remind the user, or null if there is none. It
 * reminds once per due date, at the reminder time, and not if that entry is already done.
 */
fun TaskWithHistory.nextReminderAt(now: LocalDateTime): LocalDateTime? {
  val time = task.reminderMinute?.let { LocalTime.of(it / 60, it % 60) } ?: return null
  val rule = task.schedule?.rule
  if (rule == null) {
    if (task.completedAt != null) return null
    return task.dueDate?.atTime(time)?.takeIf { it > now }
  }
  val open = open ?: return null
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
  return open?.let { it.dueDate <= today && it.doneCount < it.requiredCount } ?: false
}
