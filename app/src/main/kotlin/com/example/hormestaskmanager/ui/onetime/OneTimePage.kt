package com.example.hormestaskmanager.ui.onetime

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.Section
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.SimpleTaskRow
import com.example.hormestaskmanager.ui.main.MainUiState

/** Every one-time task: the open ones, then the completed ones. */
@Composable
fun OneTimePage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onTaskClick: (Long) -> Unit,
  collapsed: Set<Section>,
  onToggle: (Section) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (state.openOneTime.isEmpty() && state.completedOneTime.isEmpty()) {
    EmptyMessage(stringResource(R.string.empty_one_time), modifier)
    return
  }
  val row: @Composable (Task, Modifier) -> Unit = { task, rowModifier ->
    SimpleTaskRow(
      task = task,
      today = state.today,
      onDoneChange = { onDoneChange(task.id, it) },
      onClick = { onTaskClick(task.id) },
      modifier = rowModifier,
    )
  }
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
    if (state.openOneTime.isNotEmpty()) {
      item(key = Section.ONE_TIME_NOT_COMPLETED) {
        SectionHeader(
          title = stringResource(R.string.section_not_completed),
          count = state.openOneTime.size,
          expanded = Section.ONE_TIME_NOT_COMPLETED !in collapsed,
          onToggle = { onToggle(Section.ONE_TIME_NOT_COMPLETED) },
          modifier = Modifier.animateItem(),
        )
      }
      if (Section.ONE_TIME_NOT_COMPLETED !in collapsed) {
        items(state.openOneTime, key = { it.id }) { row(it, Modifier.animateItem()) }
      }
    }
    if (state.completedOneTime.isNotEmpty()) {
      item(key = Section.ONE_TIME_COMPLETED) {
        SectionHeader(
          title = stringResource(R.string.section_completed),
          count = state.completedOneTime.size,
          expanded = Section.ONE_TIME_COMPLETED !in collapsed,
          onToggle = { onToggle(Section.ONE_TIME_COMPLETED) },
          modifier = Modifier.animateItem(),
        )
      }
      if (Section.ONE_TIME_COMPLETED !in collapsed) {
        items(state.completedOneTime, key = { it.id }) { row(it, Modifier.animateItem()) }
      }
    }
  }
}
