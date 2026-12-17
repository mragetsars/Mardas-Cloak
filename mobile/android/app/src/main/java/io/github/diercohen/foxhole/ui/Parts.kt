package io.github.diercohen.foxhole.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.diercohen.foxhole.R

// The window's small parts, as style.css draws them on Android: its icons and flags, buttons, chips, the segmented
// switch, cards and their badges, and what the remote's focus looks like on a TV.

/** The text's color where it's drawn: an icon in it takes it, as CSS's currentColor. */
val LocalInk = staticCompositionLocalOf { Color.White }

/** A TV, driven by a remote: its focus is shown (style.css body.tv :focus). */
val LocalTv = staticCompositionLocalOf { false }

/** Composed only to be measured (the title bar's fit), never shown: nothing in it can be pressed or take the remote's focus. */
val LocalMeasuring = staticCompositionLocalOf { false }

/**
 * The controls in words that scroll under a TV's remote (Alerts.kt remoteScrolls): a post's links, its pictures that
 * link, its video. Each says where it is and whether the remote's on it, and the words' box takes the remote from one
 * to the next as it scrolls: Compose's own search never goes from a box the remote is on to what's in it.
 */
class Stops {
  class Stop(val focus: FocusRequester) {
    var at: LayoutCoordinates? = null
    var focused = false
  }

  val all = ArrayList<Stop>()
}

/** The words' controls a `tap` in them joins (null: it's in none, as everywhere but in a post's words). */
val LocalStops = staticCompositionLocalOf<Stops?> { null }

/**
 * One of index.html's icons (res/drawable/ic_*), its stroke in `tint`. The news' megaphone speaks the way the words
 * run (style.css's [dir="rtl"] rule for #i-news; the chevron's is Chevron's).
 */
@Composable
fun Ico(res: Int, modifier: Modifier = Modifier, size: Dp = 18.dp, tint: Color = LocalInk.current) {
  val turned = res == R.drawable.ic_news && LocalLayoutDirection.current == LayoutDirection.Rtl
  Image(painterResource(res), null, (if (turned) modifier.graphicsLayer { scaleX = -1f } else modifier).size(size), colorFilter = ColorFilter.tint(tint))
}

fun DrawScope.focusRing(radius: Dp, color: Color) {
  val width = 2.dp.toPx()
  val inset = width / 2
  val r = radius.toPx().coerceAtMost(minOf(size.width, size.height) / 2)
  drawRoundRect(
    color, Offset(inset, inset), Size((size.width - width).coerceAtLeast(0f), (size.height - width).coerceAtLeast(0f)),
    CornerRadius((r - inset).coerceAtLeast(0f)), style = Stroke(width),
  )
}

/** A labeled control with pointer, keyboard, accessibility and remote input. */
fun Modifier.tap(
  radius: Dp,
  enabled: Boolean = true,
  pressed: Float = 1f,
  label: String? = null,
  role: Role = Role.Button,
  onClick: () -> Unit,
) = composed {
  if (LocalMeasuring.current) return@composed Modifier
  val source = remember { MutableInteractionSource() }
  val me = remember { FocusRequester() }
  val down by source.collectIsPressedAsState()
  val focused by source.collectIsFocusedAsState()
  val tv = LocalTv.current
  val palette = LocalPalette.current
  // in words the remote scrolls (LocalStops): one of their controls
  val stops = if (tv) LocalStops.current else null
  val stop = remember(stops) { stops?.let { Stops.Stop(me) } }
  if (stops != null && stop != null) {
    DisposableEffect(stops) {
      stops.all += stop
      onDispose { stops.all -= stop }
    }
  }
  val scale by animateFloatAsState(if (down) pressed else 1f, tween(if (Motion.still) 0 else 120), label = "press")
  val lit by animateFloatAsState(if (down) 1f else 0f, tween(if (Motion.still) 0 else 130), label = "lit")
  var m = Modifier.graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
    .drawWithContent {
      drawContent()
      if (lit > 0f) {
        val r = radius.toPx().coerceAtMost(minOf(size.width, size.height) / 2)
        drawRoundRect(palette.ink.copy(alpha = 0.08f * lit), cornerRadius = CornerRadius(r))
      }
      if (focused) focusRing(radius, palette.sky)
    }
    .focusRequester(me)
    // one turned off while the remote's on it (Try again, checking) keeps it, doing nothing: else the focus would fall
    // to the next control, which OK, pressed again, would press
    .clickable(source, null, enabled || focused, role = role) {
      if (!enabled) return@clickable
      Pressed.last = me
      onClick()
    }
  if (label != null) m = m.semantics { contentDescription = label }
  if (!enabled) m = m.semantics { disabled() }
  if (stop != null) m = Modifier.onGloballyPositioned { stop.at = it }.onFocusChanged { stop.focused = it.isFocused }.then(m)
  m
}

/**
 * A column that scrolls, the remote's focus going to what's in it, not to it: Compose's scrollable takes the focus
 * itself where there's no touch (a TV), and then the remote's arrows scroll it and OK does nothing.
 */
fun Modifier.scrolls(state: androidx.compose.foundation.ScrollState): Modifier =
  focusProperties { canFocus = false }.verticalScroll(state)

/** The control last pressed: where a TV's remote goes back to as the sheet it opened closes. */
object Pressed {
  var last: FocusRequester? = null
}

/** Country flags keep their complete 4:3 artwork. Special locations use their own symbols. */
@Composable
fun Flag(code: String?, size: Dp = 36.dp, active: Boolean = false, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val res = code?.let { FLAGS[it.uppercase()] }
  val country = res != null && code != HUB
  val shape = if (country) RoundedCornerShape(4.dp) else CircleShape
  Box(
    modifier.size(width = size, height = if (country) size * 0.75f else size)
      .clip(shape).background(if (code == HUB) Color(0xFF321A69) else p.bg)
      .insetShadow(shape, 0.dp, 0.dp, 1.dp, if (active) p.a1 else p.line),
    contentAlignment = Alignment.Center,
  ) {
    when {
      code == RELAY -> Ico(R.drawable.ic_relay, size = size * 0.55f, tint = p.a2)
      code == FASTEST -> Ico(R.drawable.ic_bolt, size = size * 0.55f, tint = p.a2)
      res == null -> CssText(code.orEmpty(), style = baseText().css(12f * size.value / 36f, 700, p.ink2))
      else -> Image(painterResource(res), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
  }
}

const val RELAY = "RELAY"

/** "Fastest here" (src/servercheck.ts FASTEST_CODE): whichever location answers here quickest, picked as it connects. */
const val FASTEST = "FASTEST"

/**
 * "Fox Knocks Hub" (src/serverlist.ts HUB_CODE): wherever Firefox VPN's network sends you from here, or the hub's
 * proxies where that's blocked (src/hub.ts). A location as the countries are.
 */
const val HUB = "HUB"

/** A small flag inside a line of text (style.css .flag-i), 1.2 of the text's height. */
@Composable
fun FlagInline(code: String, size: Dp) {
  val res = FLAGS[code.uppercase()] ?: return
  val width = if (code == HUB) size else size * (4f / 3f)
  val shape = if (code == HUB) CircleShape else RoundedCornerShape(2.dp)
  Image(painterResource(res), null, Modifier.size(width, size).clip(shape), contentScale = ContentScale.Fit)
}

/** The neutral bordered surface shared by groups of related controls. */
fun Modifier.fieldsetSurface(p: Palette, color: Color = p.surface): Modifier {
  val shape = RoundedCornerShape(8.dp)
  return background(color, shape).border(1.dp, p.line, shape)
}

/** The title bar's square button (style.css .icon-btn; a phone's a little smaller): an icon, its label read out. */
@Composable
fun IconBtn(
  res: Int,
  label: String,
  size: Dp = 44.dp,
  radius: Dp = 8.dp,
  active: Boolean? = null,
  onClick: () -> Unit,
) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(radius)
  Box(
    Modifier.size(size).tap(radius, label = label, onClick = onClick).toolbarSelection(active)
      .background(if (active == true) p.selected else p.surface, shape)
      .border(1.dp, if (active == true) p.line2 else p.line, shape),
    contentAlignment = Alignment.Center,
  ) { Ico(res, tint = p.ink2) }
}

private fun Modifier.toolbarSelection(active: Boolean?) =
  if (active == null) this else semantics { selected = active }

/** A chip of the title bar (style.css .chip; a phone's a little smaller): what's in it in a row. */
@Composable
fun Chip(label: String, start: Dp, end: Dp, active: Boolean? = null, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
  val p = LocalPalette.current
  val phone = LocalScreen.current.phone
  val r = 8.dp
  val shape = RoundedCornerShape(r)
  Row(
    Modifier.widthIn(min = 44.dp).height(44.dp).tap(r, label = label, onClick = onClick).toolbarSelection(active)
      .background(if (active == true) p.selected else p.surface, shape)
      .border(1.dp, if (active == true) p.line2 else p.line, shape).padding(start = start, end = end),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (phone) 6.dp else 10.dp, Alignment.CenterHorizontally),
    content = content,
  )
}

/**
 * A badge (style.css .tier): free, on, the relay's, off, a card's New or Updated (Home.kt CardBadge), Relay offered on its own,
 * for emergencies (style.css .sos); and a location's paid (struck through) and no servers (plain words), neither on a ground.
 */
enum class TierKind { FREE, ON, RELAY, OFF, NEW, SOS, PAID, NONE }

@Composable
fun Tier(text: String, kind: TierKind, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val ink = when (kind) {
    TierKind.FREE -> if (p.unentitled) p.rose else p.mint
    TierKind.ON -> p.mint
    TierKind.RELAY, TierKind.NEW -> p.violet
    TierKind.SOS -> p.amber
    else -> p.ink3
  }
  val quiet = kind == TierKind.PAID || kind == TierKind.NONE
  CssText(
    text,
    modifier.then(if (quiet) Modifier else Modifier.background(ink.copy(alpha = 0.12f), RoundedCornerShape(5.dp)))
      .padding(horizontal = if (quiet) 2.dp else 6.dp, vertical = 3.dp),
    style = baseText().css(11f, 600, ink, lineHeight = 1.25f)
      .copy(textDecoration = if (kind == TierKind.PAID) androidx.compose.ui.text.style.TextDecoration.LineThrough else null),
    maxLines = 1, overflow = TextOverflow.Ellipsis,
  )
}

/** A label above a value (style.css .k): small capitals, spaced (Persian's letters aren't spaced: they join). */
@Composable
fun Key(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.ink3, size: Float = 10.5f, lineHeight: Float = 1.45f, spacing: Float = 0.13f) {
  val rtl = LocalType.current.rtl
  CssText(
    if (rtl) text else text.uppercase(), modifier,
    style = baseText().css(size, 650, color, lineHeight = lineHeight, spacing = if (rtl) 0f else spacing), maxLines = 1, overflow = TextOverflow.Ellipsis,
  )
}

/**
 * The segmented switch (style.css .seg): its options side by side in columns as wide as the widest, the picked one under
 * a thumb in the phase's colors that slides to it (`dim`: a grey thumb, the window's while off; `picked` -1: none).
 * `fill`: as wide as it's let be, its columns sharing it.
 */
@Composable
fun Seg(
  options: List<Pair<Int?, String>>,
  picked: Int,
  onPick: (Int) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  padX: Dp = 12.dp,
  padY: Dp = 8.dp,
  size: Float = 13.5f,
  fill: Boolean = false,
  families: List<FontFamily?>? = null, // an option's own font (null: the language's)
) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(6.dp)
  val at by keptFloatAsState(picked.coerceAtLeast(0).toFloat(), tween(160))
  val shown by keptFloatAsState(if (picked >= 0) 1f else 0f, tween(120))
  val each = remember(options.size) { List(options.size) { FocusRequester() } }
  Layout(
    content = {
      Box(Modifier.graphicsLayer { alpha = shown }.background(p.surface, shape).border(1.dp, p.line2, shape))
      options.forEachIndexed { i, (icon, label) ->
        val on = i == picked
        val ink = if (on) p.ink else p.ink3
        Row(
          Modifier.heightIn(min = 42.dp).focusRequester(each[i])
            .tap(6.dp, enabled = enabled, label = label, role = Role.RadioButton) { if (!on) onPick(i) }
            .semantics { selected = on }.padding(horizontal = padX, vertical = padY),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (icon != null) Ico(icon, size = 16.dp, tint = ink)
          val style = baseText().css(size, if (on) 650 else 500, ink, lineHeight = 1.25f)
          CssText(label, style = families?.getOrNull(i)?.let { style.copy(fontFamily = it) } ?: style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
      }
    },
    modifier = modifier.focusProperties { onEnter = { if (picked in each.indices) runCatching { each[picked].requestFocus() } } }.focusGroup()
      .graphicsLayer { alpha = if (enabled) 1f else 0.6f }.background(p.subtle, RoundedCornerShape(8.dp))
      .border(1.dp, p.line, RoundedCornerShape(8.dp)).padding(3.dp),
  ) { all, c ->
    val opts = all.drop(1)
    val room = if (c.hasBoundedWidth) c.maxWidth / opts.size else Int.MAX_VALUE
    val each = if (fill && c.hasBoundedWidth) room else minOf(room, opts.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) })
    val placed = opts.map { it.measure(Constraints.fixedWidth(each)) }
    val h = placed.maxOf { it.height }
    val th = all[0].measure(Constraints.fixed(each, h))
    layout(each * opts.size, h) {
      th.placeRelative((each * at).roundToInt(), 0)
      placed.forEachIndexed { i, o -> o.placeRelative(each * i, 0) }
    }
  }
}

/** A card of the home screen (style.css .card): a flag or icon, a label, a value, a line under it, and what's at its end. */
@Composable
fun Card(
  lead: @Composable () -> Unit,
  key: String,
  value: @Composable () -> Unit,
  sub: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  end: @Composable RowScope.() -> Unit = {},
) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(8.dp)
  Row(
    modifier
      .then(if (onClick != null) Modifier.tap(8.dp, onClick = onClick) else Modifier)
      .background(p.surface, shape).border(1.dp, p.line, shape)
      .padding(horizontal = 14.dp, vertical = LocalCardPad.current),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    lead()
    Column(Modifier.weight(1f)) {
      Line(key, baseText().css(12f, 500, p.ink3))
      Box(Modifier.padding(top = 3.dp)) { value() }
      Box(Modifier.padding(top = 1.dp)) { sub() }
    }
    end()
  }
}

/** The cards' room above and below their words (a TV's and a short screen's is less). */
val LocalCardPad = staticCompositionLocalOf { 12.dp }

/** A card's icon (style.css .card .ico): in a tile of the phase's colors, or of the card's own (`a1`, `a2`: the news'). */
@Composable
fun CardIcon(res: Int, tint: Color = LocalPalette.current.ink3) {
  Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
    Ico(res, size = 19.dp, tint = tint)
  }
}

/** color-mix(in oklab, c p, #fff): `c` lightened toward white. */
fun lerpWhite(c: Color, p: Float) = androidx.compose.ui.graphics.lerp(Color.White, c, p)

/** A card's small square button (style.css .mini): an icon, its label read out; `done` lights it in mint for a moment. */
@Composable
fun Mini(res: Int, label: String, done: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(8.dp)
  Box(
    modifier.size(40.dp).tap(8.dp, label = label, onClick = onClick)
      .background(if (done) p.mint.copy(alpha = 0.12f) else p.surface, shape)
      .border(1.dp, if (done) p.mint.copy(alpha = 0.45f) else p.line, shape),
    contentAlignment = Alignment.Center,
  ) { Ico(if (done) R.drawable.ic_check else res, size = 16.dp, tint = if (done) p.mint else p.ink2) }
}

/** The window's chevron, pointing the way the text runs. */
@Composable
fun Chevron(tint: Color = LocalPalette.current.ink3) {
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Ico(R.drawable.ic_chevron, Modifier.graphicsLayer { scaleX = if (rtl) -1f else 1f }, tint = tint)
}

/** A line of text in the window's base style. */
@Composable
fun Line(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign? = null) {
  CssText(text, modifier, style = if (align != null) style.merge(TextStyle(textAlign = align)) else style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Ink for what's inside: icons drawn in it unless told otherwise. */
@Composable
fun Inked(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalInk provides color, content = content)

/**
 * A button (style.css .btn): grey, or the fox's colors (`primary`); `done` lights it in mint for a moment, as the
 * window's flash does. `wrap`: its words go on to a second line and a third where one hasn't the room, the button as
 * tall as they need (a post's own buttons, #post-modal .actions .btn: their words aren't Foxhole's to fit).
 */
@Composable
fun Btn(
  text: String,
  modifier: Modifier = Modifier,
  icon: Int? = null,
  primary: Boolean = false,
  done: Boolean = false,
  enabled: Boolean = true,
  relay: Boolean = false,
  label: String = text,
  padX: Dp = 17.dp,
  height: Dp = 44.dp,
  size: Float = 13.5f,
  radius: Dp = 8.dp,
  wrap: Boolean = false,
  fill: androidx.compose.ui.graphics.Brush? = null, // a primary's own ground (the bridge's: Cloudflare's orange)
  glow: Color? = null, // its shadow's color with that ground (the bridge's: its orange), else the fox's
  ink: Color? = null, // its words' and icon's color, where not the usual (Add account's: black on the bridge's orange)
  onClick: () -> Unit,
) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(radius)
  val accent = if (primary && (fill != null || relay)) (if (relay) p.violet else BridgeOrange.a) else null
  val fg = ink ?: when {
    done -> p.mint
    accent != null -> if (relay && !p.dark) Color.White else Color(0xFF171717)
    primary -> p.onInk
    else -> p.ink
  }
  val ground = when {
    done -> p.mint.copy(alpha = 0.12f)
    accent != null -> accent
    primary -> p.contrast
    else -> p.surface
  }
  Row(
    modifier.heightIn(min = height).graphicsLayer { alpha = if (enabled) 1f else 0.55f }
      .tap(radius, enabled = enabled, label = label, onClick = onClick)
      .background(ground, shape)
      .then(if (primary || done) Modifier else Modifier.border(1.dp, p.line2, shape))
      .padding(horizontal = padX, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    if (done) Ico(R.drawable.ic_check, tint = fg) else if (icon != null) Ico(icon, tint = fg)
    if (text.isNotEmpty()) CssText(
      text, style = baseText().css(size, 600, fg, lineHeight = 1.25f).copy(textAlign = TextAlign.Center),
      maxLines = if (wrap) 3 else 1, overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun Switch(on: Boolean, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
  val p = LocalPalette.current
  val at by keptFloatAsState(if (on) 1f else 0f, tween(160))
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Box(
    modifier.size(48.dp, 48.dp).graphicsLayer { alpha = if (enabled) 1f else 0.55f }
      .tap(8.dp, enabled = enabled, label = label, role = Role.Switch, onClick = onClick)
      .semantics { toggleableState = ToggleableState(on) },
    contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.size(38.dp, 22.dp).background(if (on) p.violet else p.ink4, CircleShape)) {
      Box(Modifier.padding(3.dp).graphicsLayer { translationX = at * 16.dp.toPx() * if (rtl) -1 else 1 }
        .size(16.dp).background(if (on && p.dark) Color(0xFF171717) else Color.White, CircleShape))
    }
  }
}
