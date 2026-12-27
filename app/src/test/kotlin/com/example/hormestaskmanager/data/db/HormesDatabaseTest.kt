package com.example.hormestaskmanager.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Schedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HormesDatabaseTest {

  @get:Rule
  val helper =
    MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), HormesDatabase::class.java)

  /** Future migrations start from a database made this way, from the exported schema. */
  @Test
  fun version1_opensFromItsExportedSchema_andKeepsData() = runBlocking {
    helper.createDatabase(DB, 1).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, rule_type, rule_interval, rule_weekdays, " +
          "rule_anchorDate) VALUES (1, 'ROUTINE', 'Run', 1000, 'WEEKDAYS', 1, 21, 20000)"
      )
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt) VALUES (2, 'ONE_TIME', 'Post', 1000)"
      )
      db.execSQL(
        "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount) " +
          "VALUES (1, 20000, 'MISSED', 0, 1)"
      )
    }

    val database =
      Room.databaseBuilder(ApplicationProvider.getApplicationContext(), HormesDatabase::class.java, DB)
        .build()
    try {
      val run = database.taskDao().get(1)!!.toDomain()
      assertEquals(
        RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
        run.task.schedule!!.rule,
      )
      assertEquals(OccurrenceStatus.MISSED, run.occurrences.single().status)
      assertEquals(LocalDate.ofEpochDay(20000), run.occurrences.single().dueDate)
      assertNull(database.taskDao().get(2)!!.toDomain().task.schedule)
    } finally {
      database.close()
    }
  }

  @Test
  fun everyRuleType_survivesTheRoundTrip() {
    val start = LocalDate.parse("2027-01-31")
    val rules =
      listOf(
        RepeatRule.Daily,
        RepeatRule.TimesPerDay(3),
        RepeatRule.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)),
        RepeatRule.Weekly(DayOfWeek.SUNDAY),
        RepeatRule.EveryNDays(10),
        RepeatRule.Monthly(31),
        RepeatRule.EveryNMonths(2, 31, start),
        RepeatRule.Yearly(Month.FEBRUARY, 29),
      )
    val entities = rules.map { Schedule(it, start).toEntity() }
    assertEquals(RuleType.entries, entities.map { it.type })
    assertEquals(rules.map { Schedule(it, start) }, entities.map { it.toDomain() })
  }

  private companion object {
    const val DB = "migration-test.db"
  }
}
