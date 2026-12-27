package com.example.hormestaskmanager.ui.editor

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.reminders.canRemindExactly

/**
 * Says what keeps reminders from coming, or from coming on time, and opens the setting for it on a
 * tap. Shows nothing if all is well.
 */
@Composable
internal fun ReminderHint() {
  val context = LocalContext.current
  var canNotify by remember { mutableStateOf(context.canNotify()) }
  var exact by remember { mutableStateOf(context.canRemindExactly()) }
  // The user may come back from the settings.
  LifecycleResumeEffect(context) {
    canNotify = context.canNotify()
    exact = context.canRemindExactly()
    onPauseOrDispose {}
  }
  when {
    !canNotify ->
      Hint(stringResource(R.string.reminder_notifications_off), MaterialTheme.colorScheme.error) {
        context.openSettings(
          Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
      }
    !exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
      Hint(stringResource(R.string.reminder_inexact), MaterialTheme.colorScheme.primary) {
        context.openSettings(
          Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.fromParts("package", context.packageName, null),
          )
        )
      }
  }
}

@Composable
private fun Hint(text: String, color: Color, onClick: () -> Unit) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = color,
    modifier =
      Modifier.fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp)
        .wrapContentHeight(),
  )
}

/** Returns a function that asks to show notifications, if the app can't and Android lets it ask. */
@Composable
internal fun rememberNotificationRequest(): () -> Unit {
  val context = LocalContext.current
  // The result isn't needed: [ReminderHint] checks again when the dialog closes.
  val launcher = rememberLauncherForActivityResult(RequestPermission()) {}
  return {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.canNotify()) {
      launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
}

private fun Context.canNotify(): Boolean =
  getSystemService(NotificationManager::class.java).areNotificationsEnabled()

private fun Context.openSettings(intent: Intent) {
  try {
    startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    // Some phones leave these screens out.
  }
}
