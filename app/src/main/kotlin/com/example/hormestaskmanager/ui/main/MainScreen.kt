package com.example.hormestaskmanager.ui.main

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.DayState
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskWithHistory
import com.example.hormestaskmanager.ui.CountDialog
import com.example.hormestaskmanager.ui.FittingText
import com.example.hormestaskmanager.ui.Section
import com.example.hormestaskmanager.ui.SkipDialog
import com.example.hormestaskmanager.ui.Sparkles
import com.example.hormestaskmanager.ui.editor.TaskEditorSheet
import com.example.hormestaskmanager.ui.formatter
import com.example.hormestaskmanager.ui.goodtodo.GoodToDoPage
import com.example.hormestaskmanager.ui.info.OneTimeInfoScreen
import com.example.hormestaskmanager.ui.info.TaskInfoScreen
import com.example.hormestaskmanager.ui.onetime.OneTimePage
import com.example.hormestaskmanager.ui.search.SearchScreen
import com.example.hormestaskmanager.ui.theme.HormesTaskManagerTheme
import com.example.hormestaskmanager.ui.theme.onTitleBar
import com.example.hormestaskmanager.ui.theme.titleBar
import com.example.hormestaskmanager.ui.today.ProgressHistoryScreen
import com.example.hormestaskmanager.ui.today.TodayPage
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** The three swipeable lists. */
enum class MainPage(@param:StringRes val title: Int) {
  TODAY(R.string.tab_today),
  ONE_TIME(R.string.tab_one_time),
  GOOD_TO_DO(R.string.tab_good_to_do),
}

/** What the editor uses instead of an id for a new task. Stored ids start at 1. */
private const val NEW_ONE_TIME = 0L
private const val NEW_IN_TODAY = -1L
private const val NEW_GOOD_TO_DO = -2L

/** Not a more exact type, so that file apps keep the name as it is. */
private const val BACKUP_TYPE = "application/octet-stream"

/** Keys for the saved state of each screen. */
private const val LISTS = "lists"
private const val SEARCH = "search"

@Composable
fun MainScreen(
  modifier: Modifier = Modifier,
  viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory),
  appLockOn: Boolean = false,
  onAppLockClick: () -> Unit = {},
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var editing by rememberSaveable { mutableStateOf<Long?>(null) }
  // The task whose info screen is open.
  var viewing by rememberSaveable { mutableStateOf<Long?>(null) }
  var showingProgress by rememberSaveable { mutableStateOf(false) }
  var searching by rememberSaveable { mutableStateOf(false) }
  // The past day of an X-times-a-day task whose count is being changed.
  var countEdit by remember { mutableStateOf<Pair<RoutineItem, DayCell>?>(null) }
  // The task on Today that was slid to "Won't do".
  var skipping by rememberSaveable { mutableStateOf<Long?>(null) }
  val onDayEdit: (RoutineItem, DayCell) -> Unit = { item, day ->
    if (day.requiredCount > 1) countEdit = item to day
    else viewModel.setDayDone(item, day.date, done = day.state != DayState.Done)
  }
  // Kept here so that opening search or changing the page keeps the sections as they are.
  var collapsed by rememberSaveable {
    mutableStateOf(setOf(Section.TODAY_DONE, Section.ONE_TIME_COMPLETED))
  }
  // Kept here so that closing search returns to the same page.
  val pagerState = rememberPagerState { MainPage.entries.size }

  val backUp =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { uri ->
      uri?.let(viewModel::backUp)
    }
  val openBackup =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      uri?.let(viewModel::openBackup)
    }
  val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()

  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(viewModel, lifecycleOwner) {
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.followDate() }
  }

  val deletedMessage = stringResource(R.string.task_deleted)
  val undo = stringResource(R.string.undo)
  val doneMessage = stringResource(R.string.task_done)
  val notDoneMessage = stringResource(R.string.task_not_done)
  val dayTitle = stringResource(R.string.title_and_day)
  val countMessage = stringResource(R.string.counter_description)
  val notDueMessage = stringResource(R.string.not_due_until)
  val skippedMessage = stringResource(R.string.task_skipped)
  val savedInMessage = stringResource(R.string.saved_in)
  val pageTitles = MainPage.entries.map { stringResource(it.title) }
  val nextDueMessage = stringResource(R.string.saved_next_due)
  val dateFormatter = formatter("EEEdMMMyyyy")
  val backupFailedMessage = stringResource(R.string.backup_failed)
  val restoreFailedMessage = stringResource(R.string.restore_failed)
  val resources = LocalResources.current
  LaunchedEffect(viewModel) {
    // A new message replaces the current one, so quick long presses don't queue up.
    viewModel.messages.collectLatest { message ->
      when (message) {
        is MainMessage.Deleted -> {
          val result =
            snackbarHostState.showSnackbar(deletedMessage, undo, duration = SnackbarDuration.Long)
          if (result == SnackbarResult.ActionPerformed) viewModel.restore(message.task)
        }
        is MainMessage.Completed -> {
          val text =
            if (message.required > 1) countMessage.format(message.title, message.done, message.required)
            else doneMessage.format(message.title)
          val result = snackbarHostState.showSnackbar(text, undo, duration = SnackbarDuration.Short)
          if (result == SnackbarResult.ActionPerformed) {
            if (message.stepId != null) viewModel.undoLastStep(message.id, message.stepId)
            else viewModel.setDone(message.id, false)
          }
        }
        is MainMessage.DayChanged -> {
          val name = dayTitle.format(message.title, dateFormatter.format(message.date))
          val text =
            when {
              message.required > 1 -> countMessage.format(name, message.done, message.required)
              message.done > 0 -> doneMessage.format(name)
              else -> notDoneMessage.format(name)
            }
          val result = snackbarHostState.showSnackbar(text, undo, duration = SnackbarDuration.Short)
          if (result == SnackbarResult.ActionPerformed) viewModel.restore(message.edited)
        }
        is MainMessage.Skipped -> {
          val text = skippedMessage.format(message.title, dateFormatter.format(message.backOn))
          val result = snackbarHostState.showSnackbar(text, undo, duration = SnackbarDuration.Long)
          if (result == SnackbarResult.ActionPerformed) viewModel.restore(message.skipped)
        }
        is MainMessage.NotDueYet ->
          snackbarHostState.showSnackbar(notDueMessage.format(dateFormatter.format(message.date)))
        is MainMessage.SavedIn ->
          snackbarHostState.showSnackbar(savedInMessage.format(pageTitles[message.page.ordinal]))
        is MainMessage.NextDue ->
          snackbarHostState.showSnackbar(nextDueMessage.format(dateFormatter.format(message.date)))
        is MainMessage.BackedUp ->
          snackbarHostState.showSnackbar(
            resources.getQuantityString(R.plurals.backed_up, message.tasks, message.tasks)
          )
        is MainMessage.BackupFailed -> snackbarHostState.showSnackbar(backupFailedMessage)
        is MainMessage.Restored ->
          snackbarHostState.showSnackbar(
            resources.getQuantityString(R.plurals.restored, message.tasks, message.tasks)
          )
        is MainMessage.RestoreFailed ->
          snackbarHostState.showSnackbar(restoreFailedMessage, duration = SnackbarDuration.Long)
      }
    }
  }

  // One-time tasks have no history, so without steps to tick they go straight to the editor.
  val onTaskClick: (Long) -> Unit = { id ->
    val task = state?.findTask(id)
    if (task?.kind == TaskKind.ONE_TIME && task.steps.isEmpty()) editing = id else viewing = id
  }
  val progressHistory = remember(state, showingProgress) {
    if (showingProgress) state?.progressHistory() else null
  }
  val info = remember(state, viewing) { viewing?.let { state?.findInfo(it) } }
  val oneTime = viewing?.let { state?.findTask(it) }?.takeIf { it.kind == TaskKind.ONE_TIME }
  // Keeps the scroll position and sections of a list while a task is open.
  val screens = rememberSaveableStateHolder()

  Box(modifier) {
    if (info != null) {
      TaskInfoScreen(
        info = info,
        snackbarHostState = snackbarHostState,
        onDoneChange = { viewModel.setDone(info.item.task.id, it) },
        onDayEdit = { onDayEdit(info.item, it) },
        onStepChange = { step, done -> viewModel.setStepDone(info.item.task.id, step.id, done) },
        onBringBack = { viewModel.bringBack(info.item.task.id) },
        onEdit = { editing = info.item.task.id },
        onClose = { viewing = null },
      )
    } else if (oneTime != null) {
      OneTimeInfoScreen(
        task = oneTime,
        today = state?.today ?: LocalDate.now(),
        snackbarHostState = snackbarHostState,
        onDoneChange = { viewModel.setDone(oneTime.id, it) },
        onStepChange = { step, done -> viewModel.setStepDone(oneTime.id, step.id, done) },
        onEdit = { editing = oneTime.id },
        onClose = { viewing = null },
      )
    } else if (progressHistory != null) {
      ProgressHistoryScreen(
        history = progressHistory,
        snackbarHostState = snackbarHostState,
        onClose = { showingProgress = false },
      )
    } else if (searching) {
      val query by viewModel.query.collectAsStateWithLifecycle()
      val results by viewModel.searchResults.collectAsStateWithLifecycle()
      screens.SaveableStateProvider(SEARCH) {
        SearchScreen(
          query = query,
          onQueryChange = viewModel::search,
          results = results,
          snackbarHostState = snackbarHostState,
          onDoneChange = viewModel::setDone,
          onDayEdit = onDayEdit,
          onTaskClick = onTaskClick,
          onClose = {
            searching = false
            screens.removeState(SEARCH)
            viewModel.search("")
          },
        )
      }
    } else {
      screens.SaveableStateProvider(LISTS) {
        MainContent(
          state = state,
          pagerState = pagerState,
          snackbarHostState = snackbarHostState,
          onDoneChange = viewModel::setDone,
          onDayEdit = onDayEdit,
          collapsed = collapsed,
          onToggle = { collapsed = if (it in collapsed) collapsed - it else collapsed + it },
          onTaskClick = onTaskClick,
          onReorder = viewModel::reorder,
          onAddClick = { page ->
            editing =
              when (page) {
                MainPage.TODAY -> NEW_IN_TODAY
                MainPage.ONE_TIME -> NEW_ONE_TIME
                MainPage.GOOD_TO_DO -> NEW_GOOD_TO_DO
              }
          },
          onSearchClick = { searching = true },
          onProgressClick = { showingProgress = true },
          onSkip = { skipping = it },
          onBackUpClick = { backUp.launch("hormes-${LocalDate.now()}.db") },
          // Any type, because file apps don't agree on the type of a backup.
          onRestoreClick = { openBackup.launch(arrayOf("*/*")) },
          appLockOn = appLockOn,
          onAppLockClick = onAppLockClick,
        )
      }
    }
    Sparkles(viewModel.allDone, Modifier.matchParentSize())
  }

  pendingRestore?.let { backup ->
    RestoreDialog(
      tasksInBackup = backup.taskCount,
      onConfirm = viewModel::confirmRestore,
      onDismiss = viewModel::cancelRestore,
    )
  }

  countEdit?.let { (item, day) ->
    CountDialog(
      title = item.task.title,
      day = dateFormatter.format(day.date),
      done = day.doneCount,
      required = day.requiredCount,
      onSave = { viewModel.setDayCount(item, day.date, it, day.requiredCount) },
      onDismiss = { countEdit = null },
    )
  }

  val current = state
  val skippingTask = skipping?.let { current?.findTask(it) }
  if (current != null && skippingTask != null) {
    SkipDialog(
      title = skippingTask.title,
      today = current.today,
      backOn = { current.dueAfterSkip(skippingTask.id, it) },
      onConfirm = { viewModel.skip(skippingTask.id, it) },
      onDismiss = { skipping = null },
    )
  }

  val editingId = editing
  if (current != null && editingId != null) {
    val task = current.findTask(editingId)
    val newKind =
      when (editingId) {
        NEW_IN_TODAY -> TaskKind.ROUTINE
        NEW_ONE_TIME -> TaskKind.ONE_TIME
        NEW_GOOD_TO_DO -> TaskKind.GOOD_TO_DO
        else -> null
      }
    val kind = task?.kind ?: newKind
    if (kind != null) {
      TaskEditorSheet(
        task = task,
        today = current.today,
        initialKind = kind,
        onSave = { draft, startDate ->
          val page = MainPage.entries[pagerState.currentPage].takeIf { !searching }
          viewModel.save(task?.id, draft, startDate, page)
        },
        onDelete = {
          viewing = null
          viewModel.delete(editingId)
        },
        onDismiss = { editing = null },
      )
    }
  }
}

@Composable
private fun RestoreDialog(tasksInBackup: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.restore_title)) },
    text = { Text(pluralStringResource(R.plurals.restore_text, tasksInBackup, tasksInBackup)) },
    confirmButton = {
      TextButton(onClick = onConfirm) { Text(stringResource(R.string.restore_confirm)) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  )
}

/** The menu in the title bar. */
@Composable
private fun MoreMenu(
  onBackUpClick: () -> Unit,
  onRestoreClick: () -> Unit,
  appLockOn: Boolean,
  onAppLockClick: () -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { open = true }) {
      Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.back_up_now)) },
        onClick = {
          open = false
          onBackUpClick()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.restore_backup)) },
        onClick = {
          open = false
          onRestoreClick()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.app_lock)) },
        trailingIcon = { Checkbox(checked = appLockOn, onCheckedChange = null) },
        onClick = {
          open = false
          onAppLockClick()
        },
        modifier = Modifier.semantics { toggleableState = ToggleableState(appLockOn) },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContent(
  state: MainUiState?,
  pagerState: PagerState,
  snackbarHostState: SnackbarHostState,
  onDoneChange: (Long, Boolean) -> Unit,
  onDayEdit: (RoutineItem, DayCell) -> Unit,
  collapsed: Set<Section>,
  onToggle: (Section) -> Unit,
  onTaskClick: (Long) -> Unit,
  onReorder: (List<Long>) -> Unit,
  onAddClick: (MainPage) -> Unit,
  onSearchClick: () -> Unit,
  onProgressClick: () -> Unit,
  onSkip: (Long) -> Unit,
  onBackUpClick: () -> Unit,
  onRestoreClick: () -> Unit,
  appLockOn: Boolean,
  onAppLockClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pages = MainPage.entries
  val scope = rememberCoroutineScope()

  Scaffold(
    modifier = modifier,
    topBar = {
      Column {
        CenterAlignedTopAppBar(
          title = { Text(stringResource(R.string.app_name)) },
          actions = {
            IconButton(onClick = onSearchClick) {
              Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search))
            }
            MoreMenu(onBackUpClick, onRestoreClick, appLockOn, onAppLockClick)
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = titleBar,
              titleContentColor = onTitleBar,
              actionIconContentColor = onTitleBar,
            ),
        )
        PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
          pages.forEachIndexed { index, page ->
            Tab(
              selected = pagerState.currentPage == index,
              onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
              text = { FittingText(stringResource(page.title)) },
            )
          }
        }
      }
    },
    floatingActionButton = {
      FloatingActionButton(onClick = { onAddClick(pages[pagerState.currentPage]) }) {
        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_task))
      }
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    HorizontalPager(state = pagerState, modifier = Modifier.padding(innerPadding).fillMaxSize()) {
      index ->
      // Blank until the first load.
      if (state != null) {
        when (pages[index]) {
          MainPage.TODAY ->
            TodayPage(
              state,
              onDoneChange,
              onDayEdit,
              onTaskClick,
              onProgressClick,
              onSkip,
              collapsed,
              onToggle,
            )
          MainPage.ONE_TIME -> OneTimePage(state, onDoneChange, onTaskClick, onReorder, collapsed, onToggle)
          MainPage.GOOD_TO_DO -> GoodToDoPage(state, onDoneChange, onDayEdit, onTaskClick, collapsed, onToggle)
        }
      }
    }
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  val today = LocalDate.of(2027, 1, 4)
  val task =
    Task(
      id = 1,
      kind = TaskKind.ONE_TIME,
      title = "Post the letter",
      notes = null,
      createdAt = Instant.EPOCH,
      dueDate = today,
      completedAt = null,
      completedOn = null,
      reminderMinute = 540,
      schedule = null,
    )
  HormesTaskManagerTheme {
    MainContent(
      state = mainUiState(listOf(TaskWithHistory(task, emptyList())), today),
      pagerState = rememberPagerState { MainPage.entries.size },
      snackbarHostState = SnackbarHostState(),
      onDoneChange = { _, _ -> },
      onDayEdit = { _, _ -> },
      collapsed = emptySet(),
      onToggle = {},
      onTaskClick = {},
      onReorder = {},
      onAddClick = {},
      onSearchClick = {},
      onProgressClick = {},
      onSkip = {},
      onBackUpClick = {},
      onRestoreClick = {},
      appLockOn = false,
      onAppLockClick = {},
    )
  }
}
