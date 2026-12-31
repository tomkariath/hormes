package com.example.hormestaskmanager

import android.content.Context
import androidx.room.Room
import com.example.hormestaskmanager.data.Backups
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.reminders.Reminders
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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
      .addMigrations(*HormesDatabase.MIGRATIONS)
      .build()
  }

  val taskRepository: TaskRepository by lazy { TaskRepository(database, clock) }

  val backups: Backups by lazy { Backups(context.applicationContext, taskRepository) }

  val reminders: Reminders by lazy {
    Reminders(context.applicationContext, taskRepository, clock)
  }

  /** For work that goes on after a screen is closed. */
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
