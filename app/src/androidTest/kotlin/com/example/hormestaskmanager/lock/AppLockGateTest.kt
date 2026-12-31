package com.example.hormestaskmanager.lock

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import com.example.hormestaskmanager.data.SettingsRepository
import com.example.hormestaskmanager.data.db.HormesDatabase
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class AppLockGateTest {

  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private class FakePhoneLock : PhoneLock {
    override var isSet = true
    var accepts = true
    var asked = 0

    override fun ask(onSuccess: () -> Unit) {
      asked++
      if (accepts) onSuccess()
    }
  }

  private val phone = FakePhoneLock()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var now = Duration.ZERO
  private lateinit var database: HormesDatabase
  private lateinit var lock: AppLock

  private fun start(on: Boolean) {
    database = Room.inMemoryDatabaseBuilder(rule.activity, HormesDatabase::class.java).build()
    val settings = SettingsRepository(database)
    runBlocking { settings.setAppLock(on) }
    lock = AppLock(settings, scope) { now }
    rule.setContent {
      AppLockGate(lock, phone) { isOn, onToggle ->
        var draft by rememberSaveable { mutableStateOf("") }
        Column {
          TextButton(onClick = onToggle) { Text(if (isOn) "Lock is on" else "Lock is off") }
          TextField(draft, { draft = it })
        }
      }
    }
  }

  @After
  fun tearDown() {
    scope.cancel()
    database.close()
  }

  private fun waitForText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 5_000)

  @Test
  fun staysLocked_untilUnlocked_andKeepsADraftWhenItLocksAgain() {
    phone.accepts = false
    start(on = true)
    waitForText("Hormes is locked")
    rule.waitForIdle()
    assertEquals(1, phone.asked)
    rule.onNodeWithText("Lock is on").assertDoesNotExist()
    phone.accepts = true
    rule.onNodeWithText("Unlock").performClick()
    waitForText("Lock is on")
    rule.onNode(hasSetTextAction()).performTextInput("half a title")

    phone.accepts = false
    rule.runOnUiThread {
      lock.onLeave()
      now += 5.minutes
      lock.onReturn()
    }
    waitForText("Hormes is locked")
    rule.onNodeWithText("half a title").assertDoesNotExist()
    phone.accepts = true
    rule.onNodeWithText("Unlock").performClick()
    waitForText("half a title")
  }

  @Test
  fun turningItOnOrOff_needsThePhonesLock() {
    start(on = false)
    waitForText("Lock is off")
    phone.accepts = false
    rule.onNodeWithText("Lock is off").performClick()
    rule.onNodeWithText("Turn on").performClick()
    rule.waitForIdle()
    rule.onNodeWithText("Lock is off").assertExists()
    phone.accepts = true
    rule.onNodeWithText("Lock is off").performClick()
    rule.onNodeWithText("Turn on").performClick()
    waitForText("Lock is on")

    phone.accepts = false
    rule.onNodeWithText("Lock is on").performClick()
    rule.waitForIdle()
    rule.onNodeWithText("Lock is on").assertExists()
    phone.accepts = true
    rule.onNodeWithText("Lock is on").performClick()
    waitForText("Lock is off")
  }

  @Test
  fun withoutAPhoneLock_itCantBeTurnedOn() {
    phone.isSet = false
    start(on = false)
    waitForText("Lock is off")
    rule.onNodeWithText("Lock is off").performClick()
    waitForText("Your phone has no lock")
    rule.onNodeWithText("OK").performClick()
    rule.onNodeWithText("Lock is off").assertExists()
    assertEquals(0, phone.asked)
  }

  @Test
  fun ifThePhoneLockWasRemoved_opensAndTurnsOff() {
    phone.isSet = false
    start(on = true)
    waitForText("App lock is off")
    rule.onNodeWithText("OK").performClick()
    waitForText("Lock is off")
    assertEquals(0, phone.asked)
  }
}
