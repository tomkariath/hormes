package com.example.hormestaskmanager.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.ui.EmptyMessage
import com.example.hormestaskmanager.ui.RoutineRow
import com.example.hormestaskmanager.ui.SectionHeader
import com.example.hormestaskmanager.ui.SimpleTaskRow
import com.example.hormestaskmanager.ui.main.RoutineItem
import com.example.hormestaskmanager.ui.theme.onTitleBar
import com.example.hormestaskmanager.ui.theme.titleBar

/** Finds tasks in every list, including routines that aren't due today. */
@Composable
fun SearchScreen(
  query: String,
  onQueryChange: (String) -> Unit,
  results: SearchResults?,
  snackbarHostState: SnackbarHostState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onClose)
  Scaffold(
    modifier = modifier,
    topBar = { SearchBar(query, onQueryChange, onClose) },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    val content =
      Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding().fillMaxSize()
    when {
      query.isBlank() -> EmptyMessage(stringResource(R.string.search_hint), content)
      // Blank until the first results arrive.
      results == null -> Unit
      results.groups.isEmpty() ->
        EmptyMessage(stringResource(R.string.search_empty, results.query), content)
      else -> ResultList(results, onDoneChange, onDayEdit, onTaskClick, content)
    }
  }
}

@Composable
private fun ResultList(
  results: SearchResults,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  onTaskClick: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var collapsed by rememberSaveable { mutableStateOf(emptySet<TaskKind>()) }
  LazyColumn(modifier, contentPadding = PaddingValues(bottom = 16.dp)) {
    results.groups.forEach { (kind, items) ->
      item(key = kind.name) {
        SectionHeader(
          title = stringResource(kind.label),
          count = items.size,
          expanded = kind !in collapsed,
          onToggle = { collapsed = if (kind in collapsed) collapsed - kind else collapsed + kind },
          daysUntil = results.today.takeIf { items.any { it.scheduled != null } },
        )
      }
      if (kind in collapsed) return@forEach
      items(items, key = { it.task.id }) { (task, scheduled) ->
        if (scheduled != null) {
          RoutineRow(
            item = scheduled,
            onDayEdit = { onDayEdit(scheduled, it) },
            today = results.today,
            onDoneChange = { onDoneChange(task.id, it) },
            onClick = { onTaskClick(task.id) },
            showNextDue = true,
          )
        } else {
          SimpleTaskRow(
            task = task,
            today = results.today,
            onDoneChange = { onDoneChange(task.id, it) },
            onClick = { onTaskClick(task.id) },
          )
        }
      }
    }
  }
}

private val TaskKind.label: Int
  get() =
    when (this) {
      TaskKind.ROUTINE -> R.string.section_routines
      TaskKind.ONE_TIME -> R.string.section_one_time
      TaskKind.GOOD_TO_DO -> R.string.tab_good_to_do
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
  val content = onTitleBar
  val focus = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current
  // Coming back to results from a task leaves the keyboard closed.
  LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

  TopAppBar(
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = titleBar,
        titleContentColor = content,
        navigationIconContentColor = content,
        actionIconContentColor = content,
      ),
    navigationIcon = {
      IconButton(onClick = onClose) {
        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.close_search))
      }
    },
    title = {
      TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors =
          TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = content,
            unfocusedTextColor = content,
            focusedPlaceholderColor = content,
            unfocusedPlaceholderColor = content,
            cursorColor = content,
          ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        // Results are already up to date, so this only hides the keyboard.
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
      )
    },
    actions = {
      if (query.isNotEmpty()) {
        IconButton(
          onClick = {
            onQueryChange("")
            focus.requestFocus()
          }
        ) {
          Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
        }
      }
    },
  )
}
