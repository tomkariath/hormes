package com.example.hormestaskmanager.ui.goodtodo

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.ui.DaysHeader
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.main.MainUiState
import com.example.hormestaskmanager.ui.main.RoutineItem

/** Good to Do items: what is due now, then what is done for today or not due yet. */
@Composable
fun GoodToDoPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val (due, comingUp) = state.goodToDo
  if (due.isEmpty() && comingUp.isEmpty()) {
    EmptyMessage(stringResource(R.string.empty_good_to_do), modifier)
    return
  }
  val row: @Composable (RoutineItem, Modifier) -> Unit = { item, rowModifier ->
    RoutineRow(
      item = item,
      today = state.today,
      onDoneChange = { onDoneChange(item.task.id, it) },
      onDayEdit = { onDayEdit(item, it) },
      onClick = { onTaskClick(item.task.id) },
      modifier = rowModifier,
      showNextDue = true,
    )
  }
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
    if (due.isNotEmpty()) {
      item(key = "days") { DaysHeader(title = null, state.today) }
      items(due, key = { it.task.id }) { row(it, Modifier.animateItem()) }
    }
    if (comingUp.isNotEmpty()) {
      item(key = "coming-up") {
        DaysHeader(stringResource(R.string.section_coming_up), state.today)
      }
      items(comingUp, key = { it.task.id }) { row(it, Modifier.animateItem()) }
    }
  }
}
