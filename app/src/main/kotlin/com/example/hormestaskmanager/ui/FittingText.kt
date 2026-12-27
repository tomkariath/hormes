package com.example.hormestaskmanager.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

/** One line of text that shrinks to fit its space, for phones set to very large text. */
@Composable
fun FittingText(
  text: String,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalTextStyle.current,
  color: Color = Color.Unspecified,
  textAlign: TextAlign? = null,
) {
  Text(
    text = text,
    modifier = modifier,
    style = style,
    color = color,
    textAlign = textAlign,
    maxLines = 1,
    // Without this, a second word that wraps out of sight counts as fitting.
    softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
  )
}
