package com.example.hormestaskmanager.ui.goodtodo

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.ui.CompletedHeader
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.SimpleTaskRow
import com.example.hormestaskmanager.ui.main.MainUiState
import com.example.hormestaskmanager.ui.main.RoutineItem

/**
 * Good to Do items: what can be done now, then scheduled items that are done or not due yet, then
 * the completed ones without a schedule, which start collapsed.
 */
@Composable
fun GoodToDoPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCompleted by rememberSaveable { mutableStateOf(false) }
  val goodToDo = state.goodToDo
  if (goodToDo.isEmpty) {
    EmptyMessage(stringResource(R.string.empty_good_to_do), modifier)
    return
  }
  val simpleRow: @Composable (Task, Modifier) -> Unit = { task, rowModifier ->
    SimpleTaskRow(
      task = task,
      today = state.today,
      onDoneChange = { onDoneChange(task.id, it) },
      onClick = { onTaskClick(task.id) },
      modifier = rowModifier,
    )
  }
  val scheduledRow: @Composable (RoutineItem, Modifier) -> Unit = { item, rowModifier ->
    RoutineRow(
      item = item,
      today = state.today,
      onDoneChange = { onDoneChange(item.task.id, it) },
      onClick = { onTaskClick(item.task.id) },
      modifier = rowModifier,
      showNextDue = true,
    )
  }
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
    items(goodToDo.due, key = { it.task.id }) { scheduledRow(it, Modifier.animateItem()) }
    items(goodToDo.open, key = { it.id }) { simpleRow(it, Modifier.animateItem()) }
    if (goodToDo.comingUp.isNotEmpty()) {
      item(key = "coming-up") { SectionHeader(stringResource(R.string.section_coming_up)) }
      items(goodToDo.comingUp, key = { it.task.id }) { scheduledRow(it, Modifier.animateItem()) }
    }
    if (goodToDo.completed.isNotEmpty()) {
      item(key = "completed") {
        CompletedHeader(
          count = goodToDo.completed.size,
          expanded = showCompleted,
          onClick = { showCompleted = !showCompleted },
          modifier = Modifier.animateItem(),
        )
      }
      if (showCompleted) {
        items(goodToDo.completed, key = { it.id }) { simpleRow(it, Modifier.animateItem()) }
      }
    }
  }
}
