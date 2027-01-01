package com.example.hormestaskmanager.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.hormestaskmanager.domain.Occurrence
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Span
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
        .addMigrations(*HormesDatabase.MIGRATIONS)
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

  private fun dump(db: SupportSQLiteDatabase, table: String): List<Map<String, String?>> =
    db.query("SELECT * FROM $table ORDER BY id").use { cursor ->
      buildList {
        while (cursor.moveToNext()) {
          add(cursor.columnNames.associateWith { cursor.getString(cursor.getColumnIndexOrThrow(it)) })
        }
      }
    }

  @Test
  fun migration3To4_changesNoExistingValue() {
    val tasks: List<Map<String, String?>>
    val occurrences: List<Map<String, String?>>
    helper.createDatabase(DB, 3).use { db ->
      RuleType.entries.filter { it != RuleType.TIMES_PER_WEEK && it != RuleType.TIMES_PER_MONTH }.forEachIndexed { index, type ->
        db.execSQL(
          "INSERT INTO tasks (kind, title, notes, createdAt, reminderMinute, rule_type, " +
            "rule_interval, rule_weekdays, rule_dayOfMonth, rule_month, rule_anchorDate) VALUES " +
            "('ROUTINE', 'Task $index', 'Notes', 1000, 540, '$type', 3, 21, 5, 6, 20000)"
        )
      }
      db.execSQL(
        "INSERT INTO tasks (kind, title, createdAt, dueDate, completedAt, completedOn, position) " +
          "VALUES ('ONE_TIME', 'Post', 1000, 20001, 2000, 20001, 4)"
      )
      OccurrenceStatus.entries.forEachIndexed { index, status ->
        db.execSQL(
          "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount, " +
            "completedAt, completedOn) VALUES (1, ${20000 + index}, '$status', 2, 3, 3000, 20002)"
        )
      }
      tasks = dump(db, "tasks")
      occurrences = dump(db, "occurrences")
    }
    helper.runMigrationsAndValidate(DB, 4, true, HormesDatabase.MIGRATION_3_4).use { db ->
      assertEquals(tasks, dump(db, "tasks"))
      assertEquals(occurrences.map { it + ("doneWeekdays" to null) }, dump(db, "occurrences"))
    }
  }

  @Test
  fun migration4To5_changesNoExistingValue() {
    val tasks: List<Map<String, String?>>
    val occurrences: List<Map<String, String?>>
    helper.createDatabase(DB, 4).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, rule_type, rule_interval, rule_weekdays, " +
          "rule_anchorDate) VALUES (1, 'ROUTINE', 'Gym', 1000, 'TIMES_PER_WEEK', 3, 0, 20000)"
      )
      db.execSQL(
        "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount, completedAt, " +
          "completedOn, doneWeekdays) VALUES (1, 20000, 'ON_TIME', 1, 1, 3000, 20000, NULL), " +
          "(1, 20001, 'OPEN', 2, 3, NULL, NULL, 10)"
      )
      tasks = dump(db, "tasks")
      occurrences = dump(db, "occurrences")
    }
    helper.runMigrationsAndValidate(DB, 5, true, HormesDatabase.MIGRATION_4_5).use { db ->
      assertEquals(tasks, dump(db, "tasks"))
      assertEquals(occurrences.map { it + ("doneMonthDays" to null) }, dump(db, "occurrences"))
    }
  }

  @Test
  fun migration5To6_changesNoExistingValue_andAddsEmptySkips() {
    val tasks: List<Map<String, String?>>
    val occurrences: List<Map<String, String?>>
    helper.createDatabase(DB, 5).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, rule_type, rule_interval, rule_weekdays, " +
          "rule_anchorDate) VALUES (1, 'ROUTINE', 'Gym', 1000, 'TIMES_PER_MONTH', 3, 0, 20000)"
      )
      db.execSQL(
        "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount, completedAt, " +
          "completedOn, doneMonthDays) VALUES (1, 20000, 'ON_TIME', 1, 1, 3000, 20000, NULL), " +
          "(1, 20001, 'OPEN', 2, 3, NULL, NULL, 10)"
      )
      tasks = dump(db, "tasks")
      occurrences = dump(db, "occurrences")
    }
    helper.runMigrationsAndValidate(DB, 6, true, HormesDatabase.MIGRATION_5_6).use { db ->
      assertEquals(tasks, dump(db, "tasks"))
      assertEquals(occurrences, dump(db, "occurrences"))
      assertEquals(emptyList<Map<String, String?>>(), dump(db, "skips"))
    }
  }

  @Test
  fun migration6To7_changesNoExistingValue_andAddsEmptySettings() {
    val tables = listOf("tasks", "occurrences", "skips")
    val before: List<List<Map<String, String?>>>
    helper.createDatabase(DB, 6).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, rule_type, rule_interval, rule_weekdays, " +
          "rule_anchorDate) VALUES (1, 'ROUTINE', 'Gym', 1000, 'DAILY', 1, 0, 20000)"
      )
      db.execSQL(
        "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount) VALUES " +
          "(1, 20000, 'SKIPPED', 0, 1), (1, 20001, 'OPEN', 0, 1)"
      )
      db.execSQL("INSERT INTO skips (taskId, firstDay, lastDay) VALUES (1, 20000, 20000)")
      before = tables.map { dump(db, it) }
    }
    helper.runMigrationsAndValidate(DB, 7, true, HormesDatabase.MIGRATION_6_7).use { db ->
      assertEquals(before, tables.map { dump(db, it) })
      assertEquals(emptyList<Map<String, String?>>(), dump(db, "settings"))
    }
  }

  @Test
  fun migration7To8_changesNoExistingValue_andAddsEmptySteps() {
    val tables = listOf("tasks", "occurrences", "skips", "settings")
    val before: List<List<Map<String, String?>>>
    helper.createDatabase(DB, 7).use { db ->
      db.execSQL(
        "INSERT INTO tasks (id, kind, title, createdAt, rule_type, rule_interval, rule_weekdays, " +
          "rule_anchorDate) VALUES (1, 'ROUTINE', 'Gym', 1000, 'DAILY', 1, 0, 20000)"
      )
      db.execSQL(
        "INSERT INTO occurrences (taskId, dueDate, status, doneCount, requiredCount) VALUES " +
          "(1, 20000, 'SKIPPED', 0, 1), (1, 20001, 'OPEN', 0, 1)"
      )
      db.execSQL("INSERT INTO skips (taskId, firstDay, lastDay) VALUES (1, 20000, 20000)")
      db.execSQL("INSERT INTO settings (id, appLock) VALUES (1, 1)")
      before = tables.map { dump(db, it) }
    }
    helper.runMigrationsAndValidate(DB, 8, true, HormesDatabase.MIGRATION_7_8).use { db ->
      assertEquals(before, tables.map { dump(db, it) })
      assertEquals(emptyList<Map<String, String?>>(), dump(db, "steps"))
    }
  }

  @Test
  fun timesPerMonthEntry_survivesTheRoundTrip() {
    val first = LocalDate.parse("2027-01-01")
    val none = Occurrence(first, span = Span.MONTH)
    val ends = none.withDay(first, true).withDay(first.plusDays(30), true)
    val lateStart = Occurrence(first.plusDays(9), span = Span.MONTH).withDay(first.plusDays(20), true)
    for (entry in listOf(none, ends, lateStart)) {
      assertEquals(entry, entry.toEntity(1).toDomain())
    }
  }

  @Test
  fun timesPerWeekEntry_survivesTheRoundTrip() {
    val monday = LocalDate.parse("2027-01-04")
    val none = Occurrence(monday, span = Span.WEEK)
    val two = none.withDay(monday, true).withDay(monday.plusDays(4), true)
    for (entry in listOf(none, two, Occurrence(monday))) {
      assertEquals(entry, entry.toEntity(1).toDomain())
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
        RepeatRule.TimesPerWeek(3),
        RepeatRule.TimesPerMonth(31),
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
