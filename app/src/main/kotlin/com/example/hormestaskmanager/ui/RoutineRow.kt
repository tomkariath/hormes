package com.example.hormestaskmanager.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.Span
import com.example.hormestaskmanager.ui.main.RoutineItem
import java.time.LocalDate
import kotlin.math.roundToInt

internal val DAY_WIDTH = 40.dp

/**
 * A repeating task: its name on the left and a mark for each of the last days on the right. A tap
 * opens it. A long press marks it done, adds one to today's count, or undoes it if it is done. A long
 * press on the mark of a past day, or on today's count, changes that day instead. The background is filled as far as the
 * score goes; a new task has no fill. The name of an overdue task is red.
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
  val overdue = item.entry.isOverdue(today)
  // For a screen reader, which can't see the fill or the color.
  val states =
    listOfNotNull(
      if (overdue) stringResource(R.string.overdue) else null,
      item.score?.let { stringResource(R.string.score, (it * 100).roundToInt()) },
    )
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .semantics { if (states.isNotEmpty()) stateDescription = states.joinToString() }
        .scoreFill(item.score)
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
        color = if (overdue) MaterialTheme.colorScheme.error else Color.Unspecified,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      // How it repeats is only shown when opened.
      spanCountText(item, today)?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (item.checklist.steps.isNotEmpty()) {
        Text(
          text = stepCountText(item.checklist),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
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

/** Fills the background from the start, over [score] (0.0 to 1.0) of the width. */
@Composable
private fun Modifier.scoreFill(score: Double?): Modifier {
  val fraction by animateFloatAsState(score?.toFloat() ?: 0f, label = "score")
  val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
  return drawBehind {
    // A small gap keeps the fills of neighbouring rows apart.
    val gap = 2.dp.toPx()
    val width = size.width * fraction
    val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    drawRect(color, Offset(start, gap), Size(width, size.height - 2 * gap))
  }
}

/** How far this week or month is, for X times in one. Null for every other task. */
@Composable
internal fun spanCountText(item: RoutineItem, today: LocalDate): String? {
  val entry = item.entry
  if (!entry.spans(today)) return null
  val text = if (entry.span == Span.MONTH) R.string.month_count else R.string.week_count
  return stringResource(text, entry.doneCount, entry.requiredCount)
}

/**
 * The mark of one day, with its own long press to change it. Today's mark belongs to the row, except
 * for a count, which can also be lowered.
 */
@Composable
private fun DayMark(day: DayCell, today: LocalDate, onClick: () -> Unit, onEdit: () -> Unit) {
  val description = stringResource(R.string.day_description, dateText(day.date, today), dayStateText(day.state))
  val edit =
    if (day.date == today && (day.requiredCount == 1 || day.state == DayState.Skipped)) Modifier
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
    DayStateMark(day.state)
  }
}

@Composable
internal fun dayStateText(state: DayState): String =
  when (state) {
    DayState.Done -> stringResource(R.string.day_done)
    is DayState.Partial -> stringResource(R.string.day_partial, state.done, state.required)
    DayState.Pending -> stringResource(R.string.day_pending)
    DayState.Missed -> stringResource(R.string.day_missed)
    DayState.NotDue -> stringResource(R.string.day_not_due)
    DayState.Skipped -> stringResource(R.string.day_skipped)
  }

/** The icon or count for [state]. Describe it with [dayStateText]. */
@Composable
internal fun DayStateMark(state: DayState) {
  val colors = MaterialTheme.colorScheme
  when (state) {
    DayState.Done -> Icon(painterResource(R.drawable.ic_check), null, tint = colors.primary)
    DayState.Missed ->
      Icon(painterResource(R.drawable.ic_close), null, Modifier.size(20.dp), colors.error)
    is DayState.Partial ->
      FittingText(
        text = stringResource(R.string.counter, state.done, state.required),
        style = MaterialTheme.typography.labelLarge,
        color = colors.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {},
      )
    DayState.Skipped ->
      Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), colors.outline)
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
