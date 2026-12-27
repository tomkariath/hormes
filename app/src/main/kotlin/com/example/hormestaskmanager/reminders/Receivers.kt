package com.example.hormestaskmanager.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.hormestaskmanager.HormesApp
import kotlinx.coroutines.launch

/** Runs when a task's alarm goes off. */
class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val id = intent.getLongExtra(EXTRA_TASK_ID, 0)
    runAsync(context) { onAlarm(id) }
  }

  companion object {
    const val EXTRA_TASK_ID = "taskId"
  }
}

/**
 * Sets the alarms again after a restart or an app update, which drop them, when the time or time
 * zone changes, and when the user allows exact alarms.
 */
class RescheduleReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action in ACTIONS) runAsync(context) { rescheduleAll() }
  }

  private companion object {
    val ACTIONS =
      setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        // AlarmManager's constant for this needs Android 12.
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
      )
  }
}

/** Keeps the process alive until [block] is done. */
private fun BroadcastReceiver.runAsync(context: Context, block: suspend Reminders.() -> Unit) {
  val container = (context.applicationContext as HormesApp).container
  val result = goAsync()
  container.scope.launch {
    try {
      container.reminders.block()
    } finally {
      result.finish()
    }
  }
}
