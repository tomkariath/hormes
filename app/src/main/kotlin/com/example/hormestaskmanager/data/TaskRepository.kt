package com.example.hormestaskmanager.data

import androidx.room.withTransaction
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.data.db.TaskEntity
import com.example.hormestaskmanager.data.db.TaskWithOccurrences
import com.example.hormestaskmanager.data.db.toDomain
import com.example.hormestaskmanager.data.db.toEntity
import com.example.hormestaskmanager.domain.Change
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.Reconciler
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A deleted task with its history, kept in memory so the delete can be undone. */
class DeletedTask internal constructor(internal val row: TaskWithOccurrences)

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
      reconcile(id)
      id
    }

  /**
   * Saves an edited task. A changed rule keeps the history and counts from today. The kind can't
   * change.
   */
  suspend fun update(id: Long, draft: TaskDraft) {
    database.withTransaction {
      reconcile(id)
      val row = requireTask(id)
      require(draft.kind == row.task.kind) { "the kind of a task can't change" }

      val oldSchedule = row.task.rule?.toDomain()
      val unchanged = oldSchedule != null && draft.rule?.startingOn(oldSchedule.startDate) == oldSchedule
      val newSchedule = if (unchanged) oldSchedule else draft.rule?.startingOn(today())

      dao.update(
        row.task.copy(
          title = draft.title.trim(),
          notes = draft.cleanNotes(),
          dueDate = draft.dueDate,
          reminderMinute = draft.reminderMinute,
          rule = newSchedule?.toEntity(),
          // A repeating task's completions are its occurrences.
          completedAt = row.task.completedAt.takeIf { newSchedule == null },
          completedOn = row.task.completedOn.takeIf { newSchedule == null },
        )
      )
      if (!unchanged) {
        val history = row.toDomain()
        if (newSchedule != null) {
          apply(id, Reconciler.replaceRule(newSchedule.rule, history.occurrences, today()))
        } else {
          apply(id, listOfNotNull(history.open?.let { Change.Delete(it) }))
        }
      }
      reconcile(id)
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
      reconcile(deleted.row.task.id)
    }
  }

  /**
   * Marks a task done, or adds one to today's count for an X-times-a-day task. Returns false if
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

  /** Brings every repeating task up to date. Call it when the app starts or the date changes. */
  suspend fun reconcileAll() {
    database.withTransaction { dao.getScheduled().forEach { reconcile(it) } }
  }

  private suspend fun reconcile(id: Long) = reconcile(requireTask(id))

  private suspend fun reconcile(row: TaskWithOccurrences) {
    val schedule = row.task.rule?.toDomain() ?: return
    val occurrences: List<Occurrence> = row.toDomain().occurrences
    apply(row.task.id, Reconciler.reconcile(schedule.rule, schedule.startDate, occurrences, today()))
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
