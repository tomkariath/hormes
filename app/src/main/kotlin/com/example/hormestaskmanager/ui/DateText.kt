package com.example.hormestaskmanager.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.hormestaskmanager.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** "Today", "Tomorrow", "Yesterday", or a short date. The year is shown only if it differs. */
@Composable
fun dateText(date: LocalDate, today: LocalDate): String =
  when (date) {
    today -> stringResource(R.string.due_today)
    today.plusDays(1) -> stringResource(R.string.due_tomorrow)
    today.minusDays(1) -> stringResource(R.string.due_yesterday)
    else -> {
      val skeleton = if (date.year == today.year) "EEEdMMM" else "EEEdMMMyyyy"
      formatter(skeleton).format(date)
    }
  }

/** [minuteOfDay] in the phone's 12 or 24-hour format. */
@Composable
fun timeText(minuteOfDay: Int): String {
  val skeleton = if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hma"
  return formatter(skeleton).format(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
}

@Composable
internal fun formatter(skeleton: String): DateTimeFormatter {
  val locale = LocalConfiguration.current.locales[0]
  return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}
