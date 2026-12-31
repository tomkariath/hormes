package com.example.hormestaskmanager.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.hormestaskmanager.R
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How far a row has to slide before letting go counts. */
private val SLIDE_DISTANCE = 96.dp

/**
 * A [row] that can slide towards the end of the line to call [onSkip], and then slides back. It
 * leaves a slide the other way alone, because that turns the page. The Material swipe box takes both.
 * The modifier for [row] offers the same to a screen reader.
 */
@Composable
fun SlideToSkip(
  onSkip: () -> Unit,
  modifier: Modifier = Modifier,
  row: @Composable (Modifier) -> Unit,
) {
  val currentOnSkip by rememberUpdatedState(onSkip)
  val label = stringResource(R.string.skip)
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  // The distance towards the end of the line, in pixels.
  val slid = remember { Animatable(0f) }
  val sign = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f

  Box(
    modifier.pointerInput(sign) {
      val enough = SLIDE_DISTANCE.toPx()
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var distance = 0f
        val start =
          awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            if (over * sign > 0) {
              change.consume()
              distance = over * sign
            }
          } ?: return@awaitEachGesture
        fun moveTo(value: Float) {
          val wasEnough = distance >= enough
          distance = value.coerceIn(0f, size.width.toFloat())
          if (!wasEnough && distance >= enough) {
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
          }
          val target = distance
          scope.launch { slid.snapTo(target) }
        }
        val finished =
          horizontalDrag(start.id) { change ->
            moveTo(distance + change.positionChange().x * sign)
            change.consume()
          }
        if (finished && distance >= enough) currentOnSkip()
        scope.launch { slid.animateTo(0f) }
      }
    }
  ) {
    if (slid.value > 0f) {
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(start = 16.dp)
            // Only seen during the slide.
            .clearAndSetSemantics {},
        contentAlignment = Alignment.CenterStart,
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }
    row(
      Modifier.semantics {
          customActions =
            listOf(
              CustomAccessibilityAction(label) {
                currentOnSkip()
                true
              }
            )
        }
        .offset { IntOffset(slid.value.roundToInt(), 0) }
        // Rows have no background of their own, so the label would show through.
        .then(
          if (slid.value > 0f) Modifier.background(MaterialTheme.colorScheme.background)
          else Modifier
        )
    )
  }
}
