package com.example.hormestaskmanager.ui.onetime

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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

/**
 * Every one-time task: the open ones, then the completed ones. Open tasks with the same due date, or
 * without one, can be dragged into another order, by the handle or after a long press.
 */
@Composable
fun OneTimePage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onTaskClick: (Long) -> Unit,
  onReorder: (List<Long>) -> Unit,
  collapsed: Set<Section>,
  onToggle: (Section) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (state.openOneTime.isEmpty() && state.completedOneTime.isEmpty()) {
    EmptyMessage(stringResource(R.string.empty_one_time), modifier)
    return
  }
  val listState = rememberLazyListState()
  val reorder = rememberReorderState(listState, state.openOneTime, onReorder)
  val open = reorder.shown(state.openOneTime)
  // Only a task that shares its date, or lack of one, has somewhere to go.
  val movable = open.groupBy { it.dueDate }.values.filter { it.size > 1 }.flatten().toSet()
  val row: @Composable (Task, Modifier) -> Unit = { task, rowModifier ->
    SimpleTaskRow(
      task = task,
      today = state.today,
      onDoneChange = { onDoneChange(task.id, it) },
      onClick = { onTaskClick(task.id) },
      modifier = rowModifier,
      handle =
        when {
          task in movable -> ({ DragHandle(task, reorder) })
          // Keeps the dates in line with those of the rows that have one.
          movable.isNotEmpty() && task.completedAt == null -> ({ Spacer(Modifier.width(48.dp)) })
          else -> null
        },
    )
  }
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    state = listState,
    contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
  ) {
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
        items(open, key = { it.id }) { task ->
          // A loose row is placed by the finger, or on its way back from it.
          val place = if (reorder.isLoose(task.id)) Modifier else Modifier.animateItem()
          val hold = if (task in movable) Modifier.liftOnLongPress(task.id, reorder) else Modifier
          row(task, place.then(hold).liftLook(task.id, reorder))
        }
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
        items(state.completedOneTime, key = { it.id }) {
          row(it, Modifier.animateItem().liftLook(it.id, reorder))
        }
      }
    }
  }
}
