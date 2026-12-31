package com.example.hormestaskmanager.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * How a routine repeats. Pure calendar math, no Android.
 *
 * Fixed-calendar rules always clamp from their original anchor (the day of the month, or the month
 * and day), so dates never drift: a monthly rule on the 31st gives Jan 31, Feb 28, Mar 31.
 *
 * Each rule checks its own fields when it is built and throws [IllegalArgumentException] if they
 * are invalid.
 */
sealed interface RepeatRule {

  /**
   * True if the next due date is counted from the day the task was last done, false if it stays on
   * the calendar.
   */
  val countsFromCompletion: Boolean
    get() = false

  /** The first due date on or after [date]. Returns [date] itself if it is a due date. */
  fun firstDueOnOrAfter(date: LocalDate): LocalDate

  /**
   * The next due date strictly after [date]. If the rule [countsFromCompletion], [date] is the date
   * to count from: the completion date, or the due date when the entry is missed.
   */
  fun nextDueAfter(date: LocalDate): LocalDate = firstDueOnOrAfter(date.plusDays(1))

  data object Daily : RepeatRule {
    override fun firstDueOnOrAfter(date: LocalDate): LocalDate = date
  }

  /** Due every day, done [times] times. */
  data class TimesPerDay(val times: Int) : RepeatRule {
    init {
      require(times >= 1) { "times must be at least 1, was $times" }
    }

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate = date
  }

  /**
   * Done on [times] different days of a [span], whichever they are. Each week or month has one entry,
   * which is due from its first day. The first one can be shorter.
   */
  sealed interface TimesPerSpan : RepeatRule {
    val times: Int
    val span: Span

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate = date

    override fun nextDueAfter(date: LocalDate): LocalDate = span.lastDay(date).plusDays(1)
  }

  data class TimesPerWeek(override val times: Int) : TimesPerSpan {
    init {
      require(times in 1..MAX) { "times must be in 1..$MAX, was $times" }
    }

    override val span
      get() = Span.WEEK

    companion object {
      const val MAX = 7
    }
  }

  /** A month with fewer than [times] days asks for all of them. */
  data class TimesPerMonth(override val times: Int) : TimesPerSpan {
    init {
      require(times in 1..MAX) { "times must be in 1..$MAX, was $times" }
    }

    override val span
      get() = Span.MONTH

    companion object {
      const val MAX = 31
    }
  }

  /** Due every week on each of [days], for example Mon/Wed/Fri or only Mon. */
  data class Weekdays(val days: Set<DayOfWeek>) : RepeatRule {
    init {
      require(days.isNotEmpty()) { "pick at least one weekday" }
    }

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate =
      generateSequence(date) { it.plusDays(1) }.first { it.dayOfWeek in days }
  }

  /**
   * Due [days] days after the date it is counted from. The reconciler counts from the completion
   * date, so here [firstDueOnOrAfter] is the date itself and [nextDueAfter] adds [days].
   */
  data class EveryNDays(val days: Int) : RepeatRule {
    init {
      require(days >= 1) { "days must be at least 1, was $days" }
    }

    override val countsFromCompletion
      get() = true

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate = date

    override fun nextDueAfter(date: LocalDate): LocalDate = date.plusDays(days.toLong())
  }

  enum class Period {
    WEEK,
    MONTH,
    YEAR,
  }

  /**
   * Due a week, some months or a year after the task was last done, on no fixed day. [count] can
   * only be more than 1 for months.
   */
  data class AfterCompletion(val period: Period, val count: Int = 1) : RepeatRule {
    init {
      require(count >= 1) { "count must be at least 1, was $count" }
      require(count == 1 || period == Period.MONTH) { "only months can have a count" }
    }

    override val countsFromCompletion
      get() = true

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate = date

    override fun nextDueAfter(date: LocalDate): LocalDate =
      when (period) {
        Period.WEEK -> date.plusWeeks(1)
        Period.MONTH -> date.plusMonths(count.toLong())
        Period.YEAR -> date.plusYears(1)
      }
  }

  /** Due on [dayOfMonth] each month, or the month's last day if it is shorter. */
  data class Monthly(val dayOfMonth: Int) : RepeatRule {
    init {
      requireDayOfMonth(dayOfMonth)
    }

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate {
      val month = YearMonth.from(date)
      val candidate = month.clampedDay(dayOfMonth)
      return if (candidate >= date) candidate else month.plusMonths(1).clampedDay(dayOfMonth)
    }
  }

  /**
   * Due on [dayOfMonth] every [months] months. The month count starts at [anchor]'s month (the
   * start date), and no due date falls before [anchor].
   */
  data class EveryNMonths(val months: Int, val dayOfMonth: Int, val anchor: LocalDate) :
    RepeatRule {
    init {
      require(months >= 1) { "months must be at least 1, was $months" }
      requireDayOfMonth(dayOfMonth)
    }

    private val anchorMonth: YearMonth = YearMonth.from(anchor)

    private fun dueInPeriod(k: Long): LocalDate =
      anchorMonth.plusMonths(k * months).clampedDay(dayOfMonth)

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate {
      val from = maxOf(date, anchor)
      val monthsFromAnchor = ChronoUnit.MONTHS.between(anchorMonth, YearMonth.from(from))
      var k = Math.floorDiv(monthsFromAnchor, months.toLong())
      while (dueInPeriod(k) < from) k++
      return dueInPeriod(k)
    }
  }

  /** Due once a year on [month] / [dayOfMonth]. Feb 29 falls on Feb 28 in non-leap years. */
  data class Yearly(val month: Month, val dayOfMonth: Int) : RepeatRule {
    init {
      require(dayOfMonth in 1..month.maxLength()) {
        "dayOfMonth must be in 1..${month.maxLength()} for $month, was $dayOfMonth"
      }
    }

    override fun firstDueOnOrAfter(date: LocalDate): LocalDate {
      val candidate = YearMonth.of(date.year, month).clampedDay(dayOfMonth)
      return if (candidate >= date) candidate
      else YearMonth.of(date.year + 1, month).clampedDay(dayOfMonth)
    }
  }
}

/** The time in which a task is done on some number of days. */
enum class Span {
  /** Sunday to Saturday. */
  WEEK,
  /** A calendar month. */
  MONTH;

  /** The last day of the week or month that [date] is in. */
  fun lastDay(date: LocalDate): LocalDate =
    when (this) {
      WEEK -> date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
      MONTH -> date.with(TemporalAdjusters.lastDayOfMonth())
    }
}

private fun requireDayOfMonth(dayOfMonth: Int) {
  require(dayOfMonth in 1..31) { "dayOfMonth must be in 1..31, was $dayOfMonth" }
}

/** [day] in this month, or the month's last day if the month is shorter. */
private fun YearMonth.clampedDay(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))
