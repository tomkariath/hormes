package com.example.hormestaskmanager.lock

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.hormestaskmanager.data.SettingsRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLockTest {

  private var now: Duration = 1.hours
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private lateinit var database: HormesDatabase
  private lateinit var lock: AppLock

  @Before
  fun setUp() {
    database =
      Room.inMemoryDatabaseBuilder(
          ApplicationProvider.getApplicationContext(),
          HormesDatabase::class.java,
        )
        .build()
    lock = newProcess()
  }

  @After
  fun tearDown() {
    scope.cancel()
    database.close()
  }

  private fun newProcess() = AppLock(SettingsRepository(database), scope) { now }

  private fun waitUntilOn(on: Boolean, lock: AppLock = this.lock) = runBlocking {
    withTimeout(5_000) { lock.isOn.first { it == on } }
  }

  private fun leaveFor(time: Duration) {
    lock.onLeave()
    now += time
    lock.onReturn()
  }

  @Test
  fun isOffByDefault_andTurningItOnDoesNotLockAtOnce() {
    waitUntilOn(false)
    lock.turnOn()
    waitUntilOn(true)
    assertTrue(lock.isUnlocked)
    lock.turnOff()
    waitUntilOn(false)
  }

  @Test
  fun locksAfterFiveMinutesAway_notSooner() {
    lock.unlock()
    leaveFor(5.minutes - 1.seconds)
    assertTrue(lock.isUnlocked)
    // Each break counts on its own, and time in the app doesn't count.
    now += 1.hours
    leaveFor(5.minutes - 1.seconds)
    assertTrue(lock.isUnlocked)
    leaveFor(5.minutes)
    assertFalse(lock.isUnlocked)
    // Coming back again soon doesn't unlock it.
    leaveFor(1.seconds)
    assertFalse(lock.isUnlocked)
  }

  @Test
  fun aNewProcess_startsLocked() {
    lock.turnOn()
    waitUntilOn(true)
    val next = newProcess()
    waitUntilOn(true, next)
    assertFalse(next.isUnlocked)
  }
}
