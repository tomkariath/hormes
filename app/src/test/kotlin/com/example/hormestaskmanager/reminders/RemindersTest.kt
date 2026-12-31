package com.example.hormestaskmanager.reminders

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hormestaskmanager.data.SettingsRepository
import com.example.hormestaskmanager.data.TaskRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(AndroidJUnit4::class)
class RemindersTest {

  private class TestClock(var now: LocalDateTime) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this

    override fun instant(): Instant = now.toInstant(ZoneOffset.UTC)
  }

  private val today = LocalDate.parse("2027-01-04")
  private val nine = today.atTime(9, 0)
  private val clock = TestClock(today.atTime(8, 0))
  private val app: Application = ApplicationProvider.getApplicationContext()
  private val alarmManager = shadowOf(app.getSystemService(AlarmManager::class.java))
  private val notificationManager = app.getSystemService(NotificationManager::class.java)
  private lateinit var database: HormesDatabase
  private lateinit var repository: TaskRepository
  private lateinit var settings: SettingsRepository
  private lateinit var reminders: Reminders

  @Before
  fun setUp() {
    ShadowAlarmManager.setCanScheduleExactAlarms(true)
    database = Room.inMemoryDatabaseBuilder(app, HormesDatabase::class.java).build()
    repository = TaskRepository(database, clock)
    settings = SettingsRepository(database)
    reminders = Reminders(app, repository, settings, clock)
  }

  @After fun tearDown() = database.close()

  private suspend fun create(rule: RepeatRule = RepeatRule.Daily) =
    repository.create(
      TaskDraft(TaskKind.GOOD_TO_DO, "Stretch", notes = "Back", reminderMinute = 540, rule = rule)
    )

  private fun alarmTimes(): List<LocalDateTime> =
    alarmManager.scheduledAlarms.map {
      LocalDateTime.ofInstant(Instant.ofEpochMilli(it.triggerAtMs), ZoneOffset.UTC)
    }

  private fun shownTitles() =
    notificationManager.activeNotifications.map {
      it.notification.extras.getString(Notification.EXTRA_TITLE)
    }

  @Test
  fun alarm_notifies_andSetsTheNextOne() = runBlocking {
    val id = create()
    reminders.rescheduleAll()
    assertEquals(listOf(nine), alarmTimes())

    clock.now = nine
    reminders.onAlarm(id)
    assertEquals(listOf<String?>("Stretch"), shownTitles())
    assertEquals(listOf(nine.plusDays(1)), alarmTimes())
  }

  @Test
  fun withAppLock_theLockScreenVersionHasNoTaskName() = runBlocking {
    val id = create()
    clock.now = nine
    reminders.onAlarm(id)
    assertEquals(null, notificationManager.activeNotifications.single().notification.publicVersion)

    settings.setAppLock(true)
    reminders.onAlarm(id)
    val shown = notificationManager.activeNotifications.single().notification
    assertEquals(Notification.VISIBILITY_PRIVATE, shown.visibility)
    val hidden = shown.publicVersion.extras
    assertEquals("Task reminder", hidden.getString(Notification.EXTRA_TITLE))
    assertEquals(null, hidden.getString(Notification.EXTRA_TEXT))
    assertEquals(listOf<String?>("Stretch"), shownTitles())
  }

  @Test
  fun doneTask_isNotNotified_andItsNotificationIsTakenDown() = runBlocking {
    val id = create()
    clock.now = nine
    reminders.onAlarm(id)
    repository.complete(id)
    reminders.rescheduleAll()
    assertEquals(emptyList<String?>(), shownTitles())
    reminders.onAlarm(id)
    assertEquals(emptyList<String?>(), shownTitles())
    assertEquals(listOf(nine.plusDays(1)), alarmTimes())
  }

  @Test
  fun lateAlarm_afterMidnight_stillRemindsOfTheNewDay() = runBlocking {
    val id = create()
    clock.now = nine.plusDays(3)
    reminders.onAlarm(id)
    assertEquals(listOf<String?>("Stretch"), shownTitles())
    assertEquals(listOf(nine.plusDays(4)), alarmTimes())
  }

  @Test
  fun deletedTask_losesItsAlarm() = runBlocking {
    val id = create()
    val other = create(RepeatRule.EveryNDays(2))
    reminders.onAlarm(other)
    assertEquals(2, alarmTimes().size)
    repository.delete(id)
    reminders.onAlarm(other)
    assertEquals(1, alarmTimes().size)
  }

  @Test
  fun withoutExactAlarms_usesATenMinuteWindow() = runBlocking {
    ShadowAlarmManager.setCanScheduleExactAlarms(false)
    create()
    reminders.rescheduleAll()
    assertEquals(10 * 60 * 1000L, alarmManager.scheduledAlarms.single().windowLengthMs)
    assertEquals(listOf(nine), alarmTimes())
  }
}
