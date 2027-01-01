package com.example.hormestaskmanager.data.db

import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.Schedule
import com.example.hormestaskmanager.domain.Skip
import com.example.hormestaskmanager.domain.Span
import com.example.hormestaskmanager.domain.Step
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.withSkips
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month

fun TaskWithOccurrences.toDomain(): TaskWithHistory {
  val skips = skips.map { Skip(it.firstDay, it.lastDay) }.sortedBy { it.firstDay }
  return TaskWithHistory(
    task = task.toDomain(steps.sortedBy { it.position }.map { it.toDomain() }),
    occurrences = occurrences.map { it.toDomain().withSkips(skips) }.sortedBy { it.dueDate },
    skips = skips,
  )
}

fun StepEntity.toDomain() =
  Step(
    id = id,
    text = text,
    tickedFor = if (tickedDay == null) null else Round(tickedDay, tickedCount ?: 0),
  )

fun TaskEntity.toDomain(steps: List<Step> = emptyList()) =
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
    steps = steps,
  )

fun OccurrenceEntity.toDomain() =
  Occurrence(
    dueDate = dueDate,
    status = status,
    doneCount = doneCount,
    requiredCount = requiredCount,
    completedOn = completedOn,
    id = id,
    span =
      when {
        doneWeekdays != null -> Span.WEEK
        doneMonthDays != null -> Span.MONTH
        else -> null
      },
    doneOn =
      when {
        doneWeekdays != null -> {
          val saturday = Span.WEEK.lastDay(dueDate)
          doneWeekdays.toDays().mapTo(mutableSetOf()) { day ->
            saturday.minusDays(Math.floorMod(DayOfWeek.SATURDAY.value - day.value, 7).toLong())
          }
        }
        doneMonthDays != null -> doneMonthDays.toDates(dueDate)
        else -> emptySet()
      },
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
    doneWeekdays = if (span == Span.WEEK) doneOn.mapTo(mutableSetOf()) { it.dayOfWeek }.toMask() else null,
    doneMonthDays =
      if (span == Span.MONTH) doneOn.fold(0) { mask, date -> mask or (1 shl (date.dayOfMonth - 1)) }
      else null,
  )

fun Schedule.toEntity(): RepeatRuleEntity {
  val base = RepeatRuleEntity(type = RuleType.DAILY, anchorDate = startDate)
  return when (val rule = rule) {
    RepeatRule.Daily -> base
    is RepeatRule.TimesPerDay -> base.copy(type = RuleType.TIMES_PER_DAY, interval = rule.times)
    is RepeatRule.TimesPerWeek -> base.copy(type = RuleType.TIMES_PER_WEEK, interval = rule.times)
    is RepeatRule.TimesPerMonth -> base.copy(type = RuleType.TIMES_PER_MONTH, interval = rule.times)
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
      RuleType.TIMES_PER_MONTH -> RepeatRule.TimesPerMonth(interval)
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

/** The dates in the month of [first] whose bits are set. */
private fun Int.toDates(first: LocalDate): Set<LocalDate> =
  (1..first.lengthOfMonth()).filter { this and (1 shl (it - 1)) != 0 }.mapTo(mutableSetOf()) { first.withDayOfMonth(it) }
