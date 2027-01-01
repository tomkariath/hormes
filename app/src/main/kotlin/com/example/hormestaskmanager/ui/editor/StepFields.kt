package com.example.hormestaskmanager.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import java.io.Serializable

/**
 * A step while it is being edited. [key] tells the fields apart, and [id] is null for a new step.
 * Serializable so it can be saved with the screen.
 */
data class StepField(val key: Int, val text: String = "", val id: Long? = null) : Serializable

/** Adds an empty field after the one at [index], with a key that isn't used yet. */
fun List<StepField>.withNewAfter(index: Int): List<StepField> {
  val new = StepField(key = (maxOfOrNull { it.key } ?: -1) + 1)
  return take(index + 1) + new + drop(index + 1)
}

/** The steps of the checklist. Enter on the keyboard adds one below the current one. */
@Composable
internal fun StepFields(steps: List<StepField>, onChange: (List<StepField>) -> Unit) {
  // The field that was just added, which takes the keyboard.
  var added by remember { mutableStateOf<Int?>(null) }
  fun addAfter(index: Int) {
    val changed = steps.withNewAfter(index)
    added = changed[index + 1].key
    onChange(changed)
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    steps.forEachIndexed { index, step ->
      key(step.key) {
        val focus = remember { FocusRequester() }
        if (added == step.key) {
          LaunchedEffect(Unit) {
            focus.requestFocus()
            added = null
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = step.text,
            onValueChange = { text ->
              onChange(steps.map { if (it.key == step.key) it.copy(text = text) else it })
            },
            label = { Text(stringResource(R.string.step_number, index + 1)) },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
              ),
            keyboardActions = KeyboardActions(onNext = { addAfter(index) }),
            modifier = Modifier.weight(1f).focusRequester(focus),
          )
          IconButton(onClick = { onChange(steps.filter { it.key != step.key }) }) {
            Icon(
              painterResource(R.drawable.ic_close),
              stringResource(R.string.remove_step, index + 1),
            )
          }
        }
      }
    }
    TextButton(onClick = { addAfter(steps.lastIndex) }, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.add_step))
    }
  }
}
