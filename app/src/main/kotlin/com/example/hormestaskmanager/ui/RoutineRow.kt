package com.example.hormestaskmanager.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.OccurrenceStatus
import com.example.hormestaskmanager.domain.RecentDays
import com.example.hormestaskmanager.ui.main.RoutineItem
import java.time.LocalDate
import java.time.format.TextStyle

private val DAY_WIDTH = 40.dp

/**
 * A repeating task: its name on the left and a mark for each of the last days on the right. A tap
 * opens it. A long press marks it done, adds one to today's count, or undoes it if it is done. A long
 * press on the mark of a past day changes that day instead.
 */
@Composable
fun RoutineRow(
  item: RoutineItem,
  today: LocalDate,
  onDoneChange: (Boolean) -> Unit,
  onDayEdit: (DayCell) -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showNextDue: Boolean = false,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .combinedClickable(
          onLongClickLabel = stringResource(if (item.done) R.string.undo else R.string.mark_done),
          onLongClick = { onDoneChange(!item.done) },
          onClick = onClick,
        )
        .heightIn(min = 64.dp)
        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = item.task.title,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Detail(item, today)
      if (showNextDue && item.nextDue != null) {
        Text(
          text = stringResource(R.string.next_due, dateText(item.nextDue, today)),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    item.days.forEach { day ->
      DayMark(
        day = day,
        today = today,
        onClick = onClick,
        onEdit = { onDayEdit(day) },
      )
    }
  }
}

/** The overdue date, or the repeat rule and reminder time. */
@Composable
private fun Detail(item: RoutineItem, today: LocalDate) {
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
    style = MaterialTheme.typography.bodySmall,
    color =
      if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** The mark of one day. Today's belongs to the row, so only past days have their own long press. */
@Composable
private fun DayMark(day: DayCell, today: LocalDate, onClick: () -> Unit, onEdit: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val state = day.state
  val stateText =
    when (state) {
      DayState.Done -> stringResource(R.string.day_done)
      is DayState.Partial -> stringResource(R.string.day_partial, state.done, state.required)
      DayState.Pending -> stringResource(R.string.day_pending)
      DayState.Missed -> stringResource(R.string.day_missed)
      DayState.NotDue -> stringResource(R.string.day_not_due)
    }
  val description = stringResource(R.string.day_description, dateText(day.date, today), stateText)
  val edit =
    if (day.date == today) Modifier
    else
      Modifier.clip(CircleShape)
        .combinedClickable(
          onLongClickLabel = stringResource(R.string.change_day),
          onLongClick = onEdit,
          onClick = onClick,
        )
  Box(
    modifier = Modifier.size(DAY_WIDTH).then(edit).semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    when (state) {
      DayState.Done -> Icon(painterResource(R.drawable.ic_check), null, tint = colors.primary)
      DayState.Missed ->
        Icon(painterResource(R.drawable.ic_close), null, Modifier.size(20.dp), colors.error)
      is DayState.Partial ->
        Text(
          text = stringResource(R.string.counter, state.done, state.required),
          style = MaterialTheme.typography.labelLarge,
          color = colors.onSurface,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.clearAndSetSemantics {},
        )
      DayState.Pending -> Box(Modifier.size(18.dp).border(2.dp, colors.primary, CircleShape))
      DayState.NotDue ->
        Text(
          text = "·",
          style = MaterialTheme.typography.bodyLarge,
          color = colors.outline,
          modifier = Modifier.clearAndSetSemantics {},
        )
    }
  }
}

/** A section title, or nothing if it is null, with a label above each day column. */
@Composable
fun DaysHeader(title: String?, today: LocalDate, modifier: Modifier = Modifier) {
  val locale = LocalConfiguration.current.locales[0]
  Row(
    modifier = modifier.fillMaxWidth().padding(end = 8.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    Box(Modifier.weight(1f)) { if (title != null) SectionHeader(title) }
    // The rows describe their own days.
    Row(Modifier.padding(bottom = 4.dp).clearAndSetSemantics {}) {
      RecentDays.dates(today).forEach { date ->
        Text(
          text =
            if (date == today) stringResource(R.string.due_today)
            else date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
          style = MaterialTheme.typography.labelSmall,
          color =
            if (date == today) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.width(DAY_WIDTH),
        )
      }
    }
  }
}
