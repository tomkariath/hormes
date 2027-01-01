package com.example.hormestaskmanager.ui.editor

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.StepDraft
import com.example.hormestaskmanager.domain.Task
import com.example.hormestaskmanager.domain.TaskDraft
import com.example.hormestaskmanager.domain.TaskKind
import com.example.hormestaskmanager.ui.FittingText
import com.example.hormestaskmanager.ui.dateText
import com.example.hormestaskmanager.ui.timeText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

private const val DEFAULT_REMINDER_MINUTE = 9 * 60

/**
 * Edits [task], or adds a new one if it is null. A new task can be of any kind, starting with
 * [initialKind]. An existing routine or Good to Do item can turn into the other. [onSave] gets the task and its start date, which
 * only matters for a new repeating task.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
  task: Task?,
  today: LocalDate,
  initialKind: TaskKind,
  onSave: (TaskDraft, LocalDate) -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  // Slides the sheet away before it is removed.
  fun closeThen(action: () -> Unit) {
    scope
      .launch { sheetState.hide() }
      .invokeOnCompletion {
        if (it == null) {
          action()
          onDismiss()
        }
      }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    properties =
      ModalBottomSheetProperties(
        // The title bar behind the sheet is black in both themes.
        isAppearanceLightStatusBars = false,
        isAppearanceLightNavigationBars = !isSystemInDarkTheme(),
      ),
  ) {
    TaskEditor(
      task = task,
      today = today,
      initialKind = initialKind,
      onSave = { draft, startDate -> closeThen { onSave(draft, startDate) } },
      onDelete = { closeThen(onDelete) },
    )
  }
}

@Composable
private fun TaskEditor(
  task: Task?,
  today: LocalDate,
  initialKind: TaskKind,
  onSave: (TaskDraft, LocalDate) -> Unit,
  onDelete: () -> Unit,
) {
  var kind by rememberSaveable { mutableStateOf(initialKind) }
  var title by rememberSaveable { mutableStateOf(task?.title.orEmpty()) }
  var notes by rememberSaveable { mutableStateOf(task?.notes.orEmpty()) }
  var dueDate by rememberSaveable { 
    // A task added from Today is most likely for today.
    mutableStateOf(if (task == null && initialKind == TaskKind.ROUTINE) today else task?.dueDate)
  }
  var reminder by rememberSaveable { mutableStateOf(task?.reminderMinute) }
  var ruleForm by rememberSaveable {
    mutableStateOf(RuleForm.from(task?.schedule?.rule))
  }
  var steps by rememberSaveable {
    mutableStateOf(task?.steps.orEmpty().mapIndexed { key, step -> StepField(key, step.text, step.id) })
  }
  var startDate by rememberSaveable { mutableStateOf(today) }
  var pickingStart by rememberSaveable { mutableStateOf(false) }
  var pickingDate by rememberSaveable { mutableStateOf(false) }
  var pickingTime by rememberSaveable { mutableStateOf(false) }

  val repeats = kind != TaskKind.ONE_TIME
  val rule = if (repeats) ruleForm.toRule(startDate) else null
  val due = if (repeats) null else dueDate
  // A reminder needs a day to fire on.
  val canRemind = repeats || due != null

  val requestNotifications = rememberNotificationRequest()
  val titleFocus = remember { FocusRequester() }
  if (task == null) LaunchedEffect(Unit) { titleFocus.requestFocus() }

  Column(
    modifier =
      Modifier.verticalScroll(rememberScrollState())
        .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = stringResource(if (task == null) R.string.new_task else R.string.edit_task),
      style = MaterialTheme.typography.titleLarge,
    )
    if (task == null || repeats) {
      KindPicker(
        kinds = if (task == null) TaskKind.entries else TaskKind.entries - TaskKind.ONE_TIME,
        selected = kind,
        onChange = { kind = it },
      )
    }
    OutlinedTextField(
      value = title,
      onValueChange = { title = it },
      label = { Text(stringResource(R.string.field_title)) },
      singleLine = true,
      keyboardOptions =
        KeyboardOptions(
          capitalization = KeyboardCapitalization.Sentences,
          imeAction = ImeAction.Next,
        ),
      modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
    )
    OutlinedTextField(
      value = notes,
      onValueChange = { notes = it },
      label = { Text(stringResource(R.string.field_notes)) },
      minLines = 2,
      maxLines = 5,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      modifier = Modifier.fillMaxWidth(),
    )
    StepFields(steps, onChange = { steps = it })
    if (repeats) {
      RulePicker(ruleForm, onChange = { ruleForm = it })
      // Editing the rule of an existing task always counts from today.
      if (task == null) {
        PickerRow(
          label = stringResource(R.string.field_start_date),
          value = dateText(startDate, today),
          onClick = { pickingStart = true },
        )
      }
    } else {
      PickerRow(
        label = stringResource(R.string.field_due_date),
        value = dueDate?.let { dateText(it, today) } ?: stringResource(R.string.no_due_date),
        onClick = { pickingDate = true },
        clearLabel = stringResource(R.string.clear_due_date),
        // A one-time reminder fires on the due date, so it can't stay without one.
        onClear =
          if (dueDate == null) null
          else {
            {
              dueDate = null
              reminder = null
            }
          },
      )
    }
    PickerRow(
      label = stringResource(R.string.field_reminder),
      value =
        when {
          !canRemind -> stringResource(R.string.reminder_needs_date)
          else -> reminder?.let { timeText(it) } ?: stringResource(R.string.no_reminder)
        },
      enabled = canRemind,
      onClick = { pickingTime = true },
      clearLabel = stringResource(R.string.clear_reminder),
      onClear = if (reminder == null) null else ({ reminder = null }),
    )
    if (canRemind && reminder != null) ReminderHint()
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (task != null) {
        TextButton(
          onClick = onDelete,
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(stringResource(R.string.delete))
        }
      }
      Spacer(Modifier.weight(1f))
      Button(
        enabled = title.isNotBlank() && (!repeats || rule != null),
        onClick = {
          val reminderMinute = reminder.takeIf { canRemind }
          val stepDrafts = steps.map { StepDraft(it.text, it.id) }
          onSave(TaskDraft(kind, title, notes, due, reminderMinute, rule, stepDrafts), startDate)
        },
      ) {
        Text(stringResource(R.string.save))
      }
    }
  }

  if (pickingStart) {
    DateDialog(
      initial = startDate,
      // An earlier start would only add entries that are already missed.
      earliest = today,
      onPick = { startDate = it },
      onDismiss = { pickingStart = false },
    )
  }
  if (pickingDate) {
    DateDialog(
      initial = dueDate ?: today,
      onPick = { dueDate = it },
      onDismiss = { pickingDate = false },
    )
  }
  if (pickingTime) {
    ReminderDialog(
      initial = reminder ?: DEFAULT_REMINDER_MINUTE,
      onPick = {
        reminder = it
        requestNotifications()
      },
      onDismiss = { pickingTime = false },
    )
  }
}

private val TaskKind.label: Int
  get() =
    when (this) {
      TaskKind.ROUTINE -> R.string.kind_routine
      TaskKind.ONE_TIME -> R.string.tab_one_time
      TaskKind.GOOD_TO_DO -> R.string.tab_good_to_do
    }

private val TaskKind.hint: Int
  get() =
    when (this) {
      TaskKind.ROUTINE -> R.string.kind_routine_hint
      TaskKind.ONE_TIME -> R.string.kind_one_time_hint
      TaskKind.GOOD_TO_DO -> R.string.kind_good_to_do_hint
    }

@Composable
private fun KindPicker(
  kinds: List<TaskKind>,
  selected: TaskKind,
  onChange: (TaskKind) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      kinds.forEachIndexed { index, kind ->
        SegmentedButton(
          selected = kind == selected,
          onClick = { onChange(kind) },
          shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
          // No check mark, so that three labels fit on a small screen.
          icon = {},
        ) {
          FittingText(stringResource(kind.label))
        }
      }
    }
    Text(
      text = stringResource(selected.hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
internal fun PickerRow(
  label: String,
  value: String,
  onClick: () -> Unit,
  clearLabel: String? = null,
  onClear: (() -> Unit)? = null,
  enabled: Boolean = true,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 56.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodyLarge,
        color =
          if (enabled) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (onClear != null) {
      IconButton(onClick = onClear) {
        Icon(painterResource(R.drawable.ic_close), contentDescription = clearLabel)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(
  initial: LocalDate,
  earliest: LocalDate? = null,
  onPick: (LocalDate) -> Unit,
  onDismiss: () -> Unit,
) {
  // The date picker works in UTC milliseconds.
  val state =
    rememberDatePickerState(
      initialSelectedDateMillis = initial.toUtcMillis(),
      selectableDates =
        object : SelectableDates {
          override fun isSelectableDate(utcTimeMillis: Long) =
            earliest == null || utcTimeMillis >= earliest.toUtcMillis()

          override fun isSelectableYear(year: Int) = earliest == null || year >= earliest.year
        },
    )
  DatePickerDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(
        enabled = state.selectedDateMillis != null,
        onClick = {
          state.selectedDateMillis?.let {
            onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
          }
          onDismiss()
        },
      ) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
  ) {
    DatePicker(state, modifier = Modifier.verticalScroll(rememberScrollState()))
  }
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDialog(initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
  val state =
    rememberTimePickerState(
      initialHour = initial / 60,
      initialMinute = initial % 60,
      is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(
        onClick = {
          onPick(state.hour * 60 + state.minute)
          onDismiss()
        }
      ) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
    },
    title = { Text(stringResource(R.string.field_reminder)) },
    text = { TimePicker(state) },
  )
}
