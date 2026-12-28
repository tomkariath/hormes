package com.example.hormestaskmanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.RecentDays
import java.time.LocalDate
import java.time.format.TextStyle

/** The sections of the three main pages. */
enum class Section {
  TODAY_ONE_TIME,
  TODAY_ROUTINES,
  TODAY_DONE,
  ONE_TIME_NOT_COMPLETED,
  ONE_TIME_COMPLETED,
  GOOD_TO_DO_NOT_COMPLETED,
  GOOD_TO_DO_COMPLETED,
}

/**
 * A section title on a shaded band, which sets the section apart from the one above. A tap shows or
 * hides the section's items, and [count] says how many are hidden. If [daysUntil] is set, there is a
 * label above each day column of the rows, ending with that day.
 */
@Composable
fun SectionHeader(
  title: String,
  count: Int,
  expanded: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
  daysUntil: LocalDate? = null,
) {
  val label = stringResource(if (expanded) R.string.collapse else R.string.expand)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .clickable(onClickLabel = label, onClick = onToggle)
        .heightIn(min = 48.dp)
        .padding(start = 16.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = if (expanded) title else stringResource(R.string.section_collapsed, title, count),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
      )
      Icon(
        painter = painterResource(R.drawable.ic_expand_more),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp).size(20.dp).rotate(if (expanded) 180f else 0f),
      )
    }
    if (expanded && daysUntil != null) DayLabels(daysUntil)
  }
}

@Composable
private fun DayLabels(today: LocalDate) {
  val locale = LocalConfiguration.current.locales[0]
  // The rows describe their own days.
  Row(Modifier.clearAndSetSemantics {}) {
    RecentDays.dates(today).forEach { date ->
      FittingText(
        text =
          if (date == today) stringResource(R.string.due_today)
          else date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
        style = MaterialTheme.typography.labelSmall,
        color =
          if (date == today) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(DAY_WIDTH),
      )
    }
  }
}
