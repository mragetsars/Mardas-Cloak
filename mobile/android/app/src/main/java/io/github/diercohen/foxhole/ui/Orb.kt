package io.github.diercohen.foxhole.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.diercohen.foxhole.R

data class OrbSize(val d: Dp, val label: Float, val labelBottom: Dp)

@Composable
fun Orb(
  phase: Phase,
  lost: Boolean,
  label: String,
  enabled: Boolean,
  size: OrbSize,
  focus: FocusRequester,
  onClick: () -> Unit,
) {
  val p = LocalPalette.current
  val busy = phase == Phase.BUSY
  Box(Modifier.size(size.d), contentAlignment = Alignment.Center) {
    if (busy) Comet(size.d)
    // Keep TV remote focus while busy. The label supplies the accessible name.
    Box(
      Modifier.size(size.d)
        .drawBehind {
          drawCircle(Color(0xFF321C64))
          drawCircle(if (lost) p.amber else p.a1, style = Stroke(2.dp.toPx()))
        }
        .focusRequester(focus)
        .tap(999.dp, pressed = if (enabled) 0.97f else 1f, label = label) {
          if (enabled) onClick()
        },
      contentAlignment = Alignment.Center,
    ) {
      val awake = !lost && (phase == Phase.ON || phase == Phase.GLOBAL)
      val face = if (awake) R.drawable.connection_awake else R.drawable.connection_asleep
      Image(painterResource(face), null, Modifier.offset(y = -size.d * 0.06f).size(size.d * 0.62f))
      val rtl = LocalType.current.rtl
      CssText(
        if (rtl) label else label.uppercase(),
        Modifier.align(Alignment.BottomCenter).padding(bottom = size.labelBottom),
        style = baseText().css(size.label, 700, Color.White, spacing = if (rtl) 0f else 0.16f),
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun Comet(d: Dp) {
  val p = LocalPalette.current
  val spin = rememberSpinClock()
  Canvas(Modifier.requiredSize(d + 30.dp).graphicsLayer { rotationZ = spin.value / 0.95f * 360f - 90f }) {
    val r = d.toPx() / 2 + 13.dp.toPx()
    val w = 2.75.dp.toPx()
    drawCircle(
      Brush.sweepGradient(0f to Color.Transparent, 0.52f to Color.Transparent, 0.8f to mix(p.a2, 0.75f), 0.985f to p.a1, 1f to Color.Transparent, center = center),
      r - w / 2, center, style = Stroke(w),
    )
  }
}
