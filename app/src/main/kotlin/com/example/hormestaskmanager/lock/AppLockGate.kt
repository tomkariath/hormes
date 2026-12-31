package com.example.hormestaskmanager.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hormestaskmanager.R
import kotlinx.coroutines.flow.first

private enum class LockDialog {
  TURN_ON,
  NEEDS_PHONE_LOCK,
  TURNED_OFF,
}

/**
 * Shows [content] only while the app is unlocked. Its saved state is kept, so a task that is being
 * edited is still there afterwards. [content] gets whether the lock is on, and what to call to change
 * that.
 */
@Composable
fun AppLockGate(
  lock: AppLock,
  phoneLock: PhoneLock,
  content: @Composable (isOn: Boolean, onToggle: () -> Unit) -> Unit,
) {
  // Blank until the setting is read, so that nothing shows before the lock.
  val isOn = lock.isOn.collectAsStateWithLifecycle().value ?: return
  val screens = rememberSaveableStateHolder()
  var dialog by rememberSaveable { mutableStateOf<LockDialog?>(null) }

  if (isOn && !lock.isUnlocked) {
    LockScreen {
      if (phoneLock.isSet) {
        phoneLock.ask(lock::unlock)
      } else {
        // Removing the phone's lock already took its PIN, and nothing could unlock the app.
        lock.turnOff()
        dialog = LockDialog.TURNED_OFF
      }
    }
  } else {
    screens.SaveableStateProvider("content") {
      content(isOn) {
        when {
          !phoneLock.isSet && isOn -> lock.turnOff()
          !phoneLock.isSet -> dialog = LockDialog.NEEDS_PHONE_LOCK
          isOn -> phoneLock.ask(lock::turnOff)
          else -> dialog = LockDialog.TURN_ON
        }
      }
    }
  }

  val close = { dialog = null }
  when (dialog) {
    LockDialog.TURN_ON ->
      AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.app_lock_title)) },
        text = { Text(stringResource(R.string.app_lock_text)) },
        confirmButton = {
          TextButton(
            onClick = {
              close()
              phoneLock.ask(lock::turnOn)
            }
          ) {
            Text(stringResource(R.string.turn_on))
          }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
      )
    LockDialog.NEEDS_PHONE_LOCK ->
      Notice(R.string.app_lock_needs_lock_title, R.string.app_lock_needs_lock, close)
    LockDialog.TURNED_OFF -> Notice(R.string.app_lock_off_title, R.string.app_lock_off, close)
    null -> Unit
  }
}

@Composable
private fun Notice(title: Int, text: Int, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(title)) },
    text = { Text(stringResource(text)) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
  )
}

/** Asks once by itself. After that, or if the user goes back, there is a button. */
@Composable
private fun LockScreen(onUnlock: () -> Unit) {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(Unit) {
    // A prompt can't open before the app is in front.
    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
    onUnlock()
  }
  Column(
    modifier = Modifier.fillMaxSize().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
  ) {
    Text(stringResource(R.string.app_locked), style = MaterialTheme.typography.headlineSmall)
    Button(onClick = onUnlock) { Text(stringResource(R.string.unlock)) }
  }
}
