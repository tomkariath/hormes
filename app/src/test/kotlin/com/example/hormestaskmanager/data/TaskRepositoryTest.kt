package com.example.hormestaskmanager.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.OccurrenceStatus.LATE
import com.example.hormestaskmanager.domain.OccurrenceStatus.MISSED
import com.example.hormestaskmanager.domain.OccurrenceStatus.ON_TIME
import com.example.hormestaskmanager.domain.OccurrenceStatus.OPEN
import com.example.hormestaskmanager.domain.OccurrenceStatus.SKIPPED
import com.example.hormestaskmanager.domain.ProgressHistory
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskStats
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.ui.main.mainUiState
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {

  private class TestClock(var date: LocalDate) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    override fun instant(): Instant = date.atTime(9, 0).toInstant(ZoneOffset.UTC)
  }

  /** Day 0 is a Monday. */
  private val day0 = LocalDate.parse("2027-01-04")
  private val clock = TestClock(day0)
  private lateinit var database: HormesDatabase
  private lateinit var repository: TaskRepository

  @Before
  fun setUp() {
    database =
      Room.inMemoryDatabaseBuilder(
          ApplicationProvider.getApplicationContext(),
          HormesDatabase::class.java,
        )
        .build()
    repository = TaskRepository(database, clock)
  }

  @After fun tearDown() = database.close()

  private fun day(n: Int): LocalDate = day0.plusDays(n.toLong())

  private fun routine(rule: RepeatRule, title: String = "Run") =
    TaskDraft(TaskKind.ROUTINE, title, rule = rule)

  private suspend fun task(id: Long): TaskWithHistory = repository.getTask(id)!!

  private suspend fun history(id: Long): List<Pair<LocalDate, OccurrenceStatus>> =
    task(id).occurrences.map { it.dueDate to it.status }

  @Test
  fun oneTimeTask_createReadUpdate() = runBlocking {
    val draft = TaskDraft(TaskKind.ONE_TIME, " Post letter ", " ", day(3), reminderMinute = 540)
    val id = repository.create(draft)
    val created = task(id).task
    assertEquals("Post letter", created.title)
    assertNull(created.notes)
    assertEquals(day(3), created.dueDate)
    assertEquals(540, created.reminderMinute)
    assertEquals(clock.instant(), created.createdAt)
    assertTrue(task(id).occurrences.isEmpty())

    repository.update(id, TaskDraft(TaskKind.ONE_TIME, "Post parcel", "At the shop"))
    val updated = task(id).task
    assertEquals("Post parcel", updated.title)
    assertEquals("At the shop", updated.notes)
    assertNull(updated.dueDate)
    assertNull(updated.reminderMinute)
    assertEquals(created.createdAt, updated.createdAt)
  }

  /** Uses the app at random for weeks, and notes what Today said at the end of each day. */
  @Test
  fun progressHistory_matchesWhatTodayShowedOnEachDay() = runBlocking {
    repeat(12) { seed ->
      val random = Random(seed)
      repository.observeTasks().first().forEach { repository.delete(it.task.id) }
      clock.date = day0
      val rules =
        listOf(
          RepeatRule.Daily,
          RepeatRule.TimesPerDay(1),
          RepeatRule.TimesPerDay(3),
          RepeatRule.TimesPerWeek(3),
          RepeatRule.TimesPerMonth(20),
          RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)),
          RepeatRule.EveryNDays(4),
          RepeatRule.AfterCompletion(RepeatRule.Period.WEEK),
        )
      val shown = mutableMapOf<LocalDate, Double?>()
      repeat(30) { n ->
        clock.date = day(n)
        repository.reconcileAll()
        if (random.nextInt(3) == 0) repository.create(routine(rules.random(random)))
        if (random.nextInt(4) == 0) {
          val due = day(n + random.nextInt(-2, 4))
          repository.create(TaskDraft(TaskKind.ONE_TIME, "Once", dueDate = due))
        }
        if (random.nextInt(6) == 0) {
          repository.create(TaskDraft(TaskKind.GOOD_TO_DO, "Nice", rule = RepeatRule.Daily))
        }
        for (item in repository.observeTasks().first()) {
          repeat(random.nextInt(3)) {
            // A completed one-time task stays completed, and an early one isn't in Today.
            repository.complete(item.task.id)
          }
          // Skipping a one-time task changes its due date, and with it the past.
          if (item.task.kind == TaskKind.ROUTINE && random.nextInt(8) == 0) {
            repository.skip(item.task.id, random.nextInt(1, 10))
          }
        }
        shown[day(n)] = mainUiState(repository.observeTasks().first(), day(n)).progress
      }
      val history = ProgressHistory(repository.observeTasks().first(), clock.date, clock.zone)
      for ((date, progress) in shown) {
        val label = "seed $seed, day ${day0.until(date).days}"
        if (progress == null) assertNull(label, history.on(date))
        else assertEquals(label, progress, history.on(date) ?: -1.0, 1e-9)
      }
    }
  }

  @Test
  fun skip_daily_leavesOutThoseDays_andComesBack() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.complete(id)
    clock.date = day(1)
    val before = task(id)
    val skipped = repository.skip(id, 2)!!
    val after = listOf(day(0) to ON_TIME, day(1) to SKIPPED, day(2) to SKIPPED, day(3) to OPEN)
    assertEquals(after, history(id))
    assertNull(mainUiState(listOf(task(id)), day(1)).progress)
    assertEquals(day(3), task(id).nextDue(day(1)))
    // Not in Today any more, so there is nothing to skip or complete.
    assertNull(repository.skip(id, 1))
    assertFalse(repository.complete(id))

    repository.restore(skipped)
    assertEquals(before.occurrences, task(id).occurrences)
    assertEquals(before.skips, task(id).skips)

    repository.skip(id, 2)
    clock.date = day(3)
    repository.reconcileAll()
    assertEquals(after, history(id))
    repository.complete(id)
    val stats = TaskStats.of(task(id).occurrences, day(3))
    assertEquals(TaskStats(1.0, currentStreak = 2, bestStreak = 2, timesDone = 2, timesMissed = 0), stats)
  }

  @Test
  fun skip_weekly_whileOverdue_keepsTheSchedule() = runBlocking {
    val id = repository.create(routine(RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY))))
    clock.date = day(2)
    val due = mainUiState(listOf(task(id)), day(2)).dueAfterSkip(id, 3)
    repository.skip(id, 3)
    assertEquals(listOf(day(0) to SKIPPED, day(7) to OPEN), history(id))
    assertEquals(day(7), due)
    clock.date = day(6)
    val progress = ProgressHistory(repository.observeTasks().first(), day(6), clock.zone)
    assertEquals(listOf(0.0, 0.0, null, null, null, null, null), (0..6).map { progress.on(day(it)) })
  }

  @Test
  fun skip_timesPerWeek_hidesIt_andKeepsTheTarget() = runBlocking {
    // Day 6 is a Sunday, when the next week starts.
    val id = repository.create(routine(RepeatRule.TimesPerWeek(3)))
    repository.complete(id)
    clock.date = day(1)
    // Through day 14, the Monday after a whole skipped week.
    repository.skip(id, 14)
    assertEquals(3, task(id).open!!.requiredCount)
    assertNull(mainUiState(listOf(task(id)), day(1)).progress)
    assertEquals(day(15), task(id).nextDue(day(1)))
    clock.date = day(14)
    repository.reconcileAll()
    assertEquals(
      listOf(day(0) to OccurrenceStatus.CLOSED, day(6) to SKIPPED, day(13) to OPEN),
      history(id),
    )
    assertNull(mainUiState(listOf(task(id)), day(14)).progress)
    assertEquals(0.0, mainUiState(listOf(task(id)), day(15)).progress!!, 0.0)
    // It can still be done on a skipped day.
    assertTrue(repository.complete(id))
  }

  @Test
  fun skip_oneTimeTask_movesItsDueDate() = runBlocking {
    val id = repository.create(TaskDraft(TaskKind.ONE_TIME, "Post", dueDate = day(-3)))
    val skipped = repository.skip(id, 1)!!
    assertEquals(day(1), task(id).task.dueDate)
    assertNull(repository.skip(id, 1))
    repository.restore(skipped)
    assertEquals(day(-3), task(id).task.dueDate)
    repository.complete(id)
    assertNull(repository.skip(id, 1))
    val undated = repository.create(TaskDraft(TaskKind.ONE_TIME, "Some day"))
    assertNull(repository.skip(undated, 1))
  }

  @Test
  fun bringBack_makesTheTaskDueToday_andKeepsTheDaysBefore() = runBlocking {
    val daily = repository.create(routine(RepeatRule.Daily))
    val weekly = repository.create(routine(RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY))))
    val span = repository.create(routine(RepeatRule.TimesPerWeek(2)))
    val ids = listOf(daily, weekly, span)
    ids.forEach { repository.skip(it, 20) }
    clock.date = day(2)
    ids.forEach { repository.bringBack(it) }
    assertEquals(listOf(day(0) to SKIPPED, day(1) to SKIPPED, day(2) to OPEN), history(daily))
    assertEquals(listOf(day(0) to OPEN), history(weekly))
    assertEquals(setOf(day(0), day(1)), task(span).open!!.skippedOn)
    ids.forEach {
      assertEquals(0.0, mainUiState(listOf(task(it)), day(2)).progress!!, 0.0)
      assertEquals(listOf(day(1)), task(it).skips.map { skip -> skip.lastDay })
    }
  }

  @Test
  fun changingTheRule_endsASkip_butChangingTheTitleDoesNot() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.skip(id, 10)
    repository.update(id, routine(RepeatRule.Daily, "Walk"))
    assertEquals(day(10), task(id).open!!.dueDate)
    repository.update(id, routine(RepeatRule.TimesPerDay(2)))
    assertEquals(listOf(day(0) to OPEN), history(id))
    assertTrue(task(id).skips.isEmpty())
  }

  @Test
  fun deletingASkippedTask_canBeUndone() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerMonth(2)))
    repository.skip(id, 5)
    val before = task(id)
    repository.restore(repository.delete(id)!!)
    assertEquals(before, task(id))
  }

  @Test
  fun aSkippedPastDay_canStillBeMarkedDone() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.skip(id, 5)
    clock.date = day(2)
    repository.setDayDone(id, day(1), true)
    assertEquals(day(1) to ON_TIME, history(id)[1])
    val progress = ProgressHistory(repository.observeTasks().first(), day(2), clock.zone)
    assertEquals(listOf(null, 1.0, null), (0..2).map { progress.on(day(it)) })
  }

  @Test
  fun todaysCount_canBeSetAndRestored() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerDay(3)))
    repeat(2) { repository.complete(id) }
    val edited = repository.setDayCount(id, day(0), 1)!!
    assertEquals(1, task(id).open!!.doneCount)
    repository.setDayCount(id, day(0), 0)
    assertEquals(listOf(day(0) to OPEN), history(id))
    repository.restore(edited)
    assertEquals(2, task(id).open!!.doneCount)
    assertNull(repository.setDayCount(id, day(1), 1))

    val daily = repository.create(routine(RepeatRule.Daily))
    assertNull(repository.setDayCount(daily, day(0), 1))
  }

  @Test
  fun timesPerWeek_countsADayOnce_andUndoes() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerWeek(2)))
    assertTrue(repository.complete(id))
    assertFalse(repository.complete(id))
    clock.date = day(1)
    assertFalse(repository.undoComplete(id))
    assertTrue(repository.complete(id))
    assertEquals(listOf(day(0), day(1)), task(id).open!!.doneOn.sorted())
    assertTrue(repository.undoComplete(id))
    assertEquals(listOf(day(0)), task(id).open!!.doneOn.sorted())
    clock.date = day(6)
    repository.reconcileAll()
    assertEquals(listOf(day(0) to OccurrenceStatus.CLOSED, day(6) to OPEN), history(id))
  }

  @Test
  fun timesPerMonth_countsADayOnce_undoes_andTakesPastDays() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerMonth(2)))
    assertTrue(repository.complete(id))
    assertFalse(repository.complete(id))
    clock.date = LocalDate.parse("2027-01-31")
    assertTrue(repository.complete(id))
    assertEquals(listOf(day(0), clock.date), task(id).open!!.doneOn.sorted())
    assertTrue(repository.undoComplete(id))
    val edited = repository.setDayDone(id, day(26), true)!!
    assertEquals(listOf(day(0), day(26)), task(id).open!!.doneOn.sorted())
    repository.restore(edited)
    assertEquals(listOf(day(0)), task(id).open!!.doneOn.sorted())
    clock.date = LocalDate.parse("2027-02-01")
    repository.reconcileAll()
    assertEquals(listOf(day(0) to OccurrenceStatus.CLOSED, day(28) to OPEN), history(id))
  }

  @Test
  fun becomingTimesPerWeek_afterTodayWasDone_canStillBeUndone() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.complete(id)
    repository.update(id, routine(RepeatRule.TimesPerWeek(3)))
    assertEquals(listOf(day(0) to ON_TIME, day(1) to OPEN), history(id))
    assertTrue(repository.undoComplete(id))
    assertEquals(listOf(day(0) to OPEN), history(id))
    assertTrue(task(id).open!!.hasSpan)
  }

  @Test
  fun reorder_isKept_untilTheDueDateChanges() = runBlocking {
    val ids = listOf("A", "B", "C").map { repository.create(TaskDraft(TaskKind.ONE_TIME, it)) }
    assertEquals(listOf(null, null, null), ids.map { task(it).task.position })
    repository.reorder(listOf(ids[2], ids[0], ids[1]))
    assertEquals(listOf(1, 2, 0), ids.map { task(it).task.position })

    repository.update(ids[2], TaskDraft(TaskKind.ONE_TIME, "C2", "Notes"))
    assertEquals(0, task(ids[2]).task.position)
    repository.complete(ids[2])
    repository.undoComplete(ids[2])
    assertEquals(0, task(ids[2]).task.position)
    repository.update(ids[2], TaskDraft(TaskKind.ONE_TIME, "C2", dueDate = day(1)))
    assertNull(task(ids[2]).task.position)
  }

  @Test
  fun oneTimeTask_completeAndUndo_roundTrips() = runBlocking {
    val id = repository.create(TaskDraft(TaskKind.ONE_TIME, "Post"))
    val before = task(id)
    assertFalse(repository.undoComplete(id))
    assertTrue(repository.complete(id))
    assertEquals(day0, task(id).task.completedOn)
    assertEquals(clock.instant(), task(id).task.completedAt)
    assertFalse(repository.complete(id))
    assertTrue(repository.undoComplete(id))
    assertEquals(before, task(id))
  }

  @Test
  fun routine_completeAndUndo_roundTrips() = runBlocking {
    val id = repository.create(routine(RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY))))
    clock.date = day(2)
    val before = task(id)
    assertTrue(repository.complete(id))
    assertEquals(listOf(day(0) to LATE, day(7) to OPEN), history(id))
    assertTrue(repository.undoComplete(id))
    assertEquals(before, task(id))
  }

  @Test
  fun routine_cannotBeCompletedBeforeItIsDue() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    assertTrue(repository.complete(id))
    assertFalse(repository.complete(id))
    assertEquals(listOf(day(0) to ON_TIME, day(1) to OPEN), history(id))
  }

  @Test
  fun undo_doesNotReachPastAMissedEntry() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.complete(id)
    clock.date = day(2)
    assertFalse(repository.undoComplete(id))
    assertEquals(listOf(day(0) to ON_TIME, day(1) to MISSED, day(2) to OPEN), history(id))
  }

  @Test
  fun timesPerDay_countsUpAndDown() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerDay(2)))
    repeat(3) { assertTrue(repository.complete(id)) }
    assertEquals(3, task(id).open!!.doneCount)
    repeat(3) { assertTrue(repository.undoComplete(id)) }
    assertEquals(0, task(id).open!!.doneCount)
    assertFalse(repository.undoComplete(id))
  }

  @Test
  fun reconcileAll_catchesUpEveryRoutine_once() = runBlocking {
    val daily = repository.create(routine(RepeatRule.Daily))
    val weekly = repository.create(routine(RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY))))
    val oneTime = repository.create(TaskDraft(TaskKind.ONE_TIME, "Post"))
    clock.date = day(3)
    repeat(2) { repository.reconcileAll() }
    assertEquals((0..2).map { day(it) to MISSED } + (day(3) to OPEN), history(daily))
    assertEquals(listOf(day(0) to OPEN), history(weekly))
    assertTrue(history(oneTime).isEmpty())
  }

  @Test
  fun editingTheRule_keepsHistory_andCountsFromToday() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.complete(id)
    clock.date = day(2)
    repository.update(id, routine(RepeatRule.EveryNMonths(2, 31, anchor = day0)))
    assertEquals(
      listOf(day(0) to ON_TIME, day(1) to MISSED, LocalDate.parse("2027-01-31") to OPEN),
      history(id),
    )
    assertEquals(day(2), task(id).task.schedule!!.startDate)
    assertEquals(RepeatRule.EveryNMonths(2, 31, day(2)), task(id).task.schedule!!.rule)
  }

  @Test
  fun editingOnlyTheTitle_leavesTheScheduleAlone() = runBlocking {
    val rule = RepeatRule.EveryNMonths(2, 4, anchor = day0)
    val id = repository.create(routine(rule))
    clock.date = day(5)
    val before = task(id)
    repository.update(id, routine(rule.copy(anchor = day(5)), title = "Walk"))
    assertEquals(before.copy(task = before.task.copy(title = "Walk")), task(id))
  }

  @Test
  fun goodToDo_needsARule_andBehavesLikeARoutine() = runBlocking {
    assertThrows(IllegalArgumentException::class.java) {
      TaskDraft(TaskKind.GOOD_TO_DO, "Stretch")
    }
    val id = repository.create(TaskDraft(TaskKind.GOOD_TO_DO, "Stretch", rule = RepeatRule.Daily))
    assertTrue(repository.complete(id))
    assertEquals(listOf(day(0) to ON_TIME, day(1) to OPEN), history(id))
  }

  @Test
  fun delete_cascadesToHistory_andRestoreBringsItBack() = runBlocking {
    val id = repository.create(routine(RepeatRule.Daily))
    repository.complete(id)
    val before = task(id)
    val deleted = repository.delete(id)
    assertNotNull(deleted)
    assertNull(repository.getTask(id))
    val rowsLeft =
      withContext(Dispatchers.IO) {
        database.query("SELECT COUNT(*) FROM occurrences", null).use {
          it.moveToFirst()
          it.getInt(0)
        }
      }
    assertEquals(0, rowsLeft)
    repository.restore(deleted!!)
    assertEquals(before, task(id))
    assertNull(repository.delete(999))
  }

  @Test
  fun observeTasks_emitsChanges_andFiltersByKind() = runBlocking {
    val routine = repository.create(routine(RepeatRule.Daily))
    val oneTime = repository.create(TaskDraft(TaskKind.ONE_TIME, "Post"))
    assertEquals(listOf(routine, oneTime), repository.observeTasks().first().map { it.task.id })
    assertEquals(
      listOf(oneTime),
      repository.observeTasks(TaskKind.ONE_TIME).first().map { it.task.id },
    )

    // An occurrence change must reach a Flow that is already being collected.
    val done = async {
      withTimeout(5_000) {
        repository.observeTasks(TaskKind.ROUTINE).first { it.single().occurrences.size == 2 }
      }
    }
    repository.complete(routine)
    assertEquals(ON_TIME, done.await().single().occurrences.first().status)
  }

  @Test
  fun search_matchesTitleAndNotes_inEveryKind_byTitle() = runBlocking {
    repository.create(routine(RepeatRule.Daily, title = "Water plants"))
    repository.create(TaskDraft(TaskKind.ONE_TIME, "Call Sam", notes = "About the WATER bill"))
    repository.create(TaskDraft(TaskKind.GOOD_TO_DO, "drink more water", rule = RepeatRule.Daily))
    repository.create(TaskDraft(TaskKind.ONE_TIME, "Post"))
    suspend fun titles(text: String) = repository.search(text).first().map { it.task.title }
    assertEquals(listOf("Call Sam", "drink more water", "Water plants"), titles(" water "))
    assertEquals(emptyList<String>(), titles("milk"))
  }

  @Test
  fun search_treatsWildcardsAsText() = runBlocking {
    for (title in listOf("Save 50% more", "Save 500 more", "a_b", "axb", """c\d""")) {
      repository.create(TaskDraft(TaskKind.ONE_TIME, title))
    }
    suspend fun titles(text: String) = repository.search(text).first().map { it.task.title }
    assertEquals(listOf("Save 50% more"), titles("50%"))
    assertEquals(listOf("a_b"), titles("a_b"))
    assertEquals(listOf("""c\d"""), titles("""c\d"""))
  }

  @Test
  fun routineAndGoodToDo_canSwitch_andKeepHistoryAndSchedule() = runBlocking {
    val id = repository.create(routine(RepeatRule.EveryNMonths(2, 4, anchor = day0)))
    repository.complete(id)
    clock.date = day(5)
    val before = task(id)
    val draft = TaskDraft(TaskKind.GOOD_TO_DO, "Run", rule = before.task.schedule!!.rule)
    repository.update(id, draft)
    assertEquals(before.copy(task = before.task.copy(kind = TaskKind.GOOD_TO_DO)), task(id))
    repository.update(id, draft.copy(kind = TaskKind.ROUTINE))
    assertEquals(before, task(id))
  }

  @Test
  fun oneTimeTask_cannotBecomeARoutine_orBack() {
    val oneTime = TaskDraft(TaskKind.ONE_TIME, "Post")
    val routine = routine(RepeatRule.Daily)
    for ((from, to) in listOf(oneTime to routine, routine to oneTime)) {
      assertThrows(IllegalArgumentException::class.java) {
        runBlocking { repository.update(repository.create(from), to) }
      }
    }
  }

  @Test
  fun pastDay_canBeChanged_andRestored() = runBlocking {
    val id = repository.create(routine(RepeatRule.EveryNDays(5)))
    repository.complete(id)
    clock.date = day(3)
    val before = task(id)
    val edited = repository.setDayDone(id, day(2), done = true)!!
    assertEquals(listOf(day(0) to ON_TIME, day(2) to ON_TIME, day(7) to OPEN), history(id))
    repository.restore(edited)
    assertEquals(before, task(id))
    // Today is changed with complete and undoComplete.
    assertNull(repository.setDayDone(id, day(3), done = true))
  }

  @Test
  fun pastCount_canBeChanged_beforeTheTaskWasAddedToo() = runBlocking {
    val id = repository.create(routine(RepeatRule.TimesPerDay(3)))
    repository.setDayCount(id, day(-1), 2)
    repository.setDayCount(id, day(-1), 3)
    val entry = task(id).occurrences.first()
    assertEquals(listOf(day(-1), 3, 3), listOf(entry.dueDate, entry.doneCount, entry.requiredCount))
    assertEquals(0, task(id).open!!.doneCount)
    repository.setDayCount(id, day(-1), 0)
    assertEquals(listOf(day(0) to OPEN), history(id))
  }
}
