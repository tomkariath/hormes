package com.example.hormestaskmanager.ui.editor

import com.example.hormestaskmanager.domain.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleFormTest {

  private val today = LocalDate.parse("2027-01-20")
  private val new = RuleForm.from(null)

  @Test
  fun everyRule_survivesTheRoundTrip() {
    val rules =
      listOf(
        RepeatRule.Daily,
        RepeatRule.TimesPerDay(3),
        RepeatRule.TimesPerWeek(3),
        RepeatRule.TimesPerMonth(31),
        RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
        RepeatRule.EveryNDays(10),
        RepeatRule.Monthly(31),
        RepeatRule.EveryNMonths(3, 15, today),
        RepeatRule.Yearly(Month.FEBRUARY, 29),
      )
    val forms = rules.map { RuleForm.from(it) }
    assertEquals(RepeatOption.entries, forms.map { it.option })
    assertEquals(rules, forms.map { it.toRule(today) })
  }

  @Test
  fun withoutADay_countsFromTheCompletion_andSurvivesTheRoundTrip() {
    val options =
      listOf(
        RepeatOption.WEEKDAYS,
        RepeatOption.MONTHLY,
        RepeatOption.EVERY_N_MONTHS,
        RepeatOption.YEARLY,
      )
    val rules =
      listOf(
        RepeatRule.AfterCompletion(RepeatRule.Period.WEEK),
        RepeatRule.AfterCompletion(RepeatRule.Period.MONTH),
        RepeatRule.AfterCompletion(RepeatRule.Period.MONTH, 2),
        RepeatRule.AfterCompletion(RepeatRule.Period.YEAR),
      )
    assertEquals(rules, options.map { new.copy(option = it).toRule(today) })
    assertEquals(options, rules.map { RuleForm.from(it).option })
    assertEquals(rules, rules.map { RuleForm.from(it).toRule(today) })
  }

  @Test
  fun newForm_isDaily_andEveryOptionIsValid() {
    assertEquals(RepeatRule.Daily, new.toRule(today))
    assertEquals(0, RepeatOption.entries.count { new.copy(option = it).toRule(today) == null })
  }

  @Test
  fun invalidInput_isNoRule() {
    fun rule(option: RepeatOption, change: RuleForm.() -> RuleForm) =
      new.copy(option = option).change().toRule(today)
    for (count in listOf("", "0", "1000", "x")) {
      assertNull(rule(RepeatOption.TIMES_PER_DAY) { copy(count = count) })
      assertNull(rule(RepeatOption.EVERY_N_DAYS) { copy(count = count) })
      assertNull(rule(RepeatOption.EVERY_N_MONTHS) { copy(count = count) })
    }
    assertNull(rule(RepeatOption.TIMES_PER_WEEK) { copy(count = "0") })
    assertNull(rule(RepeatOption.TIMES_PER_WEEK) { copy(count = "8") })
    assertNull(rule(RepeatOption.TIMES_PER_MONTH) { copy(count = "32") })
    for (day in listOf("0", "32")) {
      assertNull(rule(RepeatOption.MONTHLY) { copy(dayOfMonth = day) })
    }
    assertNull(rule(RepeatOption.YEARLY) { copy(month = Month.APRIL, dayOfMonth = "") })
    assertNull(rule(RepeatOption.YEARLY) { copy(month = Month.APRIL, dayOfMonth = "31") })
  }
}
