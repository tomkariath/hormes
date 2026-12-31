package com.example.hormestaskmanager.ui.today

import androidx.compose.foundation.clickable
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
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.Section
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.SimpleTaskRow
import com.example.hormestaskmanager.ui.SlideToSkip
import com.example.hormestaskmanager.ui.main.MainUiState
import com.example.hormestaskmanager.ui.main.RoutineItem
import kotlin.math.roundToInt

/**
 * Everything due today or overdue: one-time tasks, then routines, then what is already done. A slide
 * to the right on a task that isn't done calls [onSkip].
 */
@Composable
fun TodayPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  onProgressClick: () -> Unit,
  onSkip: (Long) -> Unit,
  collapsed: Set<Section>,
  onToggle: (Section) -> Unit,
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
  Column(modifier.fillMaxSize()) {
    // Above the list, so that it stays visible while scrolling.
    ProgressHeader(state.progress, onProgressClick)
    // The bottom padding keeps the last row clear of the add button.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
      if (state.todayOneTime.isNotEmpty()) {
        item(key = Section.TODAY_ONE_TIME) {
          SectionHeader(
            title = stringResource(R.string.section_one_time),
            count = state.todayOneTime.size,
            expanded = Section.TODAY_ONE_TIME !in collapsed,
            onToggle = { onToggle(Section.TODAY_ONE_TIME) },
            modifier = Modifier.animateItem(),
          )
        }
        if (Section.TODAY_ONE_TIME !in collapsed) {
          items(state.todayOneTime, key = { it.id }) { task ->
            SlideToSkip({ onSkip(task.id) }, Modifier.animateItem()) { oneTimeRow(task, it) }
          }
        }
      }
      if (state.todayRoutines.isNotEmpty()) {
        item(key = Section.TODAY_ROUTINES) {
          SectionHeader(
            title = stringResource(R.string.section_routines),
            count = state.todayRoutines.size,
            expanded = Section.TODAY_ROUTINES !in collapsed,
            onToggle = { onToggle(Section.TODAY_ROUTINES) },
            modifier = Modifier.animateItem(),
            daysUntil = state.today,
          )
        }
        if (Section.TODAY_ROUTINES !in collapsed) {
          items(state.todayRoutines, key = { it.task.id }) { item ->
            SlideToSkip({ onSkip(item.task.id) }, Modifier.animateItem()) { routineRow(item, it) }
          }
        }
      }
      if (state.doneToday.isNotEmpty() || state.doneRoutines.isNotEmpty()) {
        // The day labels are only needed once.
        val daysShown = state.todayRoutines.isNotEmpty() && Section.TODAY_ROUTINES !in collapsed
        item(key = Section.TODAY_DONE) {
          SectionHeader(
            title = stringResource(R.string.section_done_today),
            count = state.doneToday.size + state.doneRoutines.size,
            expanded = Section.TODAY_DONE !in collapsed,
            onToggle = { onToggle(Section.TODAY_DONE) },
            modifier = Modifier.animateItem(),
            daysUntil = state.today.takeIf { state.doneRoutines.isNotEmpty() && !daysShown },
          )
        }
        if (Section.TODAY_DONE !in collapsed) {
          items(state.doneToday, key = { it.id }) { oneTimeRow(it, Modifier.animateItem()) }
          items(state.doneRoutines, key = { it.task.id }) { routineRow(it, Modifier.animateItem()) }
        }
      }
    }
  }
}

@Composable
private fun ProgressHeader(progress: Double, onClick: () -> Unit) {
  Column(
    modifier =
      Modifier.clickable(
          onClickLabel = stringResource(R.string.progress_history),
          onClick = onClick,
        )
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = stringResource(R.string.progress, (progress * 100).roundToInt()),
      style = MaterialTheme.typography.titleMedium,
    )
    LinearProgressIndicator(progress = { progress.toFloat() }, modifier = Modifier.fillMaxWidth())
  }
}
