package com.example.hormestaskmanager.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.hormestaskmanager.MainActivity
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.data.SettingsRepository
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.domain.Span
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.domain.needsReminder
import com.example.hormestaskmanager.domain.nextReminderAt
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps one alarm per task, set for its next reminder, and posts the notifications.
 *
 * This uses AlarmManager because a reminder has to come at a set minute. WorkManager is made for
 * work that can wait, and can run 15 minutes late or more.
 */
class Reminders(
  private val context: Context,
  private val repository: TaskRepository,
  private val settings: SettingsRepository,
  private val clock: Clock,
) {
  private val alarms = context.getSystemService(AlarmManager::class.java)
  private val notifications = context.getSystemService(NotificationManager::class.java)

  private val mutex = Mutex()
  /** What was set since the process started. Null means that the task has no alarm. */
  private val scheduled = mutableMapOf<Long, Instant?>()

  /** Updates the alarms after every change to the tasks. Never returns. */
  suspend fun keepUpToDate() {
    repository.observeTasks().collect { sync(it) }
  }

  /** Sets every alarm again, because the phone dropped them or the clock changed. */
  suspend fun rescheduleAll() {
    repository.reconcileAll()
    val tasks = repository.observeTasks().first()
    mutex.withLock { scheduled.clear() }
    sync(tasks)
  }

  /** Handles the alarm of the task with this [id]: reminds the user and sets the next alarm. */
  suspend fun onAlarm(id: Long) {
    repository.reconcileAll()
    repository.getTask(id)?.takeIf { it.needsReminder(now()) }?.let { notify(it) }
    sync(repository.observeTasks().first())
  }

  private suspend fun sync(tasks: List<TaskWithHistory>) =
    mutex.withLock {
      val now = now()
      val next = tasks.associate { it.task.id to it.nextReminderAt(now)?.atZone(clock.zone)?.toInstant() }
      for (id in scheduled.keys - next.keys) {
        cancelAlarm(id)
        scheduled.remove(id)
      }
      for ((id, time) in next) {
        if (id in scheduled && scheduled[id] == time) continue
        if (time == null) cancelAlarm(id) else setAlarm(id, time)
        scheduled[id] = time
      }

      // Take down the notifications of tasks that were done, deleted or moved in the meantime.
      val waiting = tasks.filter { it.needsReminder(now) }.map { it.task.id.toInt() }.toSet()
      notifications.activeNotifications.filter { it.id !in waiting }.forEach { notifications.cancel(it.id) }
    }

  private fun setAlarm(id: Long, time: Instant) {
    val intent = alarmIntent(id)
    val millis = time.toEpochMilli()
    if (context.canRemindExactly()) {
      alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
    } else {
      alarms.setWindow(AlarmManager.RTC_WAKEUP, millis, WINDOW_MILLIS, intent)
    }
  }

  private fun cancelAlarm(id: Long) = alarms.cancel(alarmIntent(id))

  private fun alarmIntent(id: Long): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      id.toInt(),
      Intent(context, ReminderReceiver::class.java).putExtra(ReminderReceiver.EXTRA_TASK_ID, id),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  private suspend fun notify(item: TaskWithHistory) {
    // Creating a channel that exists does nothing.
    notifications.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.reminder_channel),
        NotificationManager.IMPORTANCE_HIGH,
      )
    )
    val openApp =
      PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
      )
    val open = item.open
    val text =
      if (open != null && (open.requiredCount > 1 || open.hasSpan)) {
        context.getString(
          when (open.span) {
            Span.WEEK -> R.string.week_count
            Span.MONTH -> R.string.month_count
            null -> R.string.reminder_count
          },
          open.doneCount,
          open.requiredCount,
        )
      } else {
        item.task.notes
      }
    val builder =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(item.task.title)
        .setContentText(text)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(openApp)
        .setAutoCancel(true)
    if (settings.appLock.first()) {
      // Android shows this one on the lock screen if the phone hides sensitive content there.
      builder
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setPublicVersion(
          NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_hidden))
            .build()
        )
    }
    notifications.notify(item.task.id.toInt(), builder.build())
  }

  private fun now(): LocalDateTime = LocalDateTime.now(clock)

  private companion object {
    const val CHANNEL_ID = "reminders"
    /** The shortest window that Android allows. */
    const val WINDOW_MILLIS = 10 * 60 * 1000L
  }
}

/** Whether the user lets the app set exact alarms. Needed since Android 12, off since 14. */
fun Context.canRemindExactly(): Boolean =
  Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
