package com.example.hormestaskmanager.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate

/** Every version change needs a migration and a test in HormesDatabaseTest. */
@Database(
  entities = [TaskEntity::class, OccurrenceEntity::class],
  version = 1,
  exportSchema = true,
)
@TypeConverters(DateConverters::class)
abstract class HormesDatabase : RoomDatabase() {
  abstract fun taskDao(): TaskDao

  companion object {
    const val NAME = "hormes.db"
  }
}

/** Dates are stored as epoch days and instants as epoch milliseconds. */
class DateConverters {
  @TypeConverter fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

  @TypeConverter fun toDate(epochDay: Long?): LocalDate? = epochDay?.let(LocalDate::ofEpochDay)

  @TypeConverter fun toMillis(instant: Instant?): Long? = instant?.toEpochMilli()

  @TypeConverter fun toInstant(millis: Long?): Instant? = millis?.let(Instant::ofEpochMilli)
}
