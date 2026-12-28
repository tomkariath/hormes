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

  @Test
  fun version1_migratesToTheLatest_andKeepsData() = runBlocking {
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
        .addMigrations(HormesDatabase.MIGRATION_1_2, HormesDatabase.MIGRATION_2_3)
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
  fun migration1To2_movesOnlyUnscheduledGoodToDoItems_toOneTime() {
    helper.createDatabase(DB, 1).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, notes, createdAt, completedAt, completedOn) VALUES " +
          "(1, 'GOOD_TO_DO', 'Call a friend', 'Sam', 1000, NULL, NULL), " +
          "(2, 'GOOD_TO_DO', 'Sort photos', NULL, 1000, 2000, 20000), " +
          "(3, 'ONE_TIME', 'Post', NULL, 1000, NULL, NULL)"
      )
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, reminderMinute, rule_type, " +
          "rule_interval, rule_weekdays, rule_anchorDate) VALUES " +
          "(4, 'GOOD_TO_DO', 'Stretch', 1000, 540, 'DAILY', 1, 0, 20000), " +
          "(5, 'ROUTINE', 'Run', 1000, 540, 'DAILY', 1, 0, 20000)"
      )
    }

    helper.runMigrationsAndValidate(DB, 2, true, HormesDatabase.MIGRATION_1_2).use { db ->
      val rows =
        db.query("SELECT kind, title, notes, completedOn, reminderMinute FROM tasks ORDER BY id")
          .use { cursor ->
            buildList {
              while (cursor.moveToNext()) add((0..4).map { cursor.getString(it) })
            }
          }
      assertEquals(
        listOf(
          listOf("ONE_TIME", "Call a friend", "Sam", null, null),
          listOf("ONE_TIME", "Sort photos", null, "20000", null),
          listOf("ONE_TIME", "Post", null, null, null),
          listOf("GOOD_TO_DO", "Stretch", null, null, "540"),
          listOf("ROUTINE", "Run", null, null, "540"),
        ),
        rows,
      )
    }
  }

  @Test
  fun migration2To3_addsAnEmptyPosition_andKeepsTasks() {
    helper.createDatabase(DB, 2).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, dueDate) VALUES " +
          "(1, 'ONE_TIME', 'Post', 1000, 20000), (2, 'ONE_TIME', 'Call', 1000, NULL)"
      )
    }
    helper.runMigrationsAndValidate(DB, 3, true, HormesDatabase.MIGRATION_2_3).use { db ->
      val rows =
        db.query("SELECT title, dueDate, position FROM tasks ORDER BY id").use { cursor ->
          buildList { while (cursor.moveToNext()) add((0..2).map { cursor.getString(it) }) }
        }
      assertEquals(listOf(listOf("Post", "20000", null), listOf("Call", null, null)), rows)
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
        RepeatRule.EveryNDays(10),
        RepeatRule.Monthly(31),
        RepeatRule.EveryNMonths(2, 31, start),
        RepeatRule.Yearly(Month.FEBRUARY, 29),
      )
    val entities = rules.map { Schedule(it, start).toEntity() }
    assertEquals(RuleType.entries, entities.map { it.type })
    assertEquals(rules.map { Schedule(it, start) }, entities.map { it.toDomain() })
  }

  @Test
  fun rulesWithoutAFixedDay_surviveTheRoundTrip() {
    val start = LocalDate.parse("2027-01-31")
    val rules =
      listOf(
        RepeatRule.AfterCompletion(RepeatRule.Period.WEEK),
        RepeatRule.AfterCompletion(RepeatRule.Period.MONTH),
        RepeatRule.AfterCompletion(RepeatRule.Period.MONTH, 6),
        RepeatRule.AfterCompletion(RepeatRule.Period.YEAR),
      )
    assertEquals(
      rules.map { Schedule(it, start) },
      rules.map { Schedule(it, start).toEntity().toDomain() },
    )
  }

  private companion object {
    const val DB = "migration-test.db"
  }
}
