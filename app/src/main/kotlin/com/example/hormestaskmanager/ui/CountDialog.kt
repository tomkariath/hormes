package com.example.hormestaskmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R

/** Changes how often an X-times-a-day task was done on one day. */
@Composable
fun CountDialog(
  title: String,
  day: String,
  done: Int,
  required: Int,
  onSave: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var count by rememberSaveable { mutableIntStateOf(done) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(day, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { count-- }, enabled = count > 0) {
          Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.count_less))
        }
        Text(
          text = stringResource(R.string.counter, count, required),
          style = MaterialTheme.typography.titleMedium,
        )
        FilledTonalIconButton(onClick = { count++ }, enabled = count < maxOf(required, done)) {
          Icon(painterResource(R.drawable.ic_add), stringResource(R.string.count_more))
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onSave(count)
          onDismiss()
        }
      ) {
        Text(stringResource(R.string.save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}
