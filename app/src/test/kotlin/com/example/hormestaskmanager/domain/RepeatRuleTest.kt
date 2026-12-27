package com.example.hormestaskmanager.domain

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RepeatRuleTest {

  private fun d(text: String): LocalDate = LocalDate.parse(text)

  /** The first due date on or after [start], then [count] - 1 more via nextDueAfter. */
  private fun RepeatRule.series(start: String, count: Int): List<LocalDate> =
    generateSequence(firstDueOnOrAfter(d(start))) { nextDueAfter(it) }.take(count).toList()

  @Test
  fun daily_isDueEveryDay() {
    assertEquals(d("2027-03-10"), RepeatRule.Daily.firstDueOnOrAfter(d("2027-03-10")))
    assertEquals(d("2027-03-11"), RepeatRule.Daily.nextDueAfter(d("2027-03-10")))
    assertEquals(d("2027-03-01"), RepeatRule.Daily.nextDueAfter(d("2027-02-28")))
  }

  @Test
  fun timesPerDay_isDueEveryDay() {
    val rule = RepeatRule.TimesPerDay(3)
    assertEquals(d("2027-03-10"), rule.firstDueOnOrAfter(d("2027-03-10")))
    assertEquals(d("2027-03-11"), rule.nextDueAfter(d("2027-03-10")))
  }

  @Test
  fun weekdays_monWedFri_fromSaturday_isMonday() {
    val rule = RepeatRule.Weekdays(setOf(MONDAY, WEDNESDAY, FRIDAY))
    // 2027-01-02 is a Saturday.
    assertEquals(d("2027-01-04"), rule.firstDueOnOrAfter(d("2027-01-02")))
    assertEquals(
      listOf("2027-01-04", "2027-01-06", "2027-01-08", "2027-01-11").map(::d),
      rule.series("2027-01-02", 4),
    )
  }

  @Test
  fun weekdays_onADueDay_isThatDay() {
    val rule = RepeatRule.Weekdays(setOf(WEDNESDAY))
    assertEquals(d("2027-01-06"), rule.firstDueOnOrAfter(d("2027-01-06")))
  }

  @Test
  fun weekly_keepsItsWeekday() {
    val rule = RepeatRule.Weekdays(setOf(MONDAY))
    // From a Thursday: the next Monday, then every 7 days.
    assertEquals(
      listOf("2027-01-11", "2027-01-18", "2027-01-25", "2027-02-01").map(::d),
      rule.series("2027-01-07", 4),
    )
    // nextDueAfter a non-due day (a late completion on Wednesday) still lands on Monday.
    assertEquals(d("2027-01-18"), rule.nextDueAfter(d("2027-01-13")))
  }

  @Test
  fun everyNDays_countsFromTheGivenDate() {
    val rule = RepeatRule.EveryNDays(3)
    assertEquals(d("2027-01-01"), rule.firstDueOnOrAfter(d("2027-01-01")))
    assertEquals(d("2027-01-04"), rule.nextDueAfter(d("2027-01-01")))
    assertEquals(d("2027-01-08"), rule.nextDueAfter(d("2027-01-05")))
  }

  @Test
  fun monthly_on31st_clampsWithoutDrift() {
    val rule = RepeatRule.Monthly(31)
    assertEquals(
      listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31").map(::d),
      rule.series("2027-01-01", 5),
    )
  }

  @Test
  fun monthly_on31st_leapYear_isFeb29() {
    val rule = RepeatRule.Monthly(31)
    assertEquals(
      listOf("2028-01-31", "2028-02-29", "2028-03-31", "2028-04-30").map(::d),
      rule.series("2028-01-31", 4),
    )
  }

  @Test
  fun monthly_afterThisMonthsDay_isNextMonth() {
    val rule = RepeatRule.Monthly(15)
    assertEquals(d("2027-02-15"), rule.firstDueOnOrAfter(d("2027-01-16")))
    assertEquals(d("2027-01-15"), rule.firstDueOnOrAfter(d("2027-01-15")))
  }

  @Test
  fun everyTwoMonths_fromDec31_clampsWithoutDrift() {
    val rule = RepeatRule.EveryNMonths(months = 2, dayOfMonth = 31, anchor = d("2026-12-31"))
    assertEquals(
      listOf("2026-12-31", "2027-02-28", "2027-04-30", "2027-06-30", "2027-08-31").map(::d),
      rule.series("2026-12-31", 5),
    )
  }

  @Test
  fun everyTwoMonths_fromDec31_leapYear_isFeb29() {
    val rule = RepeatRule.EveryNMonths(months = 2, dayOfMonth = 31, anchor = d("2027-12-31"))
    assertEquals(d("2028-02-29"), rule.nextDueAfter(d("2027-12-31")))
  }

  @Test
  fun everyNMonths_countsFromTheAnchorMonth() {
    val rule = RepeatRule.EveryNMonths(months = 3, dayOfMonth = 10, anchor = d("2027-01-05"))
    // Due Jan 10, Apr 10, Jul 10: asking from May lands on July, not June.
    assertEquals(d("2027-07-10"), rule.firstDueOnOrAfter(d("2027-05-01")))
    assertEquals(d("2027-04-10"), rule.nextDueAfter(d("2027-01-10")))
  }

  @Test
  fun everyNMonths_neverDueBeforeTheAnchor() {
    // Anchor Jan 20, day 10: Jan 10 is before the start, so the first is Mar 10.
    val rule = RepeatRule.EveryNMonths(months = 2, dayOfMonth = 10, anchor = d("2027-01-20"))
    assertEquals(d("2027-03-10"), rule.firstDueOnOrAfter(d("2026-06-01")))
    assertEquals(d("2027-03-10"), rule.firstDueOnOrAfter(d("2027-01-20")))
  }

  @Test
  fun yearly_feb29_isFeb28InNonLeapYears() {
    val rule = RepeatRule.Yearly(Month.FEBRUARY, 29)
    assertEquals(
      listOf("2027-02-28", "2028-02-29", "2029-02-28").map(::d),
      rule.series("2027-01-01", 3),
    )
  }

  @Test
  fun yearly_afterThisYearsDate_isNextYear() {
    val rule = RepeatRule.Yearly(Month.MARCH, 5)
    assertEquals(d("2028-03-05"), rule.firstDueOnOrAfter(d("2027-03-06")))
    assertEquals(d("2027-03-05"), rule.firstDueOnOrAfter(d("2027-03-05")))
  }

  @Test
  fun everyX_mustBeAtLeastOne() {
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.TimesPerDay(0) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.EveryNDays(0) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.EveryNDays(-1) }
    assertThrows(IllegalArgumentException::class.java) {
      RepeatRule.EveryNMonths(months = 0, dayOfMonth = 1, anchor = d("2027-01-01"))
    }
    // X = 1 is allowed.
    RepeatRule.TimesPerDay(1)
    RepeatRule.EveryNDays(1)
    RepeatRule.EveryNMonths(months = 1, dayOfMonth = 1, anchor = d("2027-01-01"))
  }

  @Test
  fun invalidFields_areRejected() {
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.Weekdays(emptySet()) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.Monthly(0) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.Monthly(32) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.Yearly(Month.FEBRUARY, 30) }
    assertThrows(IllegalArgumentException::class.java) { RepeatRule.Yearly(Month.APRIL, 31) }
  }

  @Test
  fun afterCompletion_countsFromTheGivenDate() {
    fun next(period: RepeatRule.Period, date: String, count: Int = 1) =
      RepeatRule.AfterCompletion(period, count).nextDueAfter(d(date))
    assertEquals(d("2027-01-14"), next(RepeatRule.Period.WEEK, "2027-01-07"))
    assertEquals(d("2027-02-28"), next(RepeatRule.Period.MONTH, "2027-01-31"))
    assertEquals(d("2027-04-15"), next(RepeatRule.Period.MONTH, "2027-01-15", count = 3))
    assertEquals(d("2029-02-28"), next(RepeatRule.Period.YEAR, "2028-02-29"))
    assertThrows(IllegalArgumentException::class.java) {
      RepeatRule.AfterCompletion(RepeatRule.Period.WEEK, 2)
    }
  }
}
