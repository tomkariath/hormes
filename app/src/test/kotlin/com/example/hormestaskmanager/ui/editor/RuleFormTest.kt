package com.example.hormestaskmanager.ui.editor

import com.example.hormestaskmanager.domain.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleFormTest {

  /** A Wednesday. */
  private val today = LocalDate.parse("2027-01-20")
  private val new = RuleForm.from(null, today)

  @Test
  fun everyRule_survivesTheRoundTrip() {
    val rules =
      listOf(
        RepeatRule.Daily,
        RepeatRule.TimesPerDay(3),
        RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
        RepeatRule.EveryNDays(10),
        RepeatRule.Monthly(31),
        RepeatRule.EveryNMonths(3, 15, today),
        RepeatRule.Yearly(Month.FEBRUARY, 29),
      )
    val forms = rules.map { RuleForm.from(it, today) }
    assertEquals(RepeatOption.entries, forms.map { it.option })
    assertEquals(rules, forms.map { it.toRule(today) })
  }

  @Test
  fun newForm_defaultsToToday_andEveryOptionIsValid() {
    assertEquals(RepeatRule.Daily, new.toRule(today))
    val rules = RepeatOption.entries.map { new.copy(option = it).toRule(today) }
    assertEquals(RepeatRule.Weekdays(setOf(DayOfWeek.WEDNESDAY)), rules[RepeatOption.WEEKDAYS.ordinal])
    assertEquals(RepeatRule.Yearly(Month.JANUARY, 20), rules[RepeatOption.YEARLY.ordinal])
    assertEquals(0, rules.count { it == null })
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
    for (day in listOf("", "0", "32")) {
      assertNull(rule(RepeatOption.MONTHLY) { copy(dayOfMonth = day) })
    }
    assertNull(rule(RepeatOption.WEEKDAYS) { copy(weekdays = emptySet()) })
    assertNull(rule(RepeatOption.YEARLY) { copy(month = Month.APRIL, dayOfMonth = "31") })
  }
}
