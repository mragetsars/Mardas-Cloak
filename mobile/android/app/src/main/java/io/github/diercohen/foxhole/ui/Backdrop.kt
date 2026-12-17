package io.github.diercohen.foxhole.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The frame clock: it stops while the app isn't on screen (Compose pauses its frames), and the animations with it.
 * With Reduce Motion (`still`, Motion.kt) it stands at 0, each endless animation at its start.
 */
@Composable
fun rememberClock(still: Boolean): State<Float> = produceState(0f, still) {
  value = 0f
  if (still) return@produceState
  var start = -1L
  while (true) androidx.compose.runtime.withFrameMillis {
    if (start < 0) start = it
    value = (it - start) / 1000f
  }
}

/** Progress animation runs only while its indicator is present and active. */
@Composable
fun rememberSpinClock(on: Boolean = true): State<Float> = rememberClock(still = !on || Motion.still)

/** Legacy illustrations use their static pose. */
val LocalClock = staticCompositionLocalOf<State<Float>> { mutableStateOf(0f) }

/** CSS's ease-in-out. */
val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** An animation's progress at `t` seconds: `period` long, `delay` in, back and forth when `alternate`, each way eased. */
fun cycle(t: Float, period: Float, delay: Float = 0f, alternate: Boolean = false, ease: (Float) -> Float = { it }): Float {
  val x = (t - delay) / period
  val n = kotlin.math.floor(x)
  var f = x - n
  if (alternate && n.toInt() % 2 != 0) f = 1f - f
  return ease(f)
}
