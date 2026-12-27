package com.example.hormestaskmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.ui.main.RoutineItem
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

/**
 * A repeating task: a checkbox or counter, its rule or overdue date, the last 7 days and its score.
 * It can't be completed before it is due.
 */
@Composable
fun RoutineRow(
  item: RoutineItem,
  today: LocalDate,
  onDoneChange: (Boolean) -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showNextDue: Boolean = false,
) {
  val title = item.task.title
  val canChange = item.entry.dueDate <= today
  ListItem(
    modifier = modifier.clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    leadingContent = {
      if (item.rule is RepeatRule.TimesPerDay) {
        Counter(
          title = title,
          done = item.entry.doneCount,
          required = item.entry.requiredCount,
          enabled = canChange,
          onAdd = { onDoneChange(true) },
          onUndo = { onDoneChange(false) },
        )
      } else {
        Checkbox(
          checked = item.done,
          onCheckedChange = onDoneChange,
          enabled = canChange,
          modifier = Modifier.semantics { contentDescription = title },
        )
      }
    },
    headlineContent = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    supportingContent = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val overdue = item.entry.status == OccurrenceStatus.OPEN && item.entry.dueDate < today
        val rule = ruleText(item.rule)
        Text(
          text =
            when {
              overdue -> stringResource(R.string.due_overdue, dateText(item.entry.dueDate, today))
              item.task.reminderMinute != null ->
                stringResource(R.string.due_with_reminder, rule, timeText(item.task.reminderMinute))
              else -> rule
            },
          color =
            if (overdue) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showNextDue && item.nextDue != null) {
          Text(stringResource(R.string.next_due, dateText(item.nextDue, today)))
        }
        WeekStripRow(item.strip)
      }
    },
    trailingContent = { ScoreLabel(item.score) },
  )
}

/** Tap to add one, long-press to take one off. */
@Composable
private fun Counter(
  title: String,
  done: Int,
  required: Int,
  enabled: Boolean,
  onAdd: () -> Unit,
  onUndo: () -> Unit,
) {
  val complete = done >= required
  val description = stringResource(R.string.counter_description, title, done, required)
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.size(48.dp)
        .clip(CircleShape)
        .combinedClickable(
          enabled = enabled,
          role = Role.Button,
          onClickLabel = stringResource(R.string.counter_add),
          onLongClickLabel = stringResource(R.string.counter_undo),
          onLongClick = onUndo,
          onClick = onAdd,
        )
        .semantics { contentDescription = description }
        .padding(4.dp)
        .background(if (complete) colors.primary else colors.secondaryContainer, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = stringResource(R.string.counter, done, required),
      style = MaterialTheme.typography.labelMedium,
      color = if (complete) colors.onPrimary else colors.onSecondaryContainer,
      modifier = Modifier.clearAndSetSemantics {},
    )
  }
}

@Composable
private fun ScoreLabel(score: Double?) {
  if (score == null) {
    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      shape = RoundedCornerShape(8.dp),
    ) {
      Text(
        text = stringResource(R.string.score_new),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  } else {
    val percent = (score * 100).roundToInt()
    val description = stringResource(R.string.score_description, percent)
    Text(
      text = stringResource(R.string.percent, percent),
      style = MaterialTheme.typography.titleSmall,
      modifier = Modifier.semantics { contentDescription = description },
    )
  }
}

/** One square per day with its weekday letter. A screen reader gets a summary instead. */
@Composable
private fun WeekStripRow(cells: List<DayCell>) {
  val description =
    stringResource(
      R.string.strip_description,
      cells.count { it.state == DayState.OnTime },
      cells.count { it.state == DayState.Late },
      cells.count { it.state is DayState.Partial },
      cells.count { it.state == DayState.Missed },
    )
  Row(
    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    cells.forEach { DaySquare(it) }
  }
}

@Composable
private fun DaySquare(cell: DayCell) {
  val colors = MaterialTheme.colorScheme
  val (background, content) =
    when (cell.state) {
      DayState.OnTime -> colors.primary to colors.onPrimary
      DayState.Late -> colors.tertiaryContainer to colors.onTertiaryContainer
      is DayState.Partial -> colors.secondaryContainer to colors.onSecondaryContainer
      DayState.Missed -> colors.errorContainer to colors.onErrorContainer
      DayState.Pending -> Color.Transparent to colors.onSurface
      DayState.NotDue -> colors.surfaceContainerHigh to colors.outline
    }
  val shape = RoundedCornerShape(6.dp)
  val locale = LocalConfiguration.current.locales[0]
  Box(
    modifier =
      Modifier.size(22.dp)
        .background(background, shape)
        .then(
          if (cell.state == DayState.Pending) Modifier.border(1.5.dp, colors.primary, shape)
          else Modifier
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = cell.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
      style = MaterialTheme.typography.labelSmall,
      color = content,
    )
  }
}
