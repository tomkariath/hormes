package com.example.hormestaskmanager.ui.info

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.ui.DayStateMark
import com.example.hormestaskmanager.ui.FittingText
import com.example.hormestaskmanager.ui.dateText
import com.example.hormestaskmanager.ui.dayStateText
import com.example.hormestaskmanager.ui.formatter
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private const val WEEK = 7

/** One month of history at a time. A long press on a past day changes it. */
@Composable
fun HistoryCalendar(info: TaskInfo, onDayEdit: (DayCell) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier) {
    MonthCalendar(info.firstMonth, info.lastMonth, info::days, { it.date }) {
      Day(it, info.today, onDayEdit)
    }
    Text(
      text = stringResource(R.string.change_day_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = 8.dp),
    )
  }
}

/**
 * A month of [days] in weeks, with buttons to go back to [firstMonth]. It starts at [lastMonth].
 * [day] draws one of them and should describe its date.
 */
@Composable
internal fun <T> MonthCalendar(
  firstMonth: YearMonth,
  lastMonth: YearMonth,
  days: (YearMonth) -> List<T>,
  date: (T) -> LocalDate,
  modifier: Modifier = Modifier,
  day: @Composable (T) -> Unit,
) {
  var month by rememberSaveable { mutableStateOf(lastMonth) }
  val shown = remember(days, month) { days(month) }
  val locale = LocalConfiguration.current.locales[0]
  val firstDay = WeekFields.of(locale).firstDayOfWeek
  // How many cells are empty before the first day.
  val offset = Math.floorMod(date(shown.first()).dayOfWeek.value - firstDay.value, WEEK)

  Column(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      MonthButton(
        forward = false,
        enabled = month > firstMonth,
        onClick = { month = month.minusMonths(1) },
      )
      Text(
        text = formatter("yyyyMMMM").format(month),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f),
      )
      MonthButton(
        forward = true,
        enabled = month < lastMonth,
        onClick = { month = month.plusMonths(1) },
      )
    }
    // Each day says its own date, so a screen reader can skip these.
    Row(Modifier.clearAndSetSemantics {}) {
      repeat(WEEK) {
        val name = firstDay.plus(it.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
          FittingText(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    val cells = List<T?>(offset) { null } + shown
    cells.chunked(WEEK).forEach { week ->
      Row {
        repeat(WEEK) { index ->
          val item = week.getOrNull(index)
          Box(Modifier.weight(1f)) { if (item != null) day(item) }
        }
      }
    }
  }
}

@Composable
private fun MonthButton(forward: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val pointsRight = forward == (LocalLayoutDirection.current == LayoutDirection.Ltr)
  IconButton(onClick = onClick, enabled = enabled) {
    Icon(
      painter = painterResource(R.drawable.ic_expand_more),
      contentDescription =
        stringResource(if (forward) R.string.next_month else R.string.previous_month),
      modifier = Modifier.rotate(if (pointsRight) -90f else 90f),
    )
  }
}

@Composable
private fun Day(day: CalendarDay, today: LocalDate, onEdit: (DayCell) -> Unit) {
  val cell = day.cell
  val name = dateText(day.date, today)
  val description =
    if (cell == null) name
    else stringResource(R.string.day_description, name, dayStateText(cell.state))
  val label = stringResource(R.string.change_day)
  val haptics = LocalHapticFeedback.current
  val currentOnEdit by rememberUpdatedState(onEdit)
  val editable = cell.takeIf { day.canChange }
  // Not a clickable, because a tap does nothing here.
  val edit =
    if (editable == null) Modifier
    else
      Modifier.pointerInput(editable) {
        detectTapGestures(
          onLongPress = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnEdit(editable)
          }
        )
      }
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 52.dp)
        .then(edit)
        .clearAndSetSemantics {
          contentDescription = description
          if (editable != null) {
            onLongClick(label) {
              currentOnEdit(editable)
              true
            }
          }
        }
        .padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "${day.date.dayOfMonth}",
      style = MaterialTheme.typography.labelMedium,
      color =
        when {
          day.date == today -> MaterialTheme.colorScheme.primary
          cell == null -> MaterialTheme.colorScheme.outline
          else -> MaterialTheme.colorScheme.onSurface
        },
    )
    if (cell != null) {
      Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
        DayStateMark(cell.state)
      }
    }
  }
}
