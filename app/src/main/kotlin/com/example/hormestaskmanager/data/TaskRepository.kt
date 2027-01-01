package com.example.hormestaskmanager.data

import androidx.room.withTransaction
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.data.db.OccurrenceEntity
import com.example.hormestaskmanager.data.db.SkipEntity
import com.example.hormestaskmanager.data.db.StepEntity
import com.example.hormestaskmanager.data.db.TaskEntity
import com.example.hormestaskmanager.data.db.TaskWithOccurrences
import com.example.hormestaskmanager.data.db.toDomain
import com.example.hormestaskmanager.data.db.toEntity
import com.example.hormestaskmanager.domain.Change
import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.DayEditor
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.Reconciler
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.isInToday
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A deleted task with its history, kept in memory so the delete can be undone. */
class DeletedTask internal constructor(internal val row: TaskWithOccurrences)

/** A task's occurrences before a past day was changed, so the change can be undone. */
class EditedDay
internal constructor(internal val taskId: Long, internal val before: List<OccurrenceEntity>)

/** A task as it was before it was skipped, so that can be undone. */
class SkippedTask internal constructor(internal val before: TaskWithOccurrences)

/**
 * The only way to read and change tasks. Each change runs in one transaction, together with the
 * [Reconciler] changes it leads to, and leaves a repeating task with exactly one open entry.
 */
class TaskRepository(private val database: HormesDatabase, private val clock: Clock) {

  private val dao = database.taskDao()

  fun observeTasks(): Flow<List<TaskWithHistory>> =
    dao.observeAll().map { rows -> rows.map { it.toDomain() } }

  fun observeTasks(kind: TaskKind): Flow<List<TaskWithHistory>> =
    dao.observeByKind(kind).map { rows -> rows.map { it.toDomain() } }

  /** Tasks of every kind with [text] in the title or notes, by title. */
  fun search(text: String): Flow<List<TaskWithHistory>> {
    val escaped = text.trim().replace(Regex("""[\\%_]""")) { "\\" + it.value }
    return dao.search("%$escaped%").map { rows -> rows.map { it.toDomain() } }
  }

  suspend fun getTask(id: Long): TaskWithHistory? = dao.get(id)?.toDomain()

  /** Adds a task and returns its id. [startDate] is the first day a repeat rule applies. */
  suspend fun create(draft: TaskDraft, startDate: LocalDate = today()): Long =
    database.withTransaction {
      val id =
        dao.insert(
          TaskEntity(
            kind = draft.kind,
            title = draft.title.trim(),
            notes = draft.cleanNotes(),
            createdAt = clock.instant(),
            dueDate = draft.dueDate,
            completedAt = null,
            completedOn = null,
            reminderMinute = draft.reminderMinute,
            rule = draft.rule?.startingOn(startDate)?.toEntity(),
          )
        )
      saveSteps(id, emptyList(), draft)
      reconcile(id)
      id
    }

  /**
   * Saves an edited task. A changed rule keeps the history and counts from today, which also ends a
   * [skip]. A routine and a
   * Good to Do item can turn into each other, but not into a one-time task or back.
   */
  suspend fun update(id: Long, draft: TaskDraft) {
    database.withTransaction {
      reconcile(id)
      val row = requireTask(id)
      require((draft.kind == TaskKind.ONE_TIME) == (row.task.kind == TaskKind.ONE_TIME)) {
        "a ${row.task.kind} task can't become ${draft.kind}"
      }

      val oldSchedule = row.task.rule?.toDomain()
      val newSchedule =
        draft.rule?.let { rule ->
          oldSchedule?.takeIf { it == rule.startingOn(it.startDate) } ?: rule.startingOn(today())
        }

      dao.update(
        row.task.copy(
          kind = draft.kind,
          title = draft.title.trim(),
          notes = draft.cleanNotes(),
          dueDate = draft.dueDate,
          reminderMinute = draft.reminderMinute,
          rule = newSchedule?.toEntity(),
          // The place was among the tasks of the old date.
          position = row.task.position.takeIf { draft.dueDate == row.task.dueDate },
        )
      )
      saveSteps(id, row.steps, draft)
      if (newSchedule != null && newSchedule != oldSchedule) {
        endSkip(id)
        val occurrences = requireTask(id).toDomain().occurrences
        apply(id, Reconciler.replaceRule(newSchedule.rule, occurrences, today()))
      }
      reconcile(id)
    }
  }

  /** Replaces the steps [before] with those in [draft]. A step that stays keeps its tick. */
  private suspend fun saveSteps(taskId: Long, before: List<StepEntity>, draft: TaskDraft) {
    val old = before.associateBy { it.id }
    val (kept, new) =
      draft.steps
        .filter { it.text.isNotBlank() }
        .mapIndexed { position, step ->
          val row = old[step.id] ?: StepEntity(taskId = taskId, position = position, text = "")
          row.copy(position = position, text = step.text.trim())
        }
        .partition { it.id != 0L }
    val keptIds = kept.map { it.id }.toSet()
    dao.deleteSteps(before.filter { it.id !in keptIds })
    dao.updateSteps(kept)
    dao.insertSteps(new)
  }

  /** Puts one-time tasks that share a due date, or have none, in the order of [ids]. */
  suspend fun reorder(ids: List<Long>) {
    database.withTransaction {
      ids.forEachIndexed { position, id -> dao.setPosition(id, position) }
    }
  }

  /** Deletes a task and its history. Pass the result to [restore] to undo it. */
  suspend fun delete(id: Long): DeletedTask? =
    database.withTransaction {
      dao.get(id)?.let {
        dao.delete(it.task)
        DeletedTask(it)
      }
    }

  suspend fun restore(deleted: DeletedTask) {
    database.withTransaction {
      dao.insert(deleted.row.task)
      dao.insert(deleted.row.occurrences)
      dao.insertSkips(deleted.row.skips)
      dao.insertSteps(deleted.row.steps)
      reconcile(deleted.row.task.id)
    }
  }

  /** Every task as it is stored, for a backup. */
  internal suspend fun getAll(): List<TaskWithOccurrences> = dao.getAll()

  /**
   * Replaces every task with those in [backup], and brings them up to date. If that fails, the
   * current tasks stay.
   */
  suspend fun restore(backup: Backup) {
    database.withTransaction {
      dao.deleteAll()
      dao.insertTasks(backup.rows.map { it.task })
      dao.insert(backup.rows.flatMap { it.occurrences })
      dao.insertSkips(backup.rows.flatMap { it.skips })
      dao.insertSteps(backup.rows.flatMap { it.steps })
      reconcileAll()
    }
  }

  /**
   * Marks a task done, adds one to today's count for an X-times-a-day task, or adds today to the
   * week or month of a task that is done X times in one. Returns false if
   * there is nothing to complete: it is already done, or not due yet.
   */
  suspend fun complete(id: Long): Boolean =
    database.withTransaction {
      reconcile(id)
      val row = requireTask(id)
      val rule = row.task.rule?.toDomain()?.rule
      if (rule == null) {
        if (row.task.completedAt != null) return@withTransaction false
        dao.update(row.task.copy(completedAt = clock.instant(), completedOn = today()))
        return@withTransaction true
      }

      val today = today()
      val open = row.toDomain().open
      if (open == null || open.dueDate > today) return@withTransaction false
      if (rule is RepeatRule.TimesPerDay) {
        dao.update(open.copy(doneCount = open.doneCount + 1).toEntity(id))
      } else if (open.hasSpan) {
        // Once a day. More days than needed are fine.
        if (open.isDoneOn(today)) return@withTransaction false
        dao.update(open.withDay(today, true).toEntity(id))
      } else {
        val done =
          open.copy(
            status = if (open.dueDate == today) OccurrenceStatus.ON_TIME else OccurrenceStatus.LATE,
            doneCount = 1,
            completedOn = today,
          )
        dao.update(done.toEntity(id, completedAt = clock.instant()))
      }
      reconcile(id)
      true
    }

  /**
   * Reverts the most recent completion, or takes one off today's count for an X-times-a-day task.
   * Returns false if there is nothing to undo.
   */
  suspend fun undoComplete(id: Long): Boolean =
    database.withTransaction {
      reconcile(id)
      val row = requireTask(id)
      if (row.task.rule == null) {
        if (row.task.completedAt == null) return@withTransaction false
        dao.update(row.task.copy(completedAt = null, completedOn = null))
        return@withTransaction true
      }

      val history = row.toDomain()
      val open = history.open
      val rule = history.task.schedule?.rule
      if (rule is RepeatRule.TimesPerSpan) {
        if (open != null && open.isDoneOn(today())) {
          dao.update(open.withDay(today(), false).toEntity(id))
          return@withTransaction true
        }
        val changes = Reconciler.undoBeforeSpan(rule, history.occurrences, today())
        apply(id, changes)
        return@withTransaction changes.isNotEmpty()
      }
      if (open != null && open.doneCount > 0) {
        dao.update(open.copy(doneCount = open.doneCount - 1).toEntity(id))
        return@withTransaction true
      }
      val last = history.occurrences.lastOrNull { it.status != OccurrenceStatus.OPEN }
      if (last?.completedOn == null) return@withTransaction false
      // The next entry was only opened because this one was completed.
      val reopened = last.copy(status = OccurrenceStatus.OPEN, doneCount = 0, completedOn = null)
      apply(id, listOfNotNull(open?.let { Change.Delete(it) }, Change.Update(reopened)))
      reconcile(id)
      true
    }

  /**
   * Ticks a step of a task, or unticks it. Ticking the last one also completes the task, and
   * unticking one when all are ticked takes that back. Does nothing if the task isn't due yet.
   * Returns whether the task was completed.
   */
  suspend fun setStepDone(id: Long, stepId: Long, done: Boolean): Boolean =
    database.withTransaction {
      reconcile(id)
      val history = requireTask(id).toDomain()
      val today = today()
      val entry = history.shownEntry(today)
      if (entry != null && entry.dueDate > today) return@withTransaction false
      val checklist = Checklist(history.task.steps, Round.of(entry, today))
      val step = checklist.steps.firstOrNull { it.id == stepId } ?: return@withTransaction false
      if (checklist.isTicked(step) == done) return@withTransaction false

      dao.setTicked(stepId, checklist.round.day.takeIf { done }, checklist.round.count.takeIf { done })
      val taskDone = entry?.isDoneFor(today) ?: (history.task.completedAt != null)
      if (!done) {
        if (taskDone && checklist.allTicked) undoComplete(id)
        return@withTransaction false
      }
      val last = checklist.steps.all { it.id == stepId || checklist.isTicked(it) }
      last && !taskDone && complete(id)
    }

  /** Takes back the completion that ticking the last step, [stepId], led to, and unticks it. */
  suspend fun undoLastStep(id: Long, stepId: Long) {
    database.withTransaction {
      // First, because this brings back the ticks of an X-times-a-day task.
      undoComplete(id)
      setStepDone(id, stepId, false)
    }
  }

  /**
   * "Won't do": takes a task out of Today for [days] days, of which today is the first. A repeating
   * task keeps its schedule, and a one-time task is due when the days are over. Null if there is
   * nothing left to do today.
   */
  suspend fun skip(id: Long, days: Int): SkippedTask? =
    database.withTransaction {
      require(days >= 1) { "days must be at least 1, was $days" }
      reconcile(id)
      val row = requireTask(id)
      val today = today()
      val lastDay = today.plusDays(days - 1L)
      val rule = row.task.rule?.toDomain()?.rule
      if (rule == null) {
        val due = row.task.dueDate
        if (row.task.completedAt != null || due == null || due > today) return@withTransaction null
        dao.update(row.task.copy(dueDate = lastDay.plusDays(1), position = null))
        return@withTransaction SkippedTask(row)
      }
      val open = row.toDomain().open ?: return@withTransaction null
      if (!open.isInToday(today) || open.isDoneFor(today)) return@withTransaction null
      dao.insert(SkipEntity(taskId = id, firstDay = today, lastDay = lastDay))
      apply(id, Reconciler.skip(rule, open, lastDay))
      reconcile(id)
      SkippedTask(row)
    }

  suspend fun restore(skipped: SkippedTask) {
    val before = skipped.before
    val id = before.task.id
    database.withTransaction {
      val row = dao.get(id) ?: return@withTransaction
      if (row.task.rule == null) {
        dao.update(row.task.copy(dueDate = before.task.dueDate, position = before.task.position))
        return@withTransaction
      }
      row.occurrences.forEach { dao.delete(it) }
      row.skips.forEach { dao.delete(it) }
      dao.insert(before.occurrences)
      dao.insertSkips(before.skips)
      reconcile(id)
    }
  }

  /** Brings a skipped repeating task back today. */
  suspend fun bringBack(id: Long) {
    database.withTransaction {
      reconcile(id)
      endSkip(id)
      reconcile(id)
    }
  }

  /** Can leave the task without an open entry. */
  private suspend fun endSkip(id: Long) {
    val row = requireTask(id)
    val today = today()
    val current = row.skips.filter { today in it.firstDay..it.lastDay }
    if (current.isEmpty()) return
    for (skip in current) {
      if (skip.firstDay == today) dao.delete(skip)
      else dao.update(skip.copy(lastDay = today.minusDays(1)))
    }
    if (row.task.rule?.toDomain()?.rule !is RepeatRule.TimesPerSpan) {
      apply(id, Reconciler.endSkip(row.toDomain().occurrences, today))
    }
  }

  /** Records whether a repeating task was done on a past [date]. Null if the day isn't over. */
  suspend fun setDayDone(id: Long, date: LocalDate, done: Boolean): EditedDay? =
    editDay(id, date) { if (done) markDone(it, date) else markNotDone(it, date) }

  /** Sets the count of an X-times-a-day task on [date]. Null if that is after today. */
  suspend fun setDayCount(id: Long, date: LocalDate, count: Int): EditedDay? =
    database.withTransaction {
      if (date == today()) setTodayCount(id, count)
      else editDay(id, date) { setCount(it, date, count) }
    }

  /** Today's entry stays open whatever its count is, so only the count changes. */
  private suspend fun setTodayCount(id: Long, count: Int): EditedDay? {
    reconcile(id)
    val row = requireTask(id)
    val history = row.toDomain()
    val open = history.open?.takeIf { it.dueDate == today() } ?: return null
    if (history.task.schedule?.rule !is RepeatRule.TimesPerDay) return null
    dao.update(open.copy(doneCount = count).toEntity(id))
    return EditedDay(id, row.occurrences)
  }

  suspend fun restore(edited: EditedDay) {
    database.withTransaction {
      dao.get(edited.taskId)?.occurrences?.forEach { dao.delete(it) }
      dao.insert(edited.before)
      reconcile(edited.taskId)
    }
  }

  private suspend fun editDay(
    id: Long,
    date: LocalDate,
    change: DayEditor.(List<Occurrence>) -> List<Occurrence>,
  ): EditedDay? =
    database.withTransaction {
      if (date >= today()) return@withTransaction null
      reconcile(id)
      val row = requireTask(id)
      val schedule = row.task.rule?.toDomain() ?: return@withTransaction null
      val createdOn = row.task.createdAt.atZone(clock.zone).toLocalDate()
      val before = row.toDomain().occurrences
      val after = DayEditor(schedule.rule, schedule.startDate, createdOn).change(before)

      // Deletes come first, because a new entry can have the due date of a deleted one.
      val keptIds = after.map { it.id }.toSet()
      before.filter { it.id !in keptIds }.forEach { dao.delete(it.toEntity(id)) }
      // The time of day of a corrected completion isn't known, so completedAt is left empty.
      (after - before.toSet()).forEach {
        if (it.id == 0L) dao.insert(it.toEntity(id)) else dao.update(it.toEntity(id))
      }
      reconcile(id)
      EditedDay(id, row.occurrences)
    }

  /** Brings every repeating task up to date. Call it when the app starts or the date changes. */
  suspend fun reconcileAll() {
    database.withTransaction { dao.getScheduled().forEach { reconcile(it) } }
  }

  private suspend fun reconcile(id: Long) = reconcile(requireTask(id))

  private suspend fun reconcile(row: TaskWithOccurrences) {
    val schedule = row.task.rule?.toDomain() ?: return
    val history = row.toDomain()
    apply(
      row.task.id,
      Reconciler.reconcile(
        schedule.rule,
        schedule.startDate,
        history.occurrences,
        today(),
        history.skips,
      ),
    )
    val open = dao.countOpen(row.task.id)
    check(open == 1) { "task ${row.task.id} must have one open entry, found $open" }
  }

  /** Only open entries are updated or replaced, so there is never a completedAt to keep. */
  private suspend fun apply(taskId: Long, changes: List<Change>) {
    for (change in changes) {
      when (change) {
        is Change.Insert -> dao.insert(change.occurrence.toEntity(taskId))
        is Change.Update -> dao.update(change.occurrence.toEntity(taskId))
        is Change.Delete -> dao.delete(change.occurrence.toEntity(taskId))
      }
    }
  }

  private suspend fun requireTask(id: Long): TaskWithOccurrences =
    requireNotNull(dao.get(id)) { "no task with id $id" }

  private fun today(): LocalDate = LocalDate.now(clock)
}

private fun TaskDraft.cleanNotes(): String? = notes?.trim()?.ifEmpty { null }

/** Every-X-months counts its months from the start date. */
private fun RepeatRule.startingOn(date: LocalDate): Schedule =
  Schedule(if (this is RepeatRule.EveryNMonths) copy(anchor = date) else this, date)
