package com.example.hormestaskmanager.ui.today

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.OneTimeTaskRow
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.main.MainUiState

/** One-time tasks due today or overdue. Routines are added in M5. */
@Composable
fun TodayPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (state.todayOneTime.isEmpty() && state.doneToday.isEmpty()) {
    EmptyMessage(stringResource(R.string.empty_today), modifier)
    return
  }
  val row: @Composable (Task, Modifier) -> Unit = { task, rowModifier ->
    OneTimeTaskRow(
      task = task,
      today = state.today,
      onDoneChange = { onDoneChange(task.id, it) },
      onClick = { onTaskClick(task.id) },
      modifier = rowModifier,
    )
  }
  LazyColumn(modifier.fillMaxSize()) {
    if (state.todayOneTime.isNotEmpty()) {
      item(key = "one-time") { SectionHeader(stringResource(R.string.section_one_time)) }
      items(state.todayOneTime, key = { it.id }) { row(it, Modifier.animateItem()) }
    }
    if (state.doneToday.isNotEmpty()) {
      item(key = "done") { SectionHeader(stringResource(R.string.section_done_today)) }
      items(state.doneToday, key = { it.id }) { row(it, Modifier.animateItem()) }
    }
  }
}
