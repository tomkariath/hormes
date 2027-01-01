package com.example.hormestaskmanager.ui.info

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.DayCell
import com.example.hormestaskmanager.domain.RepeatRule
import com.example.hormestaskmanager.domain.Round
import com.example.hormestaskmanager.domain.Step
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.domain.TaskStats
import com.example.hormestaskmanager.ui.ChecklistSection
import com.example.hormestaskmanager.ui.FittingText
import com.example.hormestaskmanager.ui.dateText
import com.example.hormestaskmanager.ui.ruleText
import com.example.hormestaskmanager.ui.theme.onTitleBar
import com.example.hormestaskmanager.ui.theme.titleBar
import com.example.hormestaskmanager.ui.timeText
import com.example.hormestaskmanager.ui.spanCountText
import java.time.LocalDate
import kotlin.math.roundToInt

/** The details, checklist, stats and history of a repeating task. */
@Composable
fun TaskInfoScreen(
  info: TaskInfo,
  snackbarHostState: SnackbarHostState,
  onDoneChange: (Boolean) -> Unit,
  onDayEdit: (DayCell) -> Unit,
  onStepChange: (Step, Boolean) -> Unit,
  onBringBack: () -> Unit,
  onEdit: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val kind =
    if (info.item.task.kind == TaskKind.GOOD_TO_DO) R.string.tab_good_to_do
    else R.string.kind_routine
  InfoScaffold(stringResource(kind), snackbarHostState, onEdit, onClose, modifier) {
    Details(info)
    if (info.item.checklist.steps.isNotEmpty()) {
      ChecklistSection(
        checklist = info.item.checklist,
        enabled = info.item.entry.dueDate <= info.today,
        onStepChange = onStepChange,
      )
    }
    TodayButtons(info, onDoneChange)
    if (info.skippedThrough != null) {
      OutlinedButton(onClick = onBringBack, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bring_back))
      }
    }
    Stats(info.stats)
    HistoryCalendar(info, onDayEdit)
  }
}

/** The details and checklist of a one-time task. */
@Composable
fun OneTimeInfoScreen(
  task: Task,
  today: LocalDate,
  snackbarHostState: SnackbarHostState,
  onDoneChange: (Boolean) -> Unit,
  onStepChange: (Step, Boolean) -> Unit,
  onEdit: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val variant = MaterialTheme.colorScheme.onSurfaceVariant
  val done = task.completedAt != null
  InfoScaffold(stringResource(R.string.tab_one_time), snackbarHostState, onEdit, onClose, modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(task.title, style = MaterialTheme.typography.headlineSmall)
      if (task.notes != null) Text(task.notes, style = MaterialTheme.typography.bodyLarge)
      if (task.dueDate != null) {
        val date = dateText(task.dueDate, today)
        if (!done && task.dueDate < today) {
          Text(
            text = stringResource(R.string.due_overdue, date),
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          Text(stringResource(R.string.due_on, date), color = variant)
        }
      }
      if (task.reminderMinute != null) {
        Text(stringResource(R.string.reminder_at, timeText(task.reminderMinute)), color = variant)
      }
      if (task.completedOn != null) {
        Text(stringResource(R.string.done_on, dateText(task.completedOn, today)), color = variant)
      }
    }
    if (task.steps.isNotEmpty()) {
      ChecklistSection(Checklist(task.steps, Round.ONCE), enabled = true, onStepChange)
    }
    if (done) {
      OutlinedButton(onClick = { onDoneChange(false) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.mark_not_done))
      }
    } else {
      Button(onClick = { onDoneChange(true) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.mark_done))
      }
    }
  }
}

/** The title bar with Edit, above [content] that scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoScaffold(
  title: String,
  snackbarHostState: SnackbarHostState,
  onEdit: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  BackHandler(onBack = onClose)
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text(title) },
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
          }
        },
        actions = {
          TextButton(
            onClick = onEdit,
            colors = ButtonDefaults.textButtonColors(contentColor = onTitleBar),
          ) {
            Text(stringResource(R.string.edit))
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = titleBar,
            titleContentColor = onTitleBar,
            navigationIconContentColor = onTitleBar,
          ),
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.padding(innerPadding)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(24.dp),
      content = content,
    )
  }
}

@Composable
private fun Details(info: TaskInfo) {
  val task = info.item.task
  val entry = info.item.entry
  val variant = MaterialTheme.colorScheme.onSurfaceVariant
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(task.title, style = MaterialTheme.typography.headlineSmall)
    if (task.notes != null) Text(task.notes, style = MaterialTheme.typography.bodyLarge)
    Text(ruleText(info.rule), color = variant)
    if (task.reminderMinute != null) {
      Text(stringResource(R.string.reminder_at, timeText(task.reminderMinute)), color = variant)
    }
    spanCountText(info.item, info.today)?.let { Text(it, color = variant) }
    if (info.skippedThrough != null) {
      Text(stringResource(R.string.skipped_through, dateText(info.skippedThrough, info.today)))
    }
    val nextDue = info.item.nextDue
    if (nextDue != null) {
      Text(stringResource(R.string.next_due, dateText(nextDue, info.today)), color = variant)
    } else if (entry.isOverdue(info.today)) {
      Text(
        text = stringResource(R.string.due_overdue, dateText(entry.dueDate, info.today)),
        color = MaterialTheme.colorScheme.error,
      )
    }
    Text(stringResource(R.string.added_on, dateText(info.createdOn, info.today)), color = variant)
  }
}

/** Marks the task done today, or takes that back. An X-times-a-day task counts up and down. */
@Composable
private fun TodayButtons(info: TaskInfo, onDoneChange: (Boolean) -> Unit) {
  val item = info.item
  val entry = item.entry
  if (info.rule is RepeatRule.TimesPerDay && entry.dueDate == info.today) {
    TodayCount(entry.doneCount, entry.requiredCount, onDoneChange)
    return
  }
  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (!item.done) {
      Button(
        onClick = { onDoneChange(true) },
        enabled = entry.dueDate <= info.today,
        modifier = Modifier.weight(1f),
      ) {
        Text(stringResource(R.string.mark_done))
      }
    }
    if (item.done) {
      OutlinedButton(onClick = { onDoneChange(false) }, modifier = Modifier.weight(1f)) {
        Text(stringResource(R.string.undo_today))
      }
    }
  }
}

@Composable
private fun TodayCount(done: Int, required: Int, onDoneChange: (Boolean) -> Unit) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.section_done_today),
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.weight(1f),
    )
    FilledTonalIconButton(onClick = { onDoneChange(false) }, enabled = done > 0) {
      Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.count_less))
    }
    Text(
      text = stringResource(R.string.counter, done, required),
      style = MaterialTheme.typography.titleLarge,
    )
    FilledTonalIconButton(onClick = { onDoneChange(true) }, enabled = done < required) {
      Icon(painterResource(R.drawable.ic_add), stringResource(R.string.count_more))
    }
  }
}

@Composable
private fun Stats(stats: TaskStats) {
  val score =
    stats.score?.let { stringResource(R.string.percent, (it * 100).roundToInt()) }
      ?: stringResource(R.string.score_new)
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Stat(stringResource(R.string.stat_score), score, Modifier.weight(1f))
      Stat(stringResource(R.string.stat_done), "${stats.timesDone}", Modifier.weight(1f))
      Stat(stringResource(R.string.stat_missed), "${stats.timesMissed}", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Stat(stringResource(R.string.stat_streak), "${stats.currentStreak}", Modifier.weight(1f))
      Stat(stringResource(R.string.stat_best_streak), "${stats.bestStreak}", Modifier.weight(1f))
    }
  }
}

@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier.semantics(mergeDescendants = true) {},
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
      Text(value, style = MaterialTheme.typography.headlineSmall)
      FittingText(label, style = MaterialTheme.typography.bodySmall)
    }
  }
}
