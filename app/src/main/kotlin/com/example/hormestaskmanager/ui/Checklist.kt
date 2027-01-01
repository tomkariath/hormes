package com.example.hormestaskmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.Checklist
import com.example.hormestaskmanager.domain.Step

@Composable
internal fun stepCountText(checklist: Checklist): String =
  pluralStringResource(
    R.plurals.step_count,
    checklist.steps.size,
    checklist.doneCount,
    checklist.steps.size,
  )

/** A task's steps, to tick off. Not [enabled] while the task isn't due yet. */
@Composable
internal fun ChecklistSection(
  checklist: Checklist,
  enabled: Boolean,
  onStepChange: (Step, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.checklist),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = stepCountText(checklist),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
      )
    }
    checklist.steps.forEach { step ->
      key(step.id) {
        val ticked = checklist.isTicked(step)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .toggleable(
                value = ticked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onStepChange(step, it) },
              )
              .heightIn(min = 48.dp)
              .padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // The whole row is the button.
          Checkbox(checked = ticked, onCheckedChange = null, enabled = enabled)
          Text(
            text = step.text,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (ticked) TextDecoration.LineThrough else null,
            color = if (ticked || !enabled) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}
