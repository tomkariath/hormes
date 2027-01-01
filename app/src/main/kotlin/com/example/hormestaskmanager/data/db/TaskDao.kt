package com.example.hormestaskmanager.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.hormestaskmanager.domain.TaskKind
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

  @Transaction
  @Query("SELECT * FROM tasks ORDER BY createdAt, id")
  fun observeAll(): Flow<List<TaskWithOccurrences>>

  @Transaction
  @Query("SELECT * FROM tasks ORDER BY createdAt, id")
  suspend fun getAll(): List<TaskWithOccurrences>

  @Transaction
  @Query("SELECT * FROM tasks WHERE kind = :kind ORDER BY createdAt, id")
  fun observeByKind(kind: TaskKind): Flow<List<TaskWithOccurrences>>

  /** Tasks whose title or notes match a LIKE [pattern], where a backslash escapes a wildcard. */
  @Transaction
  @Query(
    "SELECT * FROM tasks WHERE title LIKE :pattern ESCAPE '\\' OR notes LIKE :pattern ESCAPE '\\' " +
      "ORDER BY title COLLATE NOCASE, id"
  )
  fun search(pattern: String): Flow<List<TaskWithOccurrences>>

  @Transaction
  @Query("SELECT * FROM tasks WHERE id = :id")
  suspend fun get(id: Long): TaskWithOccurrences?

  @Transaction
  @Query("SELECT * FROM tasks WHERE rule_type IS NOT NULL")
  suspend fun getScheduled(): List<TaskWithOccurrences>

  @Query("SELECT COUNT(*) FROM occurrences WHERE taskId = :taskId AND status = 'OPEN'")
  suspend fun countOpen(taskId: Long): Int

  @Insert suspend fun insert(task: TaskEntity): Long

  @Insert suspend fun insertTasks(tasks: List<TaskEntity>)

  @Update suspend fun update(task: TaskEntity)

  @Query("UPDATE tasks SET position = :position WHERE id = :id")
  suspend fun setPosition(id: Long, position: Int)

  @Delete suspend fun delete(task: TaskEntity)

  /** Also deletes their occurrences. */
  @Query("DELETE FROM tasks") suspend fun deleteAll()

  @Insert suspend fun insert(occurrence: OccurrenceEntity)

  @Insert suspend fun insert(occurrences: List<OccurrenceEntity>)

  @Update suspend fun update(occurrence: OccurrenceEntity)

  @Delete suspend fun delete(occurrence: OccurrenceEntity)

  @Insert suspend fun insert(skip: SkipEntity)

  @Insert suspend fun insertSkips(skips: List<SkipEntity>)

  @Update suspend fun update(skip: SkipEntity)

  @Delete suspend fun delete(skip: SkipEntity)

  @Insert suspend fun insertSteps(steps: List<StepEntity>)

  @Update suspend fun updateSteps(steps: List<StepEntity>)

  @Delete suspend fun deleteSteps(steps: List<StepEntity>)

  @Query("UPDATE steps SET tickedDay = :day, tickedCount = :count WHERE id = :id")
  suspend fun setTicked(id: Long, day: LocalDate?, count: Int?)
}
