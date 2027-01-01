package com.example.hormestaskmanager.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.StepDraft
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChecklistTest {

  private class TestClock(var date: LocalDate) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    override fun instant(): Instant = date.atTime(9, 0).toInstant(ZoneOffset.UTC)
  }

  /** A Monday. */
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

  private fun draft(rule: RepeatRule?, vararg steps: String) =
    TaskDraft(
      if (rule == null) TaskKind.ONE_TIME else TaskKind.ROUTINE,
      "Clean",
      rule = rule,
      steps = steps.map { StepDraft(it) },
    )

  private suspend fun task(id: Long): TaskWithHistory = repository.getTask(id)!!

  private suspend fun checklist(id: Long): Checklist =
    task(id).let { Checklist(it.task.steps, Round.of(it.shownEntry(clock.date), clock.date)) }

  /** One character for each step, x if it is ticked. */
  private suspend fun ticks(id: Long): String =
    checklist(id).let { list -> list.steps.joinToString("") { if (list.isTicked(it)) "x" else "-" } }

  private suspend fun set(id: Long, index: Int, done: Boolean = true): Boolean =
    repository.setStepDone(id, task(id).task.steps[index].id, done)

  private suspend fun nextDay(days: Long = 1) {
    clock.date = clock.date.plusDays(days)
    repository.reconcileAll()
  }

  @Test
  fun editing_keepsTicks_andDropsBlankSteps() = runBlocking {
    val id = repository.create(draft(null, " Kitchen ", " ", "Bath", "Hall"))
    assertEquals(listOf("Kitchen", "Bath", "Hall"), task(id).task.steps.map { it.text })
    set(id, 1)
    val (kitchen, bath) = task(id).task.steps
    repository.update(
      id,
      draft(null)
        .copy(
          steps =
            listOf(
              StepDraft("Bathroom", bath.id),
              StepDraft("Garden"),
              StepDraft("Kitchen", kitchen.id),
            )
        ),
    )
    assertEquals(listOf("Bathroom", "Garden", "Kitchen"), task(id).task.steps.map { it.text })
    assertEquals("x--", ticks(id))
  }

  @Test
  fun oneTime_lastStepCompletes_andUntickingReopens() = runBlocking {
    val id = repository.create(draft(null, "A", "B"))
    assertFalse(set(id, 1))
    assertNull(task(id).task.completedAt)
    assertTrue(set(id, 0))
    assertNotNull(task(id).task.completedAt)
    nextDay(40)
    assertEquals("xx", ticks(id))
    assertFalse(set(id, 0, done = false))
    assertNull(task(id).task.completedAt)
    assertEquals("-x", ticks(id))
  }

  @Test
  fun doneWithStepsLeft_staysDone_whenAStepChanges() = runBlocking {
    val id = repository.create(draft(RepeatRule.Daily, "A", "B"))
    set(id, 0)
    repository.complete(id)
    assertEquals("x-", ticks(id))
    set(id, 0, done = false)
    assertTrue(task(id).shownEntry(day0)!!.isDoneFor(day0))
    set(id, 0)
    assertFalse(set(id, 1))
    assertEquals(1, task(id).occurrences.count { it.status == OccurrenceStatus.ON_TIME })
  }

  @Test
  fun repeating_clearsForTheNextDueDate() = runBlocking {
    val id = repository.create(draft(RepeatRule.Daily, "A", "B"))
    set(id, 0)
    nextDay()
    assertEquals("--", ticks(id))
    set(id, 0)
    assertTrue(set(id, 1))
    assertEquals("xx", ticks(id))
    nextDay()
    assertEquals("--", ticks(id))
    assertEquals(
      listOf(OccurrenceStatus.MISSED, OccurrenceStatus.ON_TIME, OccurrenceStatus.OPEN),
      task(id).occurrences.map { it.status },
    )
  }

  @Test
  fun overdue_keepsTicks_andNotDueYet_cantBeTicked() = runBlocking {
    val id = repository.create(draft(RepeatRule.EveryNDays(5), "A", "B"))
    set(id, 0)
    nextDay(2)
    assertEquals("x-", ticks(id))
    assertTrue(set(id, 1))
    assertEquals(OccurrenceStatus.LATE, task(id).occurrences.first().status)
    nextDay()
    assertEquals("--", ticks(id))
    assertFalse(set(id, 0))
    assertEquals("--", ticks(id))
  }

  @Test
  fun timesPerDay_eachCountHasItsOwnRound() = runBlocking {
    val id = repository.create(draft(RepeatRule.TimesPerDay(2), "A", "B"))
    suspend fun count() = task(id).open!!.doneCount
    val last = task(id).task.steps[1].id
    set(id, 0)
    assertTrue(set(id, 1))
    assertEquals(1, count())
    assertEquals("--", ticks(id))

    repository.undoLastStep(id, last)
    assertEquals(0, count())
    assertEquals("x-", ticks(id))

    set(id, 1)
    set(id, 0)
    assertTrue(set(id, 1))
    assertEquals(2, count())
    assertEquals("xx", ticks(id))
    set(id, 0, done = false)
    assertEquals(1, count())
    assertEquals("-x", ticks(id))
  }

  @Test
  fun timesPerWeek_clearsEachDay() = runBlocking {
    val id = repository.create(draft(RepeatRule.TimesPerWeek(2), "A"))
    assertTrue(set(id, 0))
    nextDay()
    assertEquals("-", ticks(id))
    assertTrue(set(id, 0))
    assertEquals(2, task(id).open!!.doneCount)
    set(id, 0, done = false)
    assertEquals(setOf(day0), task(id).open!!.doneOn)
  }

  @Test
  fun skipped_cantBeTicked() = runBlocking {
    val id = repository.create(draft(RepeatRule.Daily, "A"))
    repository.skip(id, 1)
    assertFalse(set(id, 0))
    assertEquals("-", ticks(id))
  }

  @Test
  fun deleteAndRestore_keepsSteps() = runBlocking {
    val id = repository.create(draft(RepeatRule.Daily, "A", "B"))
    set(id, 1)
    val before = task(id)
    val deleted = repository.delete(id)!!
    repository.restore(deleted)
    assertEquals(before, task(id))
  }
}
