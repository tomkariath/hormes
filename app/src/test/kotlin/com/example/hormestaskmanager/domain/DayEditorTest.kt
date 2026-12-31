package com.example.hormestaskmanager.domain

import com.example.hormestaskmanager.domain.OccurrenceStatus.CLOSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayEditorTest {

  /** Day 0 is a Monday. */
  private val day0 = LocalDate.parse("2027-01-04")
  private val mondays = RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY))

  private fun day(n: Int): LocalDate = day0.plusDays(n.toLong())

  private inner class Task(val rule: RepeatRule, val today: LocalDate, start: LocalDate = day0) {
    private val start = start
    private val editor = DayEditor(rule, start, createdOn = start)
    var rows = listOf<Occurrence>()

    init {
      reconcile()
    }

    fun reconcile() {
      for (change in Reconciler.reconcile(rule, start, rows, today)) {
        rows =
          when (change) {
            is Change.Insert -> rows + change.occurrence
            is Change.Update -> rows.filter { it.dueDate != change.occurrence.dueDate } + change.occurrence
            is Change.Delete -> rows - change.occurrence
          }
      }
    }

    fun edit(change: DayEditor.(List<Occurrence>) -> List<Occurrence>) = apply {
      rows = editor.change(rows)
      reconcile()
    }

    fun done(n: Int) = edit { markDone(it, day(n)) }

    fun notDone(n: Int) = edit { markNotDone(it, day(n)) }

    fun summary() =
      rows.sortedBy { it.dueDate }.map { Triple(day0.until(it.dueDate).days, it.status, it.completedOn) }
  }

  @Test
  fun daily_missedDay_canBeMarkedDone_andBack() {
    val task = Task(RepeatRule.Daily, today = day(3))
    val before = task.summary()
    task.done(1)
    assertEquals(Triple(1, ON_TIME, day(1)), task.summary()[1])
    assertEquals(4, task.rows.size)
    task.notDone(1)
    assertEquals(before, task.summary())
  }

  @Test
  fun daily_yesterday_unmarkedAsTheLatestEntry_isMissed_notReopened() {
    val task = Task(RepeatRule.Daily, today = day(1)).done(0).notDone(0)
    assertEquals(listOf(Triple(0, MISSED, null), Triple(1, OPEN, null)), task.summary())
  }

  @Test
  fun weekly_overdue_markedOnALaterDay_isDoneLate_andOverdueAgainWhenUnmarked() {
    val task = Task(mondays, today = day(3))
    val before = task.summary()
    task.done(2)
    assertEquals(listOf(Triple(0, LATE, day(2)), Triple(7, OPEN, null)), task.summary())
    task.notDone(2)
    assertEquals(before, task.summary())
  }

  @Test
  fun weekly_missed_markedLate_leavesLaterEntriesAlone() {
    val task = Task(mondays, today = day(8)).done(6)
    assertEquals(listOf(Triple(0, LATE, day(6)), Triple(7, OPEN, null)), task.summary())
    task.notDone(6)
    assertEquals(listOf(Triple(0, MISSED, null), Triple(7, OPEN, null)), task.summary())
  }

  @Test
  fun weekly_extraCompletion_isAddedAndRemoved() {
    val task = Task(mondays, today = day(3)).done(0)
    val before = task.summary()
    task.done(2)
    assertEquals(
      listOf(Triple(0, ON_TIME, day(0)), Triple(2, ON_TIME, day(2)), Triple(7, OPEN, null)),
      task.summary(),
    )
    task.notDone(2)
    assertEquals(before, task.summary())
  }

  @Test
  fun doneLate_thenMarkedOnItsDueDay_keepsBothCompletions() {
    val task = Task(mondays, today = day(3)).done(2).done(0)
    assertEquals(
      listOf(Triple(0, ON_TIME, day(0)), Triple(2, ON_TIME, day(2)), Triple(7, OPEN, null)),
      task.summary(),
    )
  }

  @Test
  fun everyNDays_countsFromTheCorrectedCompletion() {
    val task = Task(RepeatRule.EveryNDays(5), today = day(3)).done(0)
    assertEquals(day(5), task.rows.single { it.status == OPEN }.dueDate)
    task.done(2)
    assertEquals(day(7), task.rows.single { it.status == OPEN }.dueDate)
    task.notDone(2)
    assertEquals(listOf(Triple(0, ON_TIME, day(0)), Triple(5, OPEN, null)), task.summary())
  }

  @Test
  fun dayBeforeTheTaskWasAdded_canBeMarked_andLeavesNothingWhenUnmarked() {
    val task = Task(RepeatRule.Daily, today = day(0))
    val before = task.summary()
    task.done(-2)
    assertEquals(listOf(Triple(-2, ON_TIME, day(-2)), Triple(0, OPEN, null)), task.summary())
    task.notDone(-2)
    assertEquals(before, task.summary())
  }

  @Test
  fun timesPerDay_countCanBeSet() {
    val task = Task(RepeatRule.TimesPerDay(3), today = day(1))
    fun entry(n: Int) = task.rows.singleOrNull { it.dueDate == day(n) }
    task.edit { setCount(it, day(0), 2) }
    assertEquals(listOf(CLOSED, 2, 3), entry(0)!!.run { listOf(status, doneCount, requiredCount) })
    task.edit { setCount(it, day(0), 0) }
    assertEquals(MISSED, entry(0)!!.status)
    task.edit { setCount(it, day(-1), 3) }
    assertTrue(entry(-1)!!.isDoneOn(day(-1)))
    task.edit { setCount(it, day(-1), 0) }
    assertEquals(null, entry(-1))
  }

  @Test
  fun timesPerWeek_changesTheDaysOfTheWeek() {
    val task = Task(RepeatRule.TimesPerWeek(2), today = day(8)).done(1).done(3)
    fun first() = task.rows.minBy { it.dueDate }
    assertEquals(CLOSED, first().status)
    assertEquals(listOf(day(1), day(3)), first().doneOn.sorted())
    task.notDone(1).notDone(3)
    assertEquals(MISSED, first().status)
    task.done(7)
    assertEquals(listOf(day(7)), task.rows.single { it.status == OPEN }.doneOn.sorted())
  }

  @Test
  fun timesPerWeek_takesDaysFromBeforeTheTaskWasAdded() {
    // Added on a Wednesday. The Monday is in the same week, and day -3 is in the one before.
    val task = Task(RepeatRule.TimesPerWeek(3), today = day(2), start = day(2)).done(0).done(-3)
    assertEquals(listOf(day(-3)), task.rows.first { it.status == CLOSED }.doneOn.sorted())
    assertEquals(listOf(day(0)), task.rows.single { it.status == OPEN }.doneOn.sorted())
    task.notDone(-3).notDone(0)
    assertEquals(1, task.rows.size)
  }

  @Test
  fun timesPerMonth_takesDaysFromBeforeTheTaskWasAdded() {
    // Added on January 6. January 4 is in the same month, and day -5 is December 30.
    val task = Task(RepeatRule.TimesPerMonth(3), today = day(2), start = day(2)).done(0).done(-5)
    assertEquals(listOf(day(-5)), task.rows.first { it.status == CLOSED }.doneOn.sorted())
    assertEquals(listOf(day(0)), task.rows.single { it.status == OPEN }.doneOn.sorted())
    task.notDone(-5).notDone(0)
    assertEquals(1, task.rows.size)
  }

  @Test
  fun monthEndedByANewRule_doesNotTakeLaterDays() {
    // The month ended on day 1, and from day 2 the task was due on Wednesdays.
    val month =
      Occurrence(day(0), CLOSED, doneCount = 1, span = Span.MONTH, doneOn = setOf(day(0)))
    val rows = listOf(month, Occurrence(day(2), ON_TIME, 1, completedOn = day(2)), Occurrence(day(9)))
    val editor =
      DayEditor(RepeatRule.Weekdays(setOf(DayOfWeek.WEDNESDAY)), startDate = day(2), createdOn = day(0))
    val after = editor.markDone(rows, day(4))
    assertEquals(rows.toSet(), after.toSet() - after.single { it.dueDate == day(4) })
    assertEquals(rows.toSet(), editor.markNotDone(after, day(4)).toSet())
  }

  @Test
  fun dayOfAnEarlierRule_doesNotStretchTheNewMonthOverIt() {
    // Due on Mondays until the task became X times a month on day 9.
    val month = Occurrence(day(9), requiredCount = 3, span = Span.MONTH)
    val rows = listOf(Occurrence(day(0), ON_TIME, 1, completedOn = day(0)), Occurrence(day(7), MISSED), month)
    val editor = DayEditor(RepeatRule.TimesPerMonth(3), startDate = day(9), createdOn = day(0))
    val after = editor.markDone(rows, day(3))
    assertTrue(month in after)
    assertEquals(ON_TIME, after.single { it.dueDate == day(3) }.status)
  }

  @Test
  fun randomEdits_showOnTheirDay_andLeaveOneCurrentOpenEntry() {
    val rules =
      listOf(
        RepeatRule.Daily,
        mondays,
        RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
        RepeatRule.EveryNDays(1),
        RepeatRule.EveryNDays(3),
        RepeatRule.EveryNDays(10),
        RepeatRule.Monthly(6),
        RepeatRule.AfterCompletion(RepeatRule.Period.WEEK),
        RepeatRule.AfterCompletion(RepeatRule.Period.MONTH),
        RepeatRule.TimesPerWeek(1),
        RepeatRule.TimesPerWeek(3),
        RepeatRule.TimesPerMonth(1),
        RepeatRule.TimesPerMonth(6),
      )
    repeat(1000) { seed ->
      val random = Random(seed)
      val today = day(random.nextInt(40))
      val task = Task(rules.random(random), today)
      repeat(15) {
        val date = today.minusDays(random.nextLong(1, 4))
        val done = random.nextBoolean()
        task.edit { if (done) markDone(it, date) else markNotDone(it, date) }

        val label = "seed $seed, ${task.rule}, today $today, $date done=$done: ${task.summary()}"
        val cell = RecentDays.cells(task.rows, day0, today, anyDay = task.rule is RepeatRule.TimesPerSpan).single { it.date == date }
        assertEquals(label, done, cell.state == DayState.Done)
        val open = task.rows.single { it.status == OPEN }
        assertTrue(label, task.rule.nextDueAfter(open.dueDate) > today)
        assertEquals(label, task.rows.size, task.rows.distinctBy { it.dueDate }.size)
      }
    }
  }
}
