package com.example.hormestaskmanager.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import java.time.LocalDate

/** A task that doesn't repeat: a checkbox, the title, and the due date on the right. */
@Composable
fun SimpleTaskRow(
  task: Task,
  today: LocalDate,
  onDoneChange: (Boolean) -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val done = task.completedAt != null
  val overdue = !done && task.dueDate != null && task.dueDate < today
  ListItem(
    modifier = modifier.clickable(onClick = onClick),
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
          if (done) MaterialTheme.colorScheme.onSurfaceVariant
          else MaterialTheme.colorScheme.onSurface,
      )
    },
    trailingContent = task.dueDate?.let { { DueDate(it, task.reminderMinute, today, overdue) } },
  )
}

/** The due date, with "Overdue" or the reminder time below it. */
@Composable
private fun DueDate(
  dueDate: LocalDate,
  reminderMinute: Int?,
  today: LocalDate,
  overdue: Boolean,
) {
  val color =
    if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
  val detail =
    when {
      overdue -> stringResource(R.string.overdue)
      reminderMinute != null -> timeText(reminderMinute)
      else -> null
    }
  Column(horizontalAlignment = Alignment.End) {
    Text(dateText(dueDate, today), style = MaterialTheme.typography.bodyMedium, color = color)
    if (detail != null) {
      Text(detail, style = MaterialTheme.typography.bodySmall, color = color)
    }
  }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier =
      modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics {
        heading()
      },
  )
}

/** Shows or hides a list of completed tasks. */
@Composable
fun CompletedHeader(
  count: Int,
  expanded: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val label = stringResource(if (expanded) R.string.collapse else R.string.expand)
  Row(
    modifier =
      modifier.fillMaxWidth().clickable(onClickLabel = label, onClick = onClick).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.section_completed, count),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.weight(1f),
    )
    Icon(
      painter = painterResource(R.drawable.ic_expand_more),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.rotate(if (expanded) 180f else 0f),
    )
  }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
  }
}
