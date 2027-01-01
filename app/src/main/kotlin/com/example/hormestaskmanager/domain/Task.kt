package com.example.hormestaskmanager.domain

import java.time.Instant
import java.time.LocalDate

enum class TaskKind {
  ROUTINE,
  ONE_TIME,
  GOOD_TO_DO,
}

/** A repeat rule and the first day it applies: the start date, or the day it was last edited. */
data class Schedule(val rule: RepeatRule, val startDate: LocalDate)

data class Task(
  val id: Long,
  val kind: TaskKind,
  val title: String,
  val notes: String?,
  val createdAt: Instant,
  /** One-time tasks only. */
  val dueDate: LocalDate?,
  /** One-time tasks only. A repeating task's completions are its occurrences. */
  val completedAt: Instant?,
  val completedOn: LocalDate?,
  /** Minute of the day, 0 to 1439. */
  val reminderMinute: Int?,
  /** Null for one-time tasks only. */
  val schedule: Schedule?,
  /**
   * One-time tasks only: the place the user gave it among those with the same due date, or without
   * one. Null if it wasn't moved, and then it comes after those that were.
   */
  val position: Int? = null,
  /** The checklist, in order. Empty if the task has none. */
  val steps: List<Step> = emptyList(),
)

/** A task and its occurrences, oldest first. */
data class TaskWithHistory(
  val task: Task,
  val occurrences: List<Occurrence>,
  val skips: List<Skip> = emptyList(),
) {
  val open: Occurrence?
    get() = occurrences.firstOrNull { it.status == OccurrenceStatus.OPEN }

  /** The entry to show: the one that is due or was completed today, or else the next one. */
  fun shownEntry(today: LocalDate): Occurrence? =
    occurrences.lastOrNull { it.isInToday(today) } ?: open

  fun isSkippedOn(date: LocalDate): Boolean = skips.any { date in it }

  /** When a repeating task asks for something again, or null if that is today or earlier. */
  fun nextDue(today: LocalDate): LocalDate? {
    val from = (open ?: return null).nextDue(today) ?: today
    return generateSequence(from) { it.plusDays(1) }.first { !isSkippedOn(it) }.takeIf { it > today }
  }
}

/** What the user can enter for a task. Throws [IllegalArgumentException] if it isn't valid. */
data class TaskDraft(
  val kind: TaskKind,
  val title: String,
  val notes: String? = null,
  val dueDate: LocalDate? = null,
  val reminderMinute: Int? = null,
  /** The anchor of [RepeatRule.EveryNMonths] is replaced by the start date when it is saved. */
  val rule: RepeatRule? = null,
  /** In order. Steps with a blank text are left out when it is saved. */
  val steps: List<StepDraft> = emptyList(),
) {
  init {
    require(title.isNotBlank()) { "title must not be blank" }
    require(reminderMinute == null || reminderMinute in 0..1439) {
      "reminderMinute must be in 0..1439, was $reminderMinute"
    }
    require(dueDate == null || kind == TaskKind.ONE_TIME) { "only one-time tasks have a due date" }
    when (kind) {
      TaskKind.ROUTINE,
      TaskKind.GOOD_TO_DO -> require(rule != null) { "a $kind task needs a repeat rule" }
      TaskKind.ONE_TIME -> require(rule == null) { "a one-time task can't repeat" }
    }
  }
}
