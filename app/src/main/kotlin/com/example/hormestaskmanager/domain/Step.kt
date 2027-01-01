package com.example.hormestaskmanager.domain

import java.time.LocalDate

/** One line of a task's checklist. */
data class Step(
  val id: Long,
  val text: String,
  /** What it was last ticked for. It is only ticked now if that is the task's current [Round]. */
  val tickedFor: Round? = null,
)

/**
 * One time through a checklist. A repeating task gets a new round for each due date, for each day of
 * an X-times-a-week or month entry, and for each count of an X-times-a-day entry. So the ticks clear
 * without anything being stored, and taking back a completion brings them back.
 */
data class Round(val day: LocalDate, val count: Int = 0) {
  companion object {
    /** The only round of a one-time task. */
    val ONCE = Round(LocalDate.ofEpochDay(0))

    /** The round of the [entry] that is shown [today]. One-time tasks have no entry. */
    fun of(entry: Occurrence?, today: LocalDate): Round =
      when {
        entry == null -> ONCE
        entry.hasSpan -> Round(today)
        // The last count keeps its ticks for the rest of the day.
        else -> Round(entry.dueDate, minOf(entry.doneCount, entry.requiredCount - 1))
      }
  }
}

/** A task's steps as they are in one [round]. */
data class Checklist(val steps: List<Step>, val round: Round) {
  val doneCount: Int
    get() = steps.count(::isTicked)

  val allTicked: Boolean
    get() = steps.isNotEmpty() && steps.all(::isTicked)

  fun isTicked(step: Step): Boolean = step.tickedFor == round
}

/** A step as entered in the editor. [id] is null for a new one. */
data class StepDraft(val text: String, val id: Long? = null)
