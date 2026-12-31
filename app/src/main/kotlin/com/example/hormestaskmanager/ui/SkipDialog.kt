package com.example.hormestaskmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import java.time.LocalDate

private const val MAX_DAYS = 90
private val SHORTCUTS = listOf(1, 3, 7, 14)

/**
 * Asks for how many days, counting today, the user won't do a task. [backOn] says when it is due
 * again after that many, which is often later, because a repeating task keeps its schedule.
 */
@Composable
fun SkipDialog(
  title: String,
  today: LocalDate,
  backOn: (Int) -> LocalDate?,
  onConfirm: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var days by rememberSaveable { mutableIntStateOf(1) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.skip_title, title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = pluralStringResource(R.plurals.skip_days, days, days),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
          )
          FilledTonalIconButton(onClick = { days-- }, enabled = days > 1) {
            Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.skip_fewer))
          }
          FilledTonalIconButton(onClick = { days++ }, enabled = days < MAX_DAYS) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.skip_more))
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SHORTCUTS.forEach {
            FilterChip(selected = days == it, onClick = { days = it }, label = { Text("$it") })
          }
        }
        backOn(days)?.let {
          Text(
            text = stringResource(R.string.skip_back_on, dateText(it, today)),
            style = MaterialTheme.typography.bodyLarge,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onConfirm(days)
          onDismiss()
        }
      ) {
        Text(stringResource(R.string.skip))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
