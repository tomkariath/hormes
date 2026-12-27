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
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.Section
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.main.MainUiState
import com.example.hormestaskmanager.ui.main.RoutineItem

/** Good to Do items: not completed, then completed. A completed one moves back when it is due again. */
@Composable
fun GoodToDoPage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  collapsed: Set<Section>,
  onToggle: (Section) -> Unit,
  modifier: Modifier = Modifier,
) {
  val (notCompleted, completed) = state.goodToDo
  if (notCompleted.isEmpty() && completed.isEmpty()) {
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
    if (notCompleted.isNotEmpty()) {
      item(key = Section.GOOD_TO_DO_NOT_COMPLETED) {
        SectionHeader(
          title = stringResource(R.string.section_not_completed),
          count = notCompleted.size,
          expanded = Section.GOOD_TO_DO_NOT_COMPLETED !in collapsed,
          onToggle = { onToggle(Section.GOOD_TO_DO_NOT_COMPLETED) },
          modifier = Modifier.animateItem(),
          daysUntil = state.today,
        )
      }
      if (Section.GOOD_TO_DO_NOT_COMPLETED !in collapsed) {
        items(notCompleted, key = { it.task.id }) { row(it, Modifier.animateItem()) }
      }
    }
    if (completed.isNotEmpty()) {
      item(key = Section.GOOD_TO_DO_COMPLETED) {
        SectionHeader(
          title = stringResource(R.string.section_completed),
          count = completed.size,
          expanded = Section.GOOD_TO_DO_COMPLETED !in collapsed,
          onToggle = { onToggle(Section.GOOD_TO_DO_COMPLETED) },
          modifier = Modifier.animateItem(),
          daysUntil = state.today,
        )
      }
      if (Section.GOOD_TO_DO_COMPLETED !in collapsed) {
        items(completed, key = { it.task.id }) { row(it, Modifier.animateItem()) }
      }
    }
  }
}
