package com.example.hormestaskmanager.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.ui.DaysHeader
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.SimpleTaskRow
import com.example.hormestaskmanager.ui.main.MainUiState
import com.example.hormestaskmanager.ui.main.RoutineItem
import kotlin.math.roundToInt

/** Everything due today or overdue: one-time tasks, then routines, then what is already done. */
@Composable
fun TodayPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  // Null means that nothing is due and nothing was done.
  if (state.progress == null) {
    EmptyMessage(stringResource(R.string.empty_today), modifier)
    return
  }
  val oneTimeRow: @Composable (Task, Modifier) -> Unit = { task, rowModifier ->
    SimpleTaskRow(
      task = task,
      today = state.today,
      onDoneChange = { onDoneChange(task.id, it) },
      onClick = { onTaskClick(task.id) },
      modifier = rowModifier,
    )
  }
  val routineRow: @Composable (RoutineItem, Modifier) -> Unit = { item, rowModifier ->
    RoutineRow(
      item = item,
      today = state.today,
      onDoneChange = { onDoneChange(item.task.id, it) },
      onDayEdit = { onDayEdit(item, it) },
      onClick = { onTaskClick(item.task.id) },
      modifier = rowModifier,
    )
  }
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
    item(key = "progress") { ProgressHeader(state.progress) }
    if (state.todayOneTime.isNotEmpty()) {
      item(key = "one-time") { SectionHeader(stringResource(R.string.section_one_time)) }
      items(state.todayOneTime, key = { it.id }) { oneTimeRow(it, Modifier.animateItem()) }
    }
    if (state.todayRoutines.isNotEmpty()) {
      item(key = "routines") {
        DaysHeader(stringResource(R.string.section_routines), state.today)
      }
      items(state.todayRoutines, key = { it.task.id }) { routineRow(it, Modifier.animateItem()) }
    }
    if (state.doneToday.isNotEmpty() || state.doneRoutines.isNotEmpty()) {
      item(key = "done") {
        val title = stringResource(R.string.section_done_today)
        // The day labels are only needed once.
        if (state.todayRoutines.isEmpty() && state.doneRoutines.isNotEmpty()) {
          DaysHeader(title, state.today)
        } else {
          SectionHeader(title)
        }
      }
      items(state.doneToday, key = { it.id }) { oneTimeRow(it, Modifier.animateItem()) }
      items(state.doneRoutines, key = { it.task.id }) { routineRow(it, Modifier.animateItem()) }
    }
  }
}

@Composable
private fun ProgressHeader(progress: Double) {
  Column(
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = stringResource(R.string.progress, (progress * 100).roundToInt()),
      style = MaterialTheme.typography.titleMedium,
    )
    LinearProgressIndicator(progress = { progress.toFloat() }, modifier = Modifier.fillMaxWidth())
  }
}
