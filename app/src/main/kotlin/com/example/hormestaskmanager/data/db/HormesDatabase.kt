package com.example.hormestaskmanager.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate

/** Every version change needs a migration and a test in HormesDatabaseTest. */
@Database(
  entities =
    [
      TaskEntity::class,
      OccurrenceEntity::class,
      SkipEntity::class,
      SettingsEntity::class,
      StepEntity::class,
    ],
  version = HormesDatabase.VERSION,
  exportSchema = true,
)
@TypeConverters(DateConverters::class)
abstract class HormesDatabase : RoomDatabase() {
  abstract fun taskDao(): TaskDao

  abstract fun settingsDao(): SettingsDao

  companion object {
    const val VERSION = 8
    const val NAME = "hormes.db"

    /**
     * Good to Do items must now repeat, so those without a schedule become one-time tasks. The
     * tables stay the same.
     */
    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "UPDATE tasks SET kind = 'ONE_TIME', reminderMinute = NULL " +
              "WHERE kind = 'GOOD_TO_DO' AND rule_type IS NULL"
          )
        }
      }

    /** One-time tasks can be put in the user's own order. */
    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE tasks ADD COLUMN position INTEGER")
        }
      }

    /** For X times a week. Every existing entry keeps its values, and the new column is empty. */
    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE occurrences ADD COLUMN doneWeekdays INTEGER")
        }
      }

    /** For X times a month. Every existing entry keeps its values, and the new column is empty. */
    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE occurrences ADD COLUMN doneMonthDays INTEGER")
        }
      }

    /** For "Won't do". The existing tables stay the same. */
    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `skips` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
              "`taskId` INTEGER NOT NULL, `firstDay` INTEGER NOT NULL, `lastDay` INTEGER NOT NULL, " +
              "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_skips_taskId` ON `skips` (`taskId`)")
        }
      }

    /** For the app lock, which starts off. The existing tables stay the same. */
    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `settings` (`id` INTEGER NOT NULL, " +
              "`appLock` INTEGER NOT NULL, PRIMARY KEY(`id`))"
          )
        }
      }

    /** For checklists. The existing tables stay the same. */
    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `steps` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
              "`taskId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `text` TEXT NOT NULL, " +
              "`tickedDay` INTEGER, `tickedCount` INTEGER, " +
              "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_steps_taskId` ON `steps` (`taskId`)")
        }
      }

    /** What the app needs to open a database of any earlier version. */
    val MIGRATIONS = 
      arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
      )
  }
}

/** Dates are stored as epoch days and instants as epoch milliseconds. */
class DateConverters {
  @TypeConverter fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

  @TypeConverter fun toDate(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

  @TypeConverter fun toMillis(instant: Instant?): Long? = instant?.toEpochMilli()

  @TypeConverter fun toInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}
