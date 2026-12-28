package com.example.hormestaskmanager.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

private const val COUNT = 36
private const val DURATION_MS = 1_800

/** The part of the animation in which one sparkle appears and fades again. */
private const val LIFETIME = 0.5f

private val gold = Color(0xFFFFB300)

/** Positions are fractions of the available size, and [start] is a fraction of the duration. */
private class Sparkle(random: Random) {
  val x = random.nextFloat()
  val y = random.nextFloat()
  val start = random.nextFloat() * (1 - LIFETIME)
  val radius = 8 + random.nextInt(15)
  val turn = random.nextInt(-60, 60)
  val color = random.nextInt(3)
}

/**
 * Plays a short burst of sparkles for each of [bursts], and draws nothing otherwise. Touches go
 * through to what is below. If animations are turned off on the phone, the burst ends at once, so
 * nothing shows.
 */
@Composable
fun Sparkles(bursts: Flow<Unit>, modifier: Modifier = Modifier) {
  val time = remember { Animatable(1f) }
  var sparkles by remember { mutableStateOf(emptyList<Sparkle>()) }
  LaunchedEffect(bursts) {
    bursts.collectLatest {
      sparkles = List(COUNT) { Sparkle(Random) }
      time.snapTo(0f)
      time.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
    }
  }
  val colors = listOf(gold, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
  Canvas(modifier) {
    if (time.value < 1f) sparkles.forEach { draw(it, time.value, colors[it.color]) }
  }
}

private fun DrawScope.draw(sparkle: Sparkle, time: Float, color: Color) {
  val age = (time - sparkle.start) / LIFETIME
  if (age !in 0f..1f) return
  // Grows from nothing and shrinks back.
  val strength = sin(age * PI).toFloat()
  val radius = sparkle.radius.dp.toPx() * strength
  withTransform({
    translate(sparkle.x * size.width, sparkle.y * size.height)
    rotate(sparkle.turn * age, pivot = Offset.Zero)
  }) {
    drawPath(star(radius), color, alpha = strength)
  }
}

/** A star with four points, around the origin. */
private fun star(radius: Float) =
  Path().apply {
    moveTo(0f, -radius)
    quadraticTo(0f, 0f, radius, 0f)
    quadraticTo(0f, 0f, 0f, radius)
    quadraticTo(0f, 0f, -radius, 0f)
    quadraticTo(0f, 0f, 0f, -radius)
    close()
  }
