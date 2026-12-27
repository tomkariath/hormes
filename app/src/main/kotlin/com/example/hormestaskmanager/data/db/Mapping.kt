package com.example.hormestaskmanager.data.db

import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.DayOfWeek
import java.time.Instant
import java.time.Month

fun TaskWithOccurrences.toDomain() =
  TaskWithHistory(task.toDomain(), occurrences.map { it.toDomain() }.sortedBy { it.dueDate })

fun TaskEntity.toDomain() =
  Task(
    id = id,
    kind = kind,
    title = title,
    notes = notes,
    createdAt = createdAt,
    dueDate = dueDate,
    completedAt = completedAt,
    completedOn = completedOn,
    reminderMinute = reminderMinute,
    schedule = rule?.toDomain(),
  )

fun OccurrenceEntity.toDomain() =
  Occurrence(
    dueDate = dueDate,
    status = status,
    doneCount = doneCount,
    requiredCount = requiredCount,
    completedOn = completedOn,
    id = id,
  )

fun Occurrence.toEntity(taskId: Long, completedAt: Instant? = null) =
  OccurrenceEntity(
    id = id,
    taskId = taskId,
    dueDate = dueDate,
    status = status,
    doneCount = doneCount,
    requiredCount = requiredCount,
    completedAt = completedAt,
    completedOn = completedOn,
  )

fun Schedule.toEntity(): RepeatRuleEntity {
  val base = RepeatRuleEntity(type = RuleType.DAILY, anchorDate = startDate)
  return when (val rule = rule) {
    RepeatRule.Daily -> base
    is RepeatRule.TimesPerDay -> base.copy(type = RuleType.TIMES_PER_DAY, interval = rule.times)
    is RepeatRule.Weekdays -> base.copy(type = RuleType.WEEKDAYS, weekdays = rule.days.toMask())
    is RepeatRule.Weekly -> base.copy(type = RuleType.WEEKLY, weekdays = setOf(rule.day).toMask())
    is RepeatRule.EveryNDays -> base.copy(type = RuleType.EVERY_N_DAYS, interval = rule.days)
    is RepeatRule.Monthly -> base.copy(type = RuleType.MONTHLY, dayOfMonth = rule.dayOfMonth)
    is RepeatRule.EveryNMonths ->
      base.copy(
        type = RuleType.EVERY_N_MONTHS,
        interval = rule.months,
        dayOfMonth = rule.dayOfMonth,
      )
    is RepeatRule.Yearly ->
      base.copy(
        type = RuleType.YEARLY,
        dayOfMonth = rule.dayOfMonth,
        month = rule.month.value,
      )
  }
}

fun RepeatRuleEntity.toDomain(): Schedule {
  fun <T : Any> T?.orMissing(column: String): T =
    requireNotNull(this) { "a $type rule needs $column" }
  val rule =
    when (type) {
      RuleType.DAILY -> RepeatRule.Daily
      RuleType.TIMES_PER_DAY -> RepeatRule.TimesPerDay(interval)
      RuleType.WEEKDAYS -> RepeatRule.Weekdays(weekdays.toDays())
      RuleType.WEEKLY -> RepeatRule.Weekly(weekdays.toDays().single())
      RuleType.EVERY_N_DAYS -> RepeatRule.EveryNDays(interval)
      RuleType.MONTHLY -> RepeatRule.Monthly(dayOfMonth.orMissing("dayOfMonth"))
      RuleType.EVERY_N_MONTHS ->
        RepeatRule.EveryNMonths(interval, dayOfMonth.orMissing("dayOfMonth"), anchorDate)
      RuleType.YEARLY ->
        RepeatRule.Yearly(Month.of(month.orMissing("month")), dayOfMonth.orMissing("dayOfMonth"))
    }
  return Schedule(rule, anchorDate)
}

private fun Set<DayOfWeek>.toMask(): Int = fold(0) { mask, day -> mask or (1 shl day.ordinal) }

private fun Int.toDays(): Set<DayOfWeek> =
  DayOfWeek.entries.filterTo(mutableSetOf()) { this and (1 shl it.ordinal) != 0 }
