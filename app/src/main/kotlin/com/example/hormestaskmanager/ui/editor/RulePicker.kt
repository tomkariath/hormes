package com.example.hormestaskmanager.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle

private val RepeatOption.label: Int
  get() =
    when (this) {
      RepeatOption.DAILY -> R.string.repeat_daily
      RepeatOption.TIMES_PER_DAY -> R.string.repeat_times_per_day
      RepeatOption.TIMES_PER_WEEK -> R.string.repeat_times_per_week
      RepeatOption.TIMES_PER_MONTH -> R.string.repeat_times_per_month
      RepeatOption.WEEKDAYS -> R.string.repeat_weekdays
      RepeatOption.EVERY_N_DAYS -> R.string.repeat_every_n_days
      RepeatOption.MONTHLY -> R.string.repeat_monthly
      RepeatOption.EVERY_N_MONTHS -> R.string.repeat_every_n_months
      RepeatOption.YEARLY -> R.string.repeat_yearly
    }

/**
 * Picks one of the repeat options and shows only the fields it needs. Days and dates are optional:
 * without one, the task counts from when it was last done.
 */
@Composable
fun RulePicker(form: RuleForm, onChange: (RuleForm) -> Unit, modifier: Modifier = Modifier) {
  val locale = LocalConfiguration.current.locales[0]
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    MenuRow(
      label = stringResource(R.string.field_repeat),
      options = RepeatOption.entries,
      selected = form.option,
      text = { stringResource(it.label) },
      onSelect = { onChange(form.copy(option = it)) },
    )
    when (form.option) {
      RepeatOption.DAILY -> Unit
      RepeatOption.TIMES_PER_DAY -> CountField(form, R.string.field_times_per_day, onChange)
      RepeatOption.TIMES_PER_WEEK -> CountField(form, R.string.field_times_per_week, onChange)
      RepeatOption.TIMES_PER_MONTH -> CountField(form, R.string.field_times_per_month, onChange)
      RepeatOption.EVERY_N_DAYS -> CountField(form, R.string.field_every_n_days, onChange)
      RepeatOption.WEEKDAYS -> {
        DayChips(form.weekdays) { day ->
          val days = if (day in form.weekdays) form.weekdays - day else form.weekdays + day
          onChange(form.copy(weekdays = days))
        }
        if (form.weekdays.isEmpty()) NoFixedDayHint()
      }
      RepeatOption.MONTHLY -> DayOfMonthField(form, onChange)
      RepeatOption.EVERY_N_MONTHS -> {
        CountField(form, R.string.field_every_n_months, onChange)
        DayOfMonthField(form, onChange)
      }
      RepeatOption.YEARLY -> {
        MenuRow(
          label = stringResource(R.string.field_month),
          options = listOf(null) + Month.entries,
          selected = form.month,
          text = {
            it?.getDisplayName(TextStyle.FULL_STANDALONE, locale)
              ?: stringResource(R.string.no_fixed_date)
          },
          // A month needs a day, so start with the first.
          onSelect = { onChange(form.copy(month = it, dayOfMonth = form.dayOfMonth.ifBlank { "1" })) },
        )
        if (form.month == null) NoFixedDayHint() else DayOfMonthField(form, onChange)
      }
    }
  }
}

@Composable
private fun NoFixedDayHint() {
  Text(
    text = stringResource(R.string.no_fixed_day_hint),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun <T> MenuRow(
  label: String,
  options: List<T>,
  selected: T,
  text: @Composable (T) -> String,
  onSelect: (T) -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  Box {
    PickerRow(label = label, value = text(selected), onClick = { open = true })
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      options.forEach { option ->
        DropdownMenuItem(
          text = { Text(text(option)) },
          onClick = {
            onSelect(option)
            open = false
          },
        )
      }
    }
  }
}

@Composable
private fun DayChips(selected: Set<DayOfWeek>, onClick: (DayOfWeek) -> Unit) {
  val locale = LocalConfiguration.current.locales[0]
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DayOfWeek.entries.forEach { day ->
      FilterChip(
        selected = day in selected,
        onClick = { onClick(day) },
        label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
      )
    }
  }
}

@Composable
private fun CountField(form: RuleForm, label: Int, onChange: (RuleForm) -> Unit) {
  NumberField(
    value = form.count,
    onValueChange = { onChange(form.copy(count = it)) },
    label = stringResource(label),
    maxDigits = 3,
    isError = (form.count.toIntOrNull() ?: 0) !in 1..form.maxCount,
  )
}

@Composable
private fun DayOfMonthField(form: RuleForm, onChange: (RuleForm) -> Unit) {
  val month = form.month.takeIf { form.option == RepeatOption.YEARLY }
  val noFixedDay = month == null && form.dayOfMonth.isBlank()
  val lastDay = month?.maxLength() ?: 31
  val day = form.dayOfMonth.toIntOrNull() ?: 0
  NumberField(
    value = form.dayOfMonth,
    onValueChange = { onChange(form.copy(dayOfMonth = it)) },
    label = stringResource(
        if (month == null) R.string.field_day_of_month_optional else R.string.field_day_of_month
      ),
    maxDigits = 2,
    isError = !noFixedDay && day !in 1..lastDay,
    hint =
      when {
        noFixedDay -> stringResource(R.string.no_fixed_day_hint)
        month == null && day in 29..31 -> stringResource(R.string.day_of_month_hint)
        else -> null
      },
  )
}

@Composable
private fun NumberField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  maxDigits: Int,
  isError: Boolean,
  hint: String? = null,
) {
  OutlinedTextField(
    value = value,
    onValueChange = { text ->
      if (text.length <= maxDigits && text.all { it in '0'..'9' }) onValueChange(text)
    },
    label = { Text(label) },
    isError = isError,
    supportingText = hint?.let { { Text(it) } },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    modifier = Modifier.fillMaxWidth(),
  )
}
