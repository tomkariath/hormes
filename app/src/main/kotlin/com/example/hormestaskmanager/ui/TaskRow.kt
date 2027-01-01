package com.example.hormestaskmanager.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.Task
import java.time.LocalDate

/**
 * A task that doesn't repeat: a checkbox, the title, and the due date on the right, followed by
 * [handle] if there is one. Below the title is how many steps are done. The title and date of an overdue task are red.
 */
@Composable
fun SimpleTaskRow(
  task: Task,
  today: LocalDate,
  onDoneChange: (Boolean) -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  handle: (@Composable () -> Unit)? = null,
) {
  val done = task.completedAt != null
  val overdue = !done && task.dueDate != null && task.dueDate < today
  // For a screen reader, which can't see the color.
  val state = if (overdue) stringResource(R.string.overdue) else null
  ListItem(
    modifier =
      modifier
        .semantics { if (state != null) stateDescription = state }
        .clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    leadingContent = {
      Checkbox(
        checked = done,
        onCheckedChange = onDoneChange,
        modifier = Modifier.semantics { contentDescription = task.title },
      )
    },
    headlineContent = {
      Text(
        text = task.title,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textDecoration = if (done) TextDecoration.LineThrough else null,
        color =
          when {
            done -> MaterialTheme.colorScheme.onSurfaceVariant
            overdue -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
          },
      )
    },
    supportingContent =
      if (task.steps.isEmpty()) null
      else ({ Text(stepCountText(Checklist(task.steps, Round.ONCE))) }),
    trailingContent =
      if (task.dueDate == null && handle == null) null
      else {
        {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (task.dueDate != null) DueDate(task.dueDate, task.reminderMinute, today, overdue)
            handle?.invoke()
          }
        }
      },
  )
}

/** The due date, with the reminder time below it unless that has passed. */
@Composable
private fun DueDate(
  dueDate: LocalDate,
  reminderMinute: Int?,
  today: LocalDate,
  overdue: Boolean,
) {
  val color =
    if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
  val detail = if (overdue || reminderMinute == null) null else timeText(reminderMinute)
  Column(horizontalAlignment = Alignment.End) {
    Text(dateText(dueDate, today), style = MaterialTheme.typography.bodyMedium, color = color)
    if (detail != null) {
      Text(detail, style = MaterialTheme.typography.bodySmall, color = color)
    }
  }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
  }
}
