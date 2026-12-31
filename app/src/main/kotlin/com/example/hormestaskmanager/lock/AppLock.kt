package com.example.hormestaskmanager.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.hormestaskmanager.data.SettingsRepository
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Whether the app has to be unlocked. It lives as long as the process, so a closed app starts locked.
 * This only guards the screen: the database and backup files are not encrypted.
 */
class AppLock(
  private val settings: SettingsRepository,
  private val scope: CoroutineScope,
  /** Time since the phone started, asleep or not. Unlike the clock, the user can't change it. */
  private val elapsed: () -> Duration,
) {
  /** Null until it is read. */
  val isOn: StateFlow<Boolean?> = settings.appLock.stateIn(scope, SharingStarted.Eagerly, null)

  /** Only matters while the lock is on. Compose state, so no frame is drawn with an old value. */
  var isUnlocked by mutableStateOf(false)
    private set

  private var leftAt: Duration? = null

  fun unlock() {
    isUnlocked = true
  }

  fun turnOn() {
    // First, so that it doesn't lock at once.
    unlock()
    scope.launch { settings.setAppLock(true) }
  }

  fun turnOff() {
    unlock()
    scope.launch { settings.setAppLock(false) }
  }

  /** Call it when the app is no longer visible. */
  fun onLeave() {
    leftAt = elapsed()
  }

  /** Call it when the app becomes visible, before it draws. */
  fun onReturn() {
    val left = leftAt ?: return
    leftAt = null
    if (elapsed() - left >= TIMEOUT) isUnlocked = false
  }

  companion object {
    /** How long the app can be left before it locks. */
    val TIMEOUT = 5.minutes
  }
}
