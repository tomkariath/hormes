package com.example.hormestaskmanager.ui.editor

import com.example.hormestaskmanager.domain.RepeatRule
import java.io.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

enum class RepeatOption {
  DAILY,
  TIMES_PER_DAY,
  TIMES_PER_WEEK,
  TIMES_PER_MONTH,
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
  /** The X in X times a day, X times a week or month, every X days and every X months, as typed. */
  val count: String,
  /** Empty means no fixed day. */
  val weekdays: Set<DayOfWeek>,
  /** As typed. Blank means no fixed day, except with a [month]. */
  val dayOfMonth: String,
  /** For a yearly rule. Null means no fixed date. */
  val month: Month?,
) : Serializable {

  /** The highest [count] that [option] takes. */
  val maxCount: Int
    get() =
      when (option) {
        RepeatOption.TIMES_PER_WEEK -> RepeatRule.TimesPerWeek.MAX
        RepeatOption.TIMES_PER_MONTH -> RepeatRule.TimesPerMonth.MAX
        else -> MAX_COUNT
      }

  /** The rule, or null if something is missing or out of range. */
  fun toRule(startDate: LocalDate): RepeatRule? {
    val x = count.toIntOrNull()?.takeIf { it in 1..maxCount }
    val day = dayOfMonth.toIntOrNull()?.takeIf { it in 1..31 }
    return when (option) {
      RepeatOption.DAILY -> RepeatRule.Daily
      RepeatOption.TIMES_PER_DAY -> x?.let { RepeatRule.TimesPerDay(it) }
      RepeatOption.TIMES_PER_WEEK -> x?.let { RepeatRule.TimesPerWeek(it) }
      RepeatOption.TIMES_PER_MONTH -> x?.let { RepeatRule.TimesPerMonth(it) }
      RepeatOption.WEEKDAYS ->
        if (weekdays.isEmpty()) RepeatRule.AfterCompletion(RepeatRule.Period.WEEK)
        else RepeatRule.Weekdays(weekdays)
      RepeatOption.EVERY_N_DAYS -> x?.let { RepeatRule.EveryNDays(it) }
      RepeatOption.MONTHLY ->
        if (dayOfMonth.isBlank()) RepeatRule.AfterCompletion(RepeatRule.Period.MONTH)
        else day?.let { RepeatRule.Monthly(it) }
      RepeatOption.EVERY_N_MONTHS ->
        when {
          x == null -> null
          dayOfMonth.isBlank() -> RepeatRule.AfterCompletion(RepeatRule.Period.MONTH, x)
          else -> day?.let { RepeatRule.EveryNMonths(x, it, startDate) }
        }
      RepeatOption.YEARLY ->
        if (month == null) RepeatRule.AfterCompletion(RepeatRule.Period.YEAR)
        else day?.takeIf { it <= month.maxLength() }?.let { RepeatRule.Yearly(month, it) }
    }
  }

  companion object {
    const val MAX_COUNT = 999

    /** The form for [rule], or for a new routine. Days are optional, so they start empty. */
    fun from(rule: RepeatRule?): RuleForm {
      val base =
        RuleForm(
          option = RepeatOption.DAILY,
          count = "2",
          weekdays = emptySet(),
          dayOfMonth = "",
          month = null,
        )
      return when (rule) {
        null,
        RepeatRule.Daily -> base
        is RepeatRule.TimesPerDay ->
          base.copy(option = RepeatOption.TIMES_PER_DAY, count = rule.times.toString())
        is RepeatRule.TimesPerWeek ->
          base.copy(option = RepeatOption.TIMES_PER_WEEK, count = rule.times.toString())
        is RepeatRule.TimesPerMonth ->
          base.copy(option = RepeatOption.TIMES_PER_MONTH, count = rule.times.toString())
        is RepeatRule.Weekdays -> base.copy(option = RepeatOption.WEEKDAYS, weekdays = rule.days)
        is RepeatRule.EveryNDays ->
          base.copy(option = RepeatOption.EVERY_N_DAYS, count = rule.days.toString())
        is RepeatRule.AfterCompletion ->
          when (rule.period) {
            RepeatRule.Period.WEEK -> base.copy(option = RepeatOption.WEEKDAYS)
            RepeatRule.Period.MONTH ->
              if (rule.count == 1) base.copy(option = RepeatOption.MONTHLY)
              else base.copy(option = RepeatOption.EVERY_N_MONTHS, count = rule.count.toString())
            RepeatRule.Period.YEAR -> base.copy(option = RepeatOption.YEARLY)
          }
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
