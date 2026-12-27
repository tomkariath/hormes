package com.example.hormestaskmanager.ui.onetime

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.OneTimeTaskRow
import com.example.hormestaskmanager.ui.main.MainUiState

/** Every one-time task: the open ones, then the completed ones, which start collapsed. */
@Composable
fun OneTimePage(
  state: MainUiState,
  onDoneChange: (Long, Boolean) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCompleted by rememberSaveable { mutableStateOf(false) }
  if (state.openOneTime.isEmpty() && state.completedOneTime.isEmpty()) {
    EmptyMessage(stringResource(R.string.empty_one_time), modifier)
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
  // The bottom padding keeps the last row clear of the add button.
  LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
    items(state.openOneTime, key = { it.id }) { row(it, Modifier.animateItem()) }
    if (state.completedOneTime.isNotEmpty()) {
      item(key = "completed") {
        CompletedHeader(
          count = state.completedOneTime.size,
          expanded = showCompleted,
          onClick = { showCompleted = !showCompleted },
          modifier = Modifier.animateItem(),
        )
      }
      if (showCompleted) {
        items(state.completedOneTime, key = { it.id }) { row(it, Modifier.animateItem()) }
      }
    }
  }
}

@Composable
private fun CompletedHeader(
  count: Int,
  expanded: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val label = stringResource(if (expanded) R.string.collapse else R.string.expand)
  Row(
    modifier =
      modifier.fillMaxWidth().clickable(onClickLabel = label, onClick = onClick).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.section_completed, count),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.weight(1f),
    )
    Icon(
      painter = painterResource(R.drawable.ic_expand_more),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.rotate(if (expanded) 180f else 0f),
    )
  }
}
