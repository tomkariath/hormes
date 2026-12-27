package com.example.hormestaskmanager

import android.content.Context
import androidx.room.Room
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import java.time.Clock

/**
 * Manual dependency container, created once in [HormesApp]. The [clock] is injected everywhere so
 * tests can fix today's date.
 */
class AppContainer(context: Context, val clock: Clock = SystemClock) {

  private val database: HormesDatabase by lazy {
    Room.databaseBuilder(
        context.applicationContext,
        HormesDatabase::class.java,
        HormesDatabase.NAME,
      )
      .addMigrations(HormesDatabase.MIGRATION_1_2)
      .build()
  }

  val taskRepository: TaskRepository by lazy { TaskRepository(database, clock) }
}
