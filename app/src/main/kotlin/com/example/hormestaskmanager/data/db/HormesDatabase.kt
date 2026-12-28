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
  entities = [TaskEntity::class, OccurrenceEntity::class],
  version = 3,
  exportSchema = true,
)
@TypeConverters(DateConverters::class)
abstract class HormesDatabase : RoomDatabase() {
  abstract fun taskDao(): TaskDao

  companion object {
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
  }
}

/** Dates are stored as epoch days and instants as epoch milliseconds. */
class DateConverters {
  @TypeConverter fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

  @TypeConverter fun toDate(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

  @TypeConverter fun toMillis(instant: Instant?): Long? = instant?.toEpochMilli()

  @TypeConverter fun toInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}
