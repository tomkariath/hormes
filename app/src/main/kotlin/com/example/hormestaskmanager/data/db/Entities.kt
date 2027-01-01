package com.example.hormestaskmanager.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.TaskKind
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "tasks")
data class TaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val kind: TaskKind,
  val title: String,
  val notes: String?,
  val createdAt: Instant,
  val dueDate: LocalDate?,
  val completedAt: Instant?,
  val completedOn: LocalDate?,
  val reminderMinute: Int?,
  @Embedded(prefix = "rule_") val rule: RepeatRuleEntity?,
  /** See [com.example.hormestaskmanager.domain.Task.position]. */
  val position: Int? = null,
)

enum class RuleType {
  DAILY,
  TIMES_PER_DAY,
  WEEKDAYS,
  EVERY_N_DAYS,
  MONTHLY,
  EVERY_N_MONTHS,
  YEARLY,
  TIMES_PER_WEEK,
  TIMES_PER_MONTH,
}

data class RepeatRuleEntity(
  val type: RuleType,
  /** The X in X times a day, X times a week or month, every X days and every X months. Otherwise 1. */
  val interval: Int = 1,
  /** Bitmask: Monday is bit 0, Sunday is bit 6. A WEEKDAYS rule with 0 has no fixed day. */
  val weekdays: Int = 0,
  /** Null in a MONTHLY, EVERY_N_MONTHS or YEARLY rule means that it has no fixed day. */
  val dayOfMonth: Int? = null,
  val month: Int? = null,
  val anchorDate: LocalDate,
)

@Entity(
  tableName = "occurrences",
  foreignKeys =
    [
      ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["taskId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  // Also serves as the index on taskId.
  indices = [Index("taskId", "dueDate", unique = true)],
)
data class OccurrenceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val dueDate: LocalDate,
  val status: OccurrenceStatus,
  val doneCount: Int,
  val requiredCount: Int,
  val completedAt: Instant?,
  val completedOn: LocalDate?,
  /** The days done in an X-times-a-week entry, as a bitmask like the rule's. Otherwise null. */
  val doneWeekdays: Int? = null,
  /** The days done in an X-times-a-month entry. Bitmask: the 1st is bit 0. Otherwise null. */
  val doneMonthDays: Int? = null,
)

/** See [com.example.hormestaskmanager.domain.Skip]. */
@Entity(
  tableName = "skips",
  foreignKeys =
    [
      ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["taskId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("taskId")],
)
data class SkipEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val firstDay: LocalDate,
  val lastDay: LocalDate,
)

/** See [com.example.hormestaskmanager.domain.Step]. */
@Entity(
  tableName = "steps",
  foreignKeys =
    [
      ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["taskId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("taskId")],
)
data class StepEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val position: Int,
  val text: String,
  /** The [com.example.hormestaskmanager.domain.Round] it was last ticked for. Both null if none. */
  val tickedDay: LocalDate? = null,
  val tickedCount: Int? = null,
)

/** The app's settings, in one row. Without the row, every setting has its default. */
@Entity(tableName = "settings")
data class SettingsEntity(@PrimaryKey val id: Int = 1, val appLock: Boolean)

data class TaskWithOccurrences(
  @Embedded val task: TaskEntity,
  @Relation(parentColumn = "id", entityColumn = "taskId")
  val occurrences: List<OccurrenceEntity>,
  @Relation(parentColumn = "id", entityColumn = "taskId") val skips: List<SkipEntity>,
  @Relation(parentColumn = "id", entityColumn = "taskId") val steps: List<StepEntity>,
)
