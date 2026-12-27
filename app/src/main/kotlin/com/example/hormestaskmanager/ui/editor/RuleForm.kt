package com.example.hormestaskmanager.ui.editor

import com.example.hormestaskmanager.domain.RepeatRule
import java.io.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

enum class RepeatOption {
  DAILY,
  TIMES_PER_DAY,
  WEEKDAYS,
  EVERY_N_DAYS,
  MONTHLY,
  EVERY_N_MONTHS,
  YEARLY,
}

/**
 * What is entered in the repeat picker. Every option keeps its own fields while the user switches
 * between them. Serializable so it can be saved with the screen.
 */
data class RuleForm(
  val option: RepeatOption,
  /** The X in X times a day, every X days and every X months, as typed. */
  val count: String,
  val weekdays: Set<DayOfWeek>,
  /** As typed. */
  val dayOfMonth: String,
  val month: Month,
) : Serializable {

  /** The rule, or null if something is missing or out of range. */
  fun toRule(startDate: LocalDate): RepeatRule? {
    val x = count.toIntOrNull()?.takeIf { it in 1..MAX_COUNT }
    val day = dayOfMonth.toIntOrNull()?.takeIf { it in 1..31 }
    return when (option) {
      RepeatOption.DAILY -> RepeatRule.Daily
      RepeatOption.TIMES_PER_DAY -> x?.let { RepeatRule.TimesPerDay(it) }
      RepeatOption.WEEKDAYS ->
        weekdays.takeIf { it.isNotEmpty() }?.let { RepeatRule.Weekdays(it) }
      RepeatOption.EVERY_N_DAYS -> x?.let { RepeatRule.EveryNDays(it) }
      RepeatOption.MONTHLY -> day?.let { RepeatRule.Monthly(it) }
      RepeatOption.EVERY_N_MONTHS ->
        if (x != null && day != null) RepeatRule.EveryNMonths(x, day, startDate) else null
      RepeatOption.YEARLY ->
        day?.takeIf { it <= month.maxLength() }?.let { RepeatRule.Yearly(month, it) }
    }
  }

  companion object {
    const val MAX_COUNT = 999

    /** The form for [rule], or for a new routine. Unused fields default to [today]'s values. */
    fun from(rule: RepeatRule?, today: LocalDate): RuleForm {
      val base =
        RuleForm(
          option = RepeatOption.DAILY,
          count = "2",
          weekdays = setOf(today.dayOfWeek),
          dayOfMonth = today.dayOfMonth.toString(),
          month = today.month,
        )
      return when (rule) {
        null,
        RepeatRule.Daily -> base
        is RepeatRule.TimesPerDay ->
          base.copy(option = RepeatOption.TIMES_PER_DAY, count = rule.times.toString())
        is RepeatRule.Weekdays -> base.copy(option = RepeatOption.WEEKDAYS, weekdays = rule.days)
        is RepeatRule.EveryNDays ->
          base.copy(option = RepeatOption.EVERY_N_DAYS, count = rule.days.toString())
        is RepeatRule.Monthly ->
          base.copy(option = RepeatOption.MONTHLY, dayOfMonth = rule.dayOfMonth.toString())
        is RepeatRule.EveryNMonths ->
          base.copy(
            option = RepeatOption.EVERY_N_MONTHS,
            count = rule.months.toString(),
            dayOfMonth = rule.dayOfMonth.toString(),
          )
        is RepeatRule.Yearly ->
          base.copy(
            option = RepeatOption.YEARLY,
            dayOfMonth = rule.dayOfMonth.toString(),
            month = rule.month,
          )
      }
    }
  }
}
