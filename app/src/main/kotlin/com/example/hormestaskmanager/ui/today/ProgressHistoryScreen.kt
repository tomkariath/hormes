package com.example.hormestaskmanager.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.ProgressDay
import com.example.hormestaskmanager.domain.ProgressHistory
import com.example.hormestaskmanager.ui.FittingText
import com.example.hormestaskmanager.ui.dateText
import com.example.hormestaskmanager.ui.info.MonthCalendar
import com.example.hormestaskmanager.ui.info.Stat
import com.example.hormestaskmanager.ui.theme.onTitleBar
import com.example.hormestaskmanager.ui.theme.titleBar
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/** How much of Today was done on each day, one month at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressHistoryScreen(
  history: ProgressHistory,
  snackbarHostState: SnackbarHostState,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onClose)
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.progress_history)) },
        navigationIcon = {
          IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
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
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(stringResource(R.string.last_7_days), percent(history.average(7)), Modifier.weight(1f))
        Stat(stringResource(R.string.last_30_days), percent(history.average(30)), Modifier.weight(1f))
      }
      MonthCalendar(
        firstMonth = YearMonth.from(history.firstDay),
        lastMonth = YearMonth.from(history.today),
        days = history::days,
        date = { it.date },
      ) {
        Day(it, history.today, isShown = it.date in history.firstDay..history.today)
      }
      Text(
        text = stringResource(R.string.progress_history_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun percent(progress: Double?): String =
  if (progress == null) "–" else stringResource(R.string.percent, (progress * 100).roundToInt())

/** The date with its percentage, filled from the bottom as far as that goes. */
@Composable
private fun Day(day: ProgressDay, today: LocalDate, isShown: Boolean) {
  val progress = day.progress
  val name = dateText(day.date, today)
  val description =
    when {
      !isShown -> name
      progress == null ->
        stringResource(R.string.day_description, name, stringResource(R.string.nothing_due))
      else -> stringResource(R.string.day_description, name, percent(progress))
    }
  val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
  val empty = MaterialTheme.colorScheme.surfaceContainerHigh
  val background =
    if (progress == null) Modifier
    else
      Modifier.drawBehind {
        drawRect(empty)
        val height = size.height * progress.toFloat()
        drawRect(fill, Offset(0f, size.height - height), Size(size.width, height))
      }
  Column(
    modifier =
      Modifier.padding(2.dp)
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(MaterialTheme.shapes.small)
        .then(background)
        .clearAndSetSemantics { contentDescription = description }
        .padding(vertical = 4.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "${day.date.dayOfMonth}",
      style = MaterialTheme.typography.labelMedium,
      color =
        when {
          day.date == today -> MaterialTheme.colorScheme.primary
          isShown -> MaterialTheme.colorScheme.onSurfaceVariant
          else -> MaterialTheme.colorScheme.outline
        },
    )
    if (isShown) {
      Box(Modifier.heightIn(min = 20.dp), contentAlignment = Alignment.Center) {
        FittingText(
          text = if (progress == null) "·" else percent(progress),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
