package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.CLOSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate
import java.time.Month
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconcilerTest {

  /** Day 0 is a Monday. */
  private val day0 = LocalDate.parse("2027-01-04")

  private fun day(n: Int): LocalDate = day0.plusDays(n.toLong())

  /** An in-memory task that applies changes the way the repository will. */
  private inner class Task(var rule: RepeatRule, var start: LocalDate = day0) {
    var rows = listOf<Occurrence>()
    private var nextId = 1L

    val open: Occurrence
      get() = rows.single { it.status == OPEN }

    fun apply(changes: List<Change>) {
      for (change in changes) {
        rows =
          when (change) {
            is Change.Insert -> rows + change.occurrence.copy(id = nextId++)
            is Change.Update ->
              rows.map { if (it.id == change.occurrence.id) change.occurrence else it }
            is Change.Delete -> rows.filter { it.id != change.occurrence.id }
          }
      }
    }

    fun reconcile(today: LocalDate) = apply(Reconciler.reconcile(rule, start, rows, today))

    fun complete(today: LocalDate) {
      reconcile(today)
      val entry = open
      val done =
        if (rule is RepeatRule.TimesPerDay) entry.copy(doneCount = entry.doneCount + 1)
        else if (entry.hasSpan) entry.withDay(today, true)
        else
          entry.copy(
            status = if (today <= entry.dueDate) ON_TIME else LATE,
            doneCount = 1,
            completedOn = today,
          )
      apply(listOf(Change.Update(done)))
      reconcile(today)
    }

    fun edit(newRule: RepeatRule, today: LocalDate) {
      reconcile(today)
      apply(Reconciler.replaceRule(newRule, rows, today))
      rule = newRule
      start = today
      reconcile(today)
    }

    fun summary() = rows.sortedBy { it.dueDate }.map { it.dueDate to it.status }
  }

  @Test
  fun newTask_opensOnItsFirstDueDate() {
    val task = Task(RepeatRule.Weekdays(setOf(MONDAY)), start = day(2))
    task.reconcile(day(2))
    assertEquals(listOf(day(7) to OPEN), task.summary())
  }

  @Test
  fun daily_leftUndone_isMissedTheNextDay() {
    val task = Task(RepeatRule.Daily)
    task.reconcile(day(0))
    task.reconcile(day(1))
    assertEquals(listOf(day(0) to MISSED, day(1) to OPEN), task.summary())
  }

  @Test
  fun daily_appClosedTenDays_backfillsNineMissed() {
    val task = Task(RepeatRule.Daily)
    task.complete(day(0))
    task.reconcile(day(10))
    assertEquals(
      listOf(day(0) to ON_TIME) + (1..9).map { day(it) to MISSED } + (day(10) to OPEN),
      task.summary(),
    )
  }

  @Test
  fun backfill_isCapped_andKeepsTheLatest() {
    val task = Task(RepeatRule.Daily)
    task.complete(day(0))
    task.reconcile(day(1000))
    // Day 1 was already open, so it is updated to missed and is not part of the backfill.
    val backfilled = (1000 - Reconciler.MAX_BACKFILL..999).map(::day)
    assertEquals(
      listOf(day(1)) + backfilled,
      task.rows.filter { it.status == MISSED }.map { it.dueDate },
    )
    assertEquals(day(1000), task.open.dueDate)
  }

  @Test
  fun weekly_staysOpenWhileOverdue_thenIsMissed() {
    val task = Task(RepeatRule.Weekdays(setOf(MONDAY)))
    task.reconcile(day(0))
    task.reconcile(day(6))
    assertEquals(listOf(day(0) to OPEN), task.summary())
    task.reconcile(day(7))
    assertEquals(listOf(day(0) to MISSED, day(7) to OPEN), task.summary())
  }

  @Test
  fun weekly_doneLate_isNextDueOnItsWeekday() {
    val task = Task(RepeatRule.Weekdays(setOf(MONDAY)))
    task.complete(day(2))
    assertEquals(listOf(day(0) to LATE, day(7) to OPEN), task.summary())
  }

  @Test
  fun everyThreeDays_countsFromTheCompletion() {
    val task = Task(RepeatRule.EveryNDays(3))
    task.complete(day(0))
    assertEquals(day(3), task.open.dueDate)
    task.complete(day(5))
    assertEquals(
      listOf(day(0) to ON_TIME, day(3) to LATE, day(8) to OPEN),
      task.summary(),
    )
  }

  @Test
  fun everyThreeDays_neverDone_isMissedAfterThreeMoreDays() {
    val task = Task(RepeatRule.EveryNDays(3))
    task.complete(day(0))
    task.reconcile(day(5))
    assertEquals(day(3), task.open.dueDate)
    task.reconcile(day(6))
    assertEquals(
      listOf(day(0) to ON_TIME, day(3) to MISSED, day(6) to OPEN),
      task.summary(),
    )
  }

  @Test
  fun weeklyWithoutADay_countsFromTheCompletion_andIsMissedAfterAWeek() {
    val task = Task(RepeatRule.AfterCompletion(RepeatRule.Period.WEEK))
    task.complete(day(2))
    assertEquals(listOf(day(0) to LATE, day(9) to OPEN), task.summary())
    task.reconcile(day(15))
    assertEquals(day(9), task.open.dueDate)
    task.reconcile(day(16))
    assertEquals(listOf(day(0) to LATE, day(9) to MISSED, day(16) to OPEN), task.summary())
  }

  @Test
  fun editingToARuleWithoutADay_countsFromTheLastCompletion() {
    val yearly = RepeatRule.AfterCompletion(RepeatRule.Period.YEAR)
    val done = Task(RepeatRule.Weekdays(setOf(MONDAY)))
    done.complete(day(0))
    done.edit(yearly, day(3))
    assertEquals(day0.plusYears(1), done.open.dueDate)

    val neverDone = Task(RepeatRule.Weekdays(setOf(MONDAY)))
    neverDone.edit(yearly, day(3))
    assertEquals(day(3), neverDone.open.dueDate)
  }

  @Test
  fun timesPerDay_closesYesterdayAndStartsAgain() {
    val task = Task(RepeatRule.TimesPerDay(3))
    task.complete(day(0))
    task.complete(day(0))
    task.reconcile(day(1))
    val (yesterday, today) = task.rows
    assertEquals(listOf(CLOSED, 2, 3), yesterday.run { listOf(status, doneCount, requiredCount) })
    assertEquals(listOf(OPEN, 0, 3), today.run { listOf(status, doneCount, requiredCount) })
  }

  @Test
  fun timesPerDay_staysOpenAllDay_andNothingDoneIsMissed() {
    val task = Task(RepeatRule.TimesPerDay(2))
    repeat(3) { task.complete(day(0)) }
    assertEquals(3, task.open.doneCount)
    task.reconcile(day(2))
    assertEquals(
      listOf(day(0) to CLOSED, day(1) to MISSED, day(2) to OPEN),
      task.summary(),
    )
  }

  @Test
  fun editingTheRule_replacesTheOpenEntry_andKeepsHistory() {
    val task = Task(RepeatRule.Daily)
    task.complete(day(0))
    task.reconcile(day(2))
    task.edit(RepeatRule.Weekdays(setOf(DayOfWeek.FRIDAY)), day(2))
    assertEquals(
      listOf(day(0) to ON_TIME, day(1) to MISSED, day(4) to OPEN),
      task.summary(),
    )
  }

  @Test
  fun editingTheRule_afterTodayIsDone_isNotDueAgainToday() {
    val task = Task(RepeatRule.Daily)
    task.complete(day(0))
    task.edit(RepeatRule.EveryNDays(4), day(0))
    assertEquals(listOf(day(0) to ON_TIME, day(4) to OPEN), task.summary())
  }

  @Test
  fun editingTimesPerDay_keepsTodaysCount_andPastRequiredCounts() {
    val task = Task(RepeatRule.TimesPerDay(3))
    task.complete(day(0))
    task.complete(day(1))
    task.complete(day(1))
    task.edit(RepeatRule.TimesPerDay(4), day(1))
    assertEquals(listOf(1 to 3, 2 to 4), task.rows.map { it.doneCount to it.requiredCount })
  }

  @Test
  fun timesPerWeek_hasOneEntryPerWeek_fromSunday() {
    // Day 0 is a Monday, so the first week has 6 days, and day 6 is a Sunday.
    val task = Task(RepeatRule.TimesPerWeek(3))
    listOf(0, 2, 2, 4).forEach { task.complete(day(it)) }
    assertEquals(listOf(day(0), day(2), day(4)), task.open.doneOn.sorted())
    task.complete(day(7))
    task.reconcile(day(20))
    assertEquals(
      listOf(day(0) to CLOSED, day(6) to CLOSED, day(13) to MISSED, day(20) to OPEN),
      task.summary(),
    )
    assertEquals(listOf(3, 1, 0, 0), task.rows.sortedBy { it.dueDate }.map { it.doneCount })
  }

  @Test
  fun timesPerWeek_startedLateInTheWeek_asksForNoMoreDaysThanAreLeft() {
    val task = Task(RepeatRule.TimesPerWeek(3), start = day(4))
    task.reconcile(day(4))
    assertEquals(2, task.open.requiredCount)
    task.reconcile(day(6))
    assertEquals(3, task.open.requiredCount)
  }

  @Test
  fun changingToTimesPerWeek_andBack_keepsTheHistory() {
    val task = Task(RepeatRule.Daily)
    task.complete(day(0))
    task.reconcile(day(2))
    val daily = task.rows.filter { it.status != OPEN }
    task.edit(RepeatRule.TimesPerWeek(3), day(2))
    assertEquals(daily, task.rows.filter { it.status != OPEN })
    task.complete(day(3))
    task.edit(RepeatRule.TimesPerWeek(2), day(3))
    assertEquals(listOf(day(3)), task.open.doneOn.sorted())
    assertEquals(2, task.open.requiredCount)

    // The week ends early, and the day that was done is not due again.
    task.edit(RepeatRule.Daily, day(3))
    assertEquals(daily, task.rows.filter { it.status != OPEN && !it.hasSpan })
    val week = task.rows.single { it.hasSpan }
    assertEquals(CLOSED, week.status)
    assertEquals(listOf(day(3)), week.doneOn.sorted())
    assertEquals(1.0, week.doneFraction, 0.0)
    assertEquals(day(4), task.open.dueDate)
  }

  @Test
  fun timesPerMonth_hasOneEntryPerMonth() {
    // Day 0 is January 4, and day 28 is February 1.
    val task = Task(RepeatRule.TimesPerMonth(3))
    listOf(0, 9, 9, 27).forEach { task.complete(day(it)) }
    assertEquals(listOf(day(0), day(9), day(27)), task.open.doneOn.sorted())
    task.complete(day(28))
    task.reconcile(LocalDate.parse("2027-04-01"))
    assertEquals(
      listOf("2027-01-04" to CLOSED, "2027-02-01" to CLOSED, "2027-03-01" to MISSED, "2027-04-01" to OPEN),
      task.summary().map { it.first.toString() to it.second },
    )
    assertEquals(listOf(3, 1, 0, 0), task.rows.sortedBy { it.dueDate }.map { it.doneCount })
  }

  @Test
  fun timesPerMonth_asksForNoMoreDaysThanTheMonthHasLeft() {
    val task = Task(RepeatRule.TimesPerMonth(31), start = day(25))
    task.reconcile(day(25))
    assertEquals(3, task.open.requiredCount)
    task.reconcile(day(28))
    assertEquals(28, task.open.requiredCount)
    task.reconcile(LocalDate.parse("2027-03-01"))
    assertEquals(31, task.open.requiredCount)
  }

  @Test
  fun changingFromAWeekToAMonth_keepsTheWeek() {
    val task = Task(RepeatRule.TimesPerWeek(3))
    task.complete(day(1))
    task.edit(RepeatRule.TimesPerMonth(5), day(2))
    assertEquals(listOf(day(0) to CLOSED, day(2) to OPEN), task.summary())
    assertEquals(Span.MONTH, task.open.span)
    task.complete(day(2))
    // A new target keeps the month and what was done in it.
    task.edit(RepeatRule.TimesPerMonth(8), day(3))
    assertEquals(listOf(day(2)), task.open.doneOn.sorted())
    assertEquals(8, task.open.requiredCount)
  }

  @Test
  fun moreThanOneOpenEntry_isRejected() {
    val rows = listOf(Occurrence(day(0), id = 1), Occurrence(day(1), id = 2))
    assertThrows(IllegalStateException::class.java) {
      Reconciler.reconcile(RepeatRule.Daily, day0, rows, day(1))
    }
  }

  @Test
  fun randomRulesAndDates_alwaysLeaveOneCurrentOpenEntry() {
    repeat(500) { seed ->
      val random = Random(seed)
      var today = day(random.nextInt(800))
      val task = Task(randomRule(random, today), start = today)
      repeat(40) {
        when (random.nextInt(6)) {
          0 -> {
            task.reconcile(today)
            val before = task.rows
            task.edit(randomRule(random, today), today)
            // Changing how a task repeats never changes what is already finished.
            val finished = before.filter { it.status != OPEN }
            assertEquals("seed $seed", finished, task.rows.filter { it in finished })
            val weekDates = before.flatMap { it.doneOn.sorted() }
            assertTrue("seed $seed", task.rows.flatMap { it.doneOn.sorted() }.containsAll(weekDates))
          }
          1,
          2 -> {
            task.reconcile(today)
            if (task.open.dueDate <= today) task.complete(today)
          }
          else -> today = today.plusDays(random.nextLong(1, 45))
        }
        task.reconcile(today)

        val label = "seed $seed, ${task.rule}, $today"
        assertEquals(label, 1, task.rows.count { it.status == OPEN })
        assertEquals(label, task.rows.size, task.rows.distinctBy { it.dueDate }.size)
        assertTrue(label, task.rule.nextDueAfter(task.open.dueDate) > today)
        assertTrue(label, task.rows.all { it.status == OPEN || it.dueDate <= today })
        assertEquals(
          label,
          emptyList<Change>(),
          Reconciler.reconcile(task.rule, task.start, task.rows, today),
        )
      }
    }
  }

  private fun randomRule(random: Random, anchor: LocalDate): RepeatRule =
    when (random.nextInt(13)) {
      0 -> RepeatRule.Daily
      1 -> RepeatRule.TimesPerDay(random.nextInt(1, 5))
      2 -> RepeatRule.Weekdays(DayOfWeek.entries.shuffled(random).take(random.nextInt(1, 8)).toSet())
      3 -> RepeatRule.Weekdays(setOf(DayOfWeek.entries.random(random)))
      9,
      10 -> RepeatRule.TimesPerWeek(random.nextInt(1, 8))
      11,
      12 -> RepeatRule.TimesPerMonth(random.nextInt(1, 32))
      8 -> RepeatRule.AfterCompletion(RepeatRule.Period.entries.random(random))
      4 -> RepeatRule.EveryNDays(random.nextInt(1, 30))
      5 -> RepeatRule.Monthly(random.nextInt(1, 32))
      6 -> RepeatRule.EveryNMonths(random.nextInt(1, 7), random.nextInt(1, 32), anchor)
      else -> Month.entries.random(random).let { RepeatRule.Yearly(it, random.nextInt(1, it.maxLength() + 1)) }
    }
}
