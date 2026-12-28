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
    position = position,
  )

fun OccurrenceEntity.toDomain() =
  Occurrence(
    dueDate = dueDate,
    status = status,
    doneCount = doneCount,
    requiredCount = requiredCount,
    completedOn = completedOn,
    id = id,
    weekDays = doneWeekdays?.toDays(),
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
    doneWeekdays = weekDays?.toMask(),
  )

fun Schedule.toEntity(): RepeatRuleEntity {
  val base = RepeatRuleEntity(type = RuleType.DAILY, anchorDate = startDate)
  return when (val rule = rule) {
    RepeatRule.Daily -> base
    is RepeatRule.TimesPerDay -> base.copy(type = RuleType.TIMES_PER_DAY, interval = rule.times)
    is RepeatRule.TimesPerWeek -> base.copy(type = RuleType.TIMES_PER_WEEK, interval = rule.times)
    is RepeatRule.Weekdays -> base.copy(type = RuleType.WEEKDAYS, weekdays = rule.days.toMask())
    is RepeatRule.EveryNDays -> base.copy(type = RuleType.EVERY_N_DAYS, interval = rule.days)
    is RepeatRule.AfterCompletion ->
      when (rule.period) {
        RepeatRule.Period.WEEK -> base.copy(type = RuleType.WEEKDAYS)
        RepeatRule.Period.MONTH ->
          if (rule.count == 1) base.copy(type = RuleType.MONTHLY)
          else base.copy(type = RuleType.EVERY_N_MONTHS, interval = rule.count)
        RepeatRule.Period.YEAR -> base.copy(type = RuleType.YEARLY)
      }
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
  val rule =
    when (type) {
      RuleType.DAILY -> RepeatRule.Daily
      RuleType.TIMES_PER_DAY -> RepeatRule.TimesPerDay(interval)
      RuleType.TIMES_PER_WEEK -> RepeatRule.TimesPerWeek(interval)
      RuleType.WEEKDAYS ->
        if (weekdays == 0) RepeatRule.AfterCompletion(RepeatRule.Period.WEEK)
        else RepeatRule.Weekdays(weekdays.toDays())
      RuleType.EVERY_N_DAYS -> RepeatRule.EveryNDays(interval)
      RuleType.MONTHLY ->
        dayOfMonth?.let { RepeatRule.Monthly(it) }
          ?: RepeatRule.AfterCompletion(RepeatRule.Period.MONTH)
      RuleType.EVERY_N_MONTHS ->
        dayOfMonth?.let { RepeatRule.EveryNMonths(interval, it, anchorDate) }
          ?: RepeatRule.AfterCompletion(RepeatRule.Period.MONTH, interval)
      RuleType.YEARLY ->
        if (month == null || dayOfMonth == null) {
          RepeatRule.AfterCompletion(RepeatRule.Period.YEAR)
        } else {
          RepeatRule.Yearly(Month.of(month), dayOfMonth)
        }
    }
  return Schedule(rule, anchorDate)
}

private fun Set<DayOfWeek>.toMask(): Int = fold(0) { mask, day -> mask or (1 shl day.ordinal) }

private fun Int.toDays(): Set<DayOfWeek> =
  DayOfWeek.entries.filterTo(mutableSetOf()) { this and (1 shl it.ordinal) != 0 }
