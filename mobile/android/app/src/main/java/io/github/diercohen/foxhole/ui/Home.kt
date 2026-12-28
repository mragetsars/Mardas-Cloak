package io.github.diercohen.foxhole.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.diercohen.foxhole.R
import java.text.NumberFormat
import kotlinx.coroutines.delay

// The home screen (index.html's .titlebar and .hero; app.js renderHeader, renderHero, renderCards, renderToast): the
// title bar, and the orb, what's on, the mode switch and the cards in a glass panel, the toast at its top.

/** A flag's place in a text (the window's flagInline): drawn in by FlagText. */
const val FLAG_MARK = ''

/** A location as the window says where it is: its flag, if it has one, then its name. */
fun where(c: Country?): String = if (c == null) "" else (if (FLAGS.containsKey(c.code.uppercase())) "$FLAG_MARK${c.code}$FLAG_MARK" else "") + c.name

/** A line with a location's flag in it (`where`), the flag 1.2 of the text's height, a little room after it. */
@Composable
fun FlagText(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign = TextAlign.Start) =
  FlagText(AnnotatedString(text), style, modifier, maxLines, align)

/** The same, of a line with styles of its own (a location row's code line: Locations.kt codeLine). */
@Composable
fun FlagText(text: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign = TextAlign.Start) {
  val codes = mutableListOf<String>() // the flags', between each two marks
  val size = style.fontSize
  val annotated: AnnotatedString = buildAnnotatedString {
    var from = 0
    var flag = false
    for (i in 0..text.length) {
      if (i < text.length && text.text[i] != FLAG_MARK) continue
      if (flag) text.text.substring(from, i).let { codes += it; appendInlineContent("flag:$it", " ") } else append(text.subSequence(from, i))
      flag = !flag
      from = i + 1
    }
  }
  // the flag before its name, the room after it toward the name: on the right in Persian
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val inline = codes.associate { code ->
    "flag:$code" to InlineTextContent(Placeholder(1.84.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
      Box(Modifier.fillMaxSize(), contentAlignment = if (rtl) androidx.compose.ui.AbsoluteAlignment.CenterRight else androidx.compose.ui.AbsoluteAlignment.CenterLeft) {
        FlagInline(code, with(LocalDensity.current) { (size * 1.2f).toDp() })
      }
    }
  }
  CssText(annotated, modifier, style = style.merge(TextStyle(textAlign = align)), maxLines = maxLines, overflow = TextOverflow.Ellipsis, inlineContent = inline)
}

fun Modifier.setupSurface(p: Palette): Modifier {
  val shape = RoundedCornerShape(10.dp)
  return background(p.surface, shape).border(1.dp, p.line, shape)
}

private class HomeSize(screen: Screen) {
  val face = if (screen.short) 92.dp else 120.dp
  val cardsTop = if (screen.short) 18.dp else 24.dp
  val cardPad = if (screen.short) 8.dp else 11.dp
  val twoColumns = !screen.phone || screen.w >= 600.dp
}

@Composable
fun Home(s: State, nav: Nav) {
  val screen = LocalScreen.current
  val scroll = rememberScrollState()
  val orbFocus = remember { FocusRequester() }
  var focused by remember { mutableStateOf(false) }
  // whether a TV's remote is in the home screen (not in a sheet, nor nowhere)
  val remote = Modifier.onFocusChanged { focused = it.hasFocus }.focusGroup()
  // a phone's Update button (only an arrow), in the window, and whether a toast is up: for its popover (UpdateTip)
  val pill = remember { mutableStateOf<Rect?>(null) }
  val toasting = remember { mutableStateOf(false) }
  // a phone's brand (the logo and the wordmark), in the window, whether its popover's open, and where that is (VersionTip)
  val brand = remember { mutableStateOf<Rect?>(null) }
  val verOpen = remember { mutableStateOf(false) }
  val verBox = remember { mutableStateOf<Rect?>(null) }
  val covered = nav.top != null
  val behindPanel = if (covered) Modifier.focusProperties { canFocus = false }.semantics { hideFromAccessibility() } else Modifier
  if (screen.phone) {
    // a phone's: one column that scrolls, the title bar on top of it, glass once the page is under it
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(
      Modifier.fillMaxSize().then(remote).onGloballyPositioned { at = it.positionInRoot() }
        // a press anywhere but the brand's popover and the brand closes it, as Radix's, and still goes where it was
        .pointerInput(verOpen.value) {
          if (!verOpen.value) return@pointerInput
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position + at
            if (listOfNotNull(brand.value, verBox.value).none { it.contains(down) }) verOpen.value = false
          }
        },
    ) {
      Column(Modifier.fillMaxSize().then(behindPanel).scrolls(scroll).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Spacer(Modifier.height(screen.toolbarHeight))
        Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) { Hero(s, nav, orbFocus, toasting) }
      }
      Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing).background(LocalPalette.current.bg))
        Box(
          Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .background(LocalPalette.current.bg),
        ) { TitleBar(s, nav, pill, brand) { verOpen.value = !verOpen.value } }
      }
      UpdateTip(s, nav, pill.value, toasting.value, aside = verOpen.value)
      VersionTip(s, nav, brand.value, verOpen, verBox)
    }
  } else {
    // a TV's: the title bar, and under it a column that scrolls
    Column(Modifier.fillMaxSize().then(remote).windowInsetsPadding(WindowInsets.safeDrawing)) {
      TitleBar(s, nav)
      Column(Modifier.weight(1f).then(behindPanel).scrolls(scroll).padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) { Hero(s, nav, orbFocus) }
    }
  }
  val orbOn = (s.phase != Phase.BUSY || s.cancellable) && (s.signedIn || s.guest != null)
  // something over the home screen: a sheet, a dialog, the sign-in screen, Mozilla's page
  // a TV's remote: on the orb at first (Compose would start on the title bar's first chip), once the window has it
  // (before, a request is lost) and the screen is laid out; back on what opened what was over it as that goes; and on
  // the orb if it's nowhere
  val windowFocused = LocalWindowInfo.current.isWindowFocused
  var first by remember { mutableStateOf(true) }
  LaunchedEffect(screen.tv, orbOn, covered, windowFocused, focused) {
    if (!screen.tv || !orbOn || covered || !windowFocused || (!first && focused)) return@LaunchedEffect
    withFrameNanos {}
    val back = if (first) null else nav.backTo(null)
    if (back == null || !runCatching { back.requestFocus() }.getOrDefault(false)) runCatching { orbFocus.requestFocus() }
    first = false
  }
}

// ── The title bar ────────────────────────────────────────────────────────────────────────────

/**
 * The title bar (style.css .titlebar): its items keep their size, and where they don't all fit the least needed give
 * way whole, in turn (app.js fitBar): the wordmark, the data's words, the logo.
 */
@Composable
private fun TitleBar(s: State, nav: Nav, pill: MutableState<Rect?>? = null, brand: MutableState<Rect?>? = null, onBrand: (() -> Unit)? = null) {
  val screen = LocalScreen.current
  val phone = screen.phone
  val p = LocalPalette.current
  SubcomposeLayout(
    Modifier.fillMaxWidth().height(screen.toolbarHeight)
      .background(p.bg)
      .drawBehind { drawLine(p.line, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 1.dp.toPx()) }
      .padding(start = if (phone) 12.dp else 20.dp, end = if (phone) 12.dp else 20.dp),
  ) { c ->
    val loose = c.copy(minWidth = 0, maxWidth = Constraints.Infinity)
    var level = 0
    while (level < 3) {
      val need = subcompose("measure$level") {
        androidx.compose.runtime.CompositionLocalProvider(LocalMeasuring provides true) { BarItems(s, nav, level, measuring = true) }
      }.sumOf { it.measure(loose).width }
      if (need <= c.maxWidth) break
      level++
    }
    val row = subcompose("bar") { BarItems(s, nav, level, measuring = false, pill, brand, onBrand) }.map { it.measure(c.copy(minWidth = c.maxWidth)) }
    layout(c.maxWidth, c.maxHeight) { row.forEach { it.place(0, (c.maxHeight - it.height) / 2) } }
  }
}

/**
 * The bar's items at a fit `level` (0: all; 1: no wordmark; 2: no data words; 3: no logo). Measuring: in a row of their
 * own sizes. `pill` is told where the Update button is, `brand` where the brand is (a tap on it: `onBrand`).
 */
@Composable
private fun BarItems(
  s: State,
  nav: Nav,
  level: Int,
  measuring: Boolean,
  pill: MutableState<Rect?>? = null,
  brand: MutableState<Rect?>? = null,
  onBrand: (() -> Unit)? = null,
) {
  val screen = LocalScreen.current
  val phone = screen.phone
  val gap = if (phone) 6.dp else 10.dp
  Row(
    if (measuring) Modifier else Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(gap),
  ) {
    if (level < 3) Brand(phone, word = level < 1, brand, onBrand)
    if (!measuring) Spacer(Modifier.weight(1f))
    s.update?.let { UpdatePill(it, phone, nav, if (pill != null) Modifier.onGloballyPositioned { c -> pill.value = c.boundsInRoot() } else Modifier) }
    DataChip(s, phone, words = level < 2, nav)
    AccountChip(s, phone, nav)
    val w = LocalWords.current
    IconBtn(R.drawable.ic_terminal, w.t("Logs"), active = nav.sheet == SheetId.LOGS) { nav.toggle(SheetId.LOGS) }
    IconBtn(R.drawable.ic_sliders, w.t("Settings"), active = nav.sheet == SheetId.SETTINGS) { nav.toggle(SheetId.SETTINGS) }
  }
}

/**
 * The logo and the wordmark. A phone's, tapped (either: they're one button, and shrink as one), says the version
 * (VersionTip): `bounds` is told where they are.
 */
@Composable
private fun Brand(phone: Boolean, word: Boolean, bounds: MutableState<Rect?>? = null, onTap: (() -> Unit)? = null) {
  val p = LocalPalette.current
  val w = LocalWords.current
  var modifier: Modifier = Modifier
  if (bounds != null && onTap != null) {
    DisposableEffect(bounds) { onDispose { bounds.value = null } }
    modifier = modifier.onGloballyPositioned { bounds.value = it.boundsInRoot() }.tap(8.dp, label = w.t("Version"), onClick = onTap)
  }
  Row(modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Image(painterResource(R.drawable.ic_cloak), null, Modifier.size(if (phone) 24.dp else 28.dp))
    if (word) Line(w.t("Mardas Cloak"), baseText().css(15f, 650, p.ink, lineHeight = 1.2f))
  }
}

/** The data chip (style.css .chip.data): a ring of what's left, and the words (a TV's with their label). */
@Composable
private fun DataChip(s: State, phone: Boolean, words: Boolean, nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val u = s.usage
  val r = s.relayStats
  val nf = remember { NumberFormat.getIntegerInstance() }
  val fraction = if (r != null) (1f - r.relayed / 20000f).coerceAtLeast(0f) else if (u == null) 0f else if (u.unlimited) 1f else u.fraction
  val unlimited = r == null && u?.unlimited == true
  val shown by animateFloatAsState(fraction, tween(if (Motion.still) 0 else 180), label = "ring")
  Chip(w.t("Data: what's left, and the sites that spend it"), start = if (words) 10.dp else 7.dp, end = if (words) 10.dp else 7.dp,
    active = nav.sheet == SheetId.DATA, onClick = { nav.toggle(SheetId.DATA) },
  ) {
    if (unlimited) Ico(R.drawable.ic_unlimited, size = 20.dp, tint = p.a2)
    else Box(contentAlignment = Alignment.Center) {
      Canvas(Modifier.size(if (phone) 30.dp else 32.dp)) {
        val k = size.width / 36f
        val sw = 3.4f * k
        val rad = 15f * k
        drawCircle(p.line2, rad, style = Stroke(sw))
        if (shown > 0.001f) {
          val color = if (p.unentitled) p.rose else p.violet
          drawArc(color, -90f, 360f * shown, false, Offset(center.x - rad, center.y - rad), Size(2 * rad, 2 * rad), style = Stroke(sw, cap = StrokeCap.Round))
        }
      }
      // standing alone, without its words: the percent left, rounded down as the Bridge's and Relay's; ∞ unlimited; — not known
      if (!words) {
        val part = fraction.coerceIn(0f, 1f)
        val pct = kotlin.math.floor(part * 100).toInt()
        val said = when {
          r == null && u == null -> AnnotatedString("—")
          else -> buildAnnotatedString {
            append(if (part > 0f && pct == 0) "<1" else pct.toString())
            withStyle(SpanStyle(fontSize = 6.5.sp, fontWeight = FontWeight(700))) { append("%") }
          }
        }
        CssText(
          said,
          Modifier.semantics { hideFromAccessibility() },
          style = baseText().css(9f, 800, p.ink, lineHeight = 1f, spacing = -0.04f).merge(TextStyle(fontFeatureSettings = "tnum")),
          maxLines = 1, softWrap = false,
        )
      }
    }
    if (words) {
      Column {
        if (!phone && !unlimited) Key(if (r != null) w.t("Relay") else w.t("Data"), color = p.ink3, size = 10f, lineHeight = 1.15f, spacing = 0.14f)
        CssText(
          if (r != null) w.t("{} sent", nf.format(r.relayed)) else if (u == null) "—" else if (u.unlimited) w.t("Unlimited data") else w.t("{} left", u.left),
          style = baseText().css(13f, 650, lineHeight = 1.15f).merge(TextStyle(fontFeatureSettings = "tnum")),
          maxLines = 1,
        )
      }
    }
  }
}

/** An account's picture (Mozilla's profile), else its email's first letter, on the fox's colors. */
@Composable
fun Avatar(email: String?, size: Dp = 28.dp, radius: Dp = 10.dp) {
  val p = LocalPalette.current
  val pictures by Client.avatars.collectAsState()
  val picture = email?.lowercase()?.let { pictures[it] }
  val shape = RoundedCornerShape(radius)
  Box(
    Modifier.size(size).clip(shape).background(p.violet.copy(alpha = 0.14f)),
    contentAlignment = Alignment.Center,
  ) {
    if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else CssText((email?.firstOrNull() ?: '?').uppercase(), style = baseText().css(13f * size.value / 28f, 700, p.violet, lineHeight = 1f))
  }
}

@Composable
private fun AccountChip(s: State, phone: Boolean, nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  // a TV's has the account's name, unless the Update button needs its room
  val name = !phone && s.update == null
  // signed out (controller.js #guest), it brings the sign-in screen up, as its "?" asks (app.js "account")
  val guest = s.guest != null
  Chip(
    w.t("Account"), start = 8.dp, end = if (name) 12.dp else 8.dp,
    active = nav.sheet == SheetId.ACCOUNT,
    onClick = { nav.toggle(SheetId.ACCOUNT) },
  ) {
    Avatar(s.email)
    if (name) Line(s.email ?: if (guest) w.t("Sign in") else w.t("Mozilla account"), baseText().css(13f, 600, p.ink2), Modifier.widthIn(max = 150.dp))
  }
}

/** The title bar's Update button (style.css .pill.update): it fills as the update downloads. */
@Composable
private fun UpdatePill(up: Update, phone: Boolean, nav: Nav, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val clock = LocalClock.current
  val shape = RoundedCornerShape(if (phone) 13.dp else 14.dp)
  // pressed, the core not yet heard from (app.js updateAsked): it answers the press at once
  val asked = nav.updateAsked && up.phase == null
  val busy = up.phase != null || asked
  val down = up.phase == "downloading" || asked
  // its ways tried, Firefox VPN turning on for it, and while it installs: the wave runs through it (style.css .pill.update.wait)
  val waits = (up.phase == "downloading" && up.waiting) || up.phase == "installing" || asked
  val text = if (asked) w.t("Starting download…") else updateWords(up, w, w.t("Update to {}", up.version))
  val rtl = LocalType.current.rtl
  val spin = rememberSpinClock(on = busy)
  val waveShown by animateFloatAsState(if (waits) 1f else 0f, tween(500), label = "wave")
  val turned by animateFloatAsState(if (busy) 180f else 0f, tween(450, easing = Out), label = "turn")
  Row(
    modifier.height(if (phone) 38.dp else 40.dp).then(if (phone) Modifier.width(38.dp) else Modifier)
      .tap(13.dp, label = text) { nav.update(up) }
      .dropShadow(shape) {
        // its glow, pulsing softly (not while it works: style.css glowPulse)
        val t = clock.value
        val f = if (up.phase == null && t > 0.9f) cycle(t, 1.3f, delay = 0.9f, alternate = true) { EaseInOut.transform(it) } else 0f
        radius = (26 + 8 * f).dp.toPx()
        spread = (-8 + 4 * f).dp.toPx()
        offset = Offset(0f, 8.dp.toPx())
        color = p.fox2
      }
      .clip(shape)
      .background(linear(135f, p.fox, p.fox2), shape)
      .then(
        if (up.phase != null) Modifier.drawBehind {
          val fill = size.width * ((up.progress ?: 0) / 100f)
          drawRect(Color.White.copy(alpha = 0.3f), Offset(if (rtl) size.width - fill else 0f, 0f), Size(fill, size.height))
        } else Modifier,
      )
      .then(if (waveShown > 0f) Modifier.drawBehind { wave(spin.value, waveShown) } else Modifier)
      .insetShadow(shape, 1.dp, 0.dp, 0.dp, Color.White.copy(alpha = 0.3f))
      .padding(horizontal = if (phone) 0.dp else 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
  ) {
    // turned over once pressed; dropping on and on while it downloads (style.css @keyframes drop), not with Reduce Motion
    Ico(
      R.drawable.ic_up,
      Modifier.graphicsLayer {
        rotationZ = turned
        if (down && !Motion.still) {
          // each step eased on its own, as CSS eases between keyframes
          val f = cycle(spin.value, 1.4f, delay = 0.4f)
          val ease = { x: Float -> DROP.transform(x) }
          val (y, a) = when {
            f < 0.18f -> 0f to 1f
            f < 0.52f -> ease((f - 0.18f) / 0.34f).let { 8f * it to 1f - it }
            f < 0.53f -> -8f to 0f
            f < 0.86f -> ease((f - 0.53f) / 0.33f).let { -8f * (1f - it) to it }
            else -> 0f to 1f
          }
          translationY = y.dp.toPx()
          alpha = a
        }
      },
      tint = Color.White,
    )
    if (!phone) CssText(text, style = baseText().css(12.5f, 700, Color.White, lineHeight = 1.2f).merge(TextStyle(fontFeatureSettings = "tnum")), maxLines = 1)
  }
}

/** The Update button's arrow's drop, each step's easing (style.css .pill.update.down .i). */
private val DROP = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

/** What the Update button does now (app.js "update"'s words): downloading, installing, failed; else `get`. */
private fun updateWords(up: Update, w: Words, get: String): String = when {
  up.phase == "downloading" -> if (up.waiting && (up.progress ?: 0) == 0) w.t("Starting download…") else w.t("Downloading {}%", up.progress ?: 0)
  up.phase == "installing" -> w.t("Installing…")
  up.error != null && up.file != null -> w.t("Install update")
  up.error != null -> w.t("Update failed · retry")
  up.ready -> w.t("Install update")
  else -> get
}

// ── The Update button's popover ─────────────────────────────────────────────────────────────

/** The version whose popover was closed (Foxhole's preferences): a newer one's shows again. */
private const val TIP_CLOSED = "updateTipClosed"

/** The popover's ground, the arrow's too: solid, so where they meet doesn't show. */

/** Its corners' radius: the arrow keeps clear of them (Radix's arrowPadding). */
private val TIP_RADIUS = 16.dp

/** Its arrow (style.css .popover-arrow): wide and high, and how far below the button its tip is (Radix's sideOffset). */
private val ARROW_W = 20.dp
private val ARROW_H = 9.dp
private val TIP_GAP = 6.dp

/**
 * While there's an update, a popover under a phone's Update button says so, the button being only an arrow there (a
 * TV's and a tablet's have its words, and no popover, as a wide window's: app.js renderUpdateTip), as Radix's Popover lays one out: below
 * it, centered on it, kept 12 dp inside the screen, its arrow on the button's middle wherever the box had to go. A tap
 * on it does what the button does; its × hides it till a newer version. It comes a moment after the home screen, and
 * steps aside while something's over it or a toast is up.
 */
@Composable
private fun UpdateTip(s: State, nav: Nav, pill: Rect?, toasting: Boolean, aside: Boolean) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("foxhole", Context.MODE_PRIVATE) }
  var closed by remember { mutableStateOf(prefs.getString(TIP_CLOSED, null)) }
  var settled by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(1200) // the hero's risen in
    settled = true
  }
  val now = s.update
  // aside: the brand's popover is open (the two would meet)
  val on = settled && now != null && pill != null && now.version != closed && s.signedIn && nav.top == null && !toasting && !aside
  val k = popIn(on)
  // what it says as it goes (the update gone, it fades out with the last one)
  val last = remember { arrayOfNulls<Update>(1) }
  if (now != null) last[0] = now
  val up = last[0] ?: return
  val title = w.t("Mardas Cloak {} is out", up.version)
  val action = updateWords(up, w, w.t("Update now"))
  Popover(
    pill, on, k,
    Modifier.tap(TIP_RADIUS, enabled = on, label = "$title. $action") { nav.update(up) }
      .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
  ) {
    val badge = RoundedCornerShape(11.dp)
    Box(
      Modifier.size(34.dp).boxShadow(badge, 6.dp, 16.dp, (-6).dp, p.fox2).background(linear(135f, p.fox, p.fox2), badge)
        .insetShadow(badge, 1.dp, 0.dp, 0.dp, Color.White.copy(alpha = 0.3f)),
      contentAlignment = Alignment.Center,
    ) { Ico(R.drawable.ic_up, size = 17.dp, tint = Color.White) }
    Column(Modifier.weight(1f, fill = false)) {
      CssText(title, style = baseText().css(13.5f, 700, p.ink, lineHeight = 1.3f))
      CssText(action, style = baseText().css(12.5f, 650, Color(0xFFFFB27A), lineHeight = 1.3f).merge(TextStyle(fontFeatureSettings = "tnum")), maxLines = 1)
    }
    Box(
      Modifier.size(36.dp).tap(12.dp, enabled = on, label = w.t("Close")) {
        closed = up.version
        prefs.edit().putString(TIP_CLOSED, up.version).apply()
      },
      contentAlignment = Alignment.Center,
    ) { Ico(R.drawable.ic_close, size = 15.dp, tint = p.ink3) }
  }
}

// ── The brand's popover ──────────────────────────────────────────────────────────────────────

/**
 * A phone's bar has no version (a TV's neither; a wide window's has it by the wordmark, a narrow one's not: app.js
 * renderVerTip): a tap on the brand (the logo or the wordmark) opens a popover under it that says it, laid out as the
 * Update button's. A tap on the brand again, or anywhere but the popover (Home), or Back closes it, as Radix's Popover;
 * so does a sheet, a dialog or the sign-in screen coming up. `box` is told where it is.
 */
@Composable
private fun VersionTip(s: State, nav: Nav, brand: Rect?, open: MutableState<Boolean>, box: MutableState<Rect?>) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val covered = nav.top != null
  LaunchedEffect(covered, brand == null) { if (covered || brand == null) open.value = false }
  val on = open.value && brand != null && !covered
  if (on) BackHandler { open.value = false } // composed as it opens: before the app's own Back
  val k = popIn(on)
  Popover(
    brand, on, k,
    Modifier.onGloballyPositioned { box.value = it.boundsInRoot() }
      // a tap on it stays on it: it's what's touched, not the card under it
      .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }
      .padding(horizontal = 14.dp, vertical = 9.dp),
  ) {
    Column {
      CssText(w.t("Mardas Cloak"), style = baseText().css(13.5f, 700, p.ink, lineHeight = 1.3f))
      CssText(w.t("Version {}", s.version), style = baseText().css(12.5f, 650, p.ink2, lineHeight = 1.3f).merge(TextStyle(fontFeatureSettings = "tnum")), maxLines = 1)
    }
  }
}

// ── Popovers ─────────────────────────────────────────────────────────────────────────────────

/** How far in a popover is, 0 to 1: Radix's slideUpAndFade, 400 ms on (0.16, 1, 0.3, 1), from the arrow; out quicker (with Reduce Motion, a fade in place). */
@Composable
private fun popIn(on: Boolean): Float = keptFloatAsState(if (on) 1f else 0f, tween(if (on) 400 else 150, easing = Out)).value

/**
 * A popover under `anchor` (in the window), as Radix's Popover lays one out (style.css .popover, app.js placeTip):
 * below it, centered on it, kept 12 dp inside the screen, its arrow on the anchor's middle wherever the box had to go.
 * `k`: how far in it is (popIn). `inner`: the box's own (a tap on it, its padding); `content`: what's in it, in a row.
 */
@Composable
private fun Popover(anchor: Rect?, on: Boolean, k: Float, inner: Modifier, content: @Composable RowScope.() -> Unit) {
  if (anchor == null || (k <= 0.001f && !on)) return
  val p = LocalPalette.current
  var origin by remember { mutableStateOf(Offset.Zero) }
  Layout(
    content = {
      val shape = RoundedCornerShape(TIP_RADIUS)
      Row(
        Modifier.boxShadow(shape, 18.dp, 40.dp, (-18).dp, Color.Black.copy(alpha = 0.9f))
          .boxShadow(shape, 0.dp, 30.dp, (-14).dp, p.fox2.copy(alpha = 0.7f))
          .background(p.surface, shape)
          .insetShadow(shape, 0.dp, 0.dp, 1.dp, p.line2)
          .then(inner),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
      )
      val edge = p.line2
      Canvas(Modifier.size(ARROW_W, ARROW_H)) { tipArrow(edge, p.surface) }
    },
    modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() },
  ) { ms, c ->
    val pad = 12.dp.roundToPx() // Radix's collisionPadding
    val box = ms[0].measure(Constraints(maxWidth = minOf(c.maxWidth - 2 * pad, 320.dp.roundToPx())))
    val arrow = ms[1].measure(Constraints())
    val r = anchor.translate(-origin)
    // under the anchor, centered on it, shifted to stay on screen
    val mid = r.center.x
    val x = (mid - box.width / 2f).roundToInt().coerceIn(pad, maxOf(pad, c.maxWidth - pad - box.width))
    val y = (r.bottom + TIP_GAP.toPx() + ARROW_H.toPx()).roundToInt()
    // the arrow on the anchor's middle, clear of the corners; its base over the box's top edge
    val inset = TIP_RADIUS.roundToPx()
    val ax = (mid - arrow.width / 2f).roundToInt().coerceIn(x + inset, maxOf(x + inset, x + box.width - inset - arrow.width))
    val ay = y - arrow.height + 1.dp.roundToPx()
    val from = TransformOrigin((ax + arrow.width / 2f - x) / box.width, 0f)
    layout(c.maxWidth, c.maxHeight) {
      // place, not placeRelative: x is the window's, in Persian too
      box.placeWithLayer(x, y) {
        val f = k.coerceIn(0f, 1f)
        alpha = f
        scaleX = 0.96f + 0.04f * moved(f)
        scaleY = scaleX
        translationY = (1f - moved(f)) * 4.dp.toPx()
        transformOrigin = from
      }
      arrow.placeWithLayer(ax, ay) {
        val f = k.coerceIn(0f, 1f)
        alpha = f
        scaleX = 0.96f + 0.04f * moved(f)
        scaleY = scaleX
        translationY = (1f - moved(f)) * 4.dp.toPx()
        transformOrigin = TransformOrigin(0.5f, 1f)
      }
    }
  }
}

/** The popover's edge (style.css .popover's border): the fox's color, faint. */

/**
 * The popover's arrow (style.css .popover-arrow, the same path): a triangle up to a rounded tip, its sides curving into the
 * box's top edge. Its bottom lies over that edge, which it hides there; its sides carry the edge on.
 */
private fun DrawScope.tipArrow(edge: Color, surface: Color) {
  val u = size.width / 20f // the path's units: 20 by 9
  val side = Path().apply {
    moveTo(0f, 8.5f * u)
    quadraticTo(2f * u, 8.5f * u, 3.17f * u, 7.41f * u)
    lineTo(7.81f * u, 3.05f * u)
    quadraticTo(10f * u, 1f * u, 12.19f * u, 3.05f * u)
    lineTo(16.83f * u, 7.41f * u)
    quadraticTo(18f * u, 8.5f * u, 20f * u, 8.5f * u)
  }
  // down past the edge's last, partly lit pixel (the canvas doesn't clip it)
  val fill = Path().apply {
    addPath(side)
    lineTo(20f * u, 10.5f * u)
    lineTo(0f, 10.5f * u)
    close()
  }
  drawPath(fill, surface)
  drawPath(side, edge, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun Cable(connected: Boolean, height: Dp) {
  val travel by animateFloatAsState(
    if (connected) 1f else 0f, tween(if (Motion.still) 0 else 320), label = "cable"
  )
  // Both layers occupy the same 240 × 140 viewport. Keep physical left/right in RTL.
  Box(Modifier.size(height * (240f / 140f), height)) {
    Image(
      painterResource(if (connected) R.drawable.cable_plug_on else R.drawable.cable_plug_off),
      null, Modifier.fillMaxSize().graphicsLayer { translationX = size.width * (23f / 240f) * travel },
    )
    Image(
      painterResource(if (connected) R.drawable.cable_socket_on else R.drawable.cable_socket_off),
      null, Modifier.fillMaxSize().graphicsLayer { translationX = -size.width * (23f / 240f) * travel },
    )
  }
}

@Composable
private fun Hero(s: State, nav: Nav, orbFocus: FocusRequester, toasting: MutableState<Boolean>? = null) {
  val screen = LocalScreen.current
  val m = remember(screen) { HomeSize(screen) }
  val phase = s.phase
  val target = s.connecting ?: s.global ?: s.active ?: s.paused?.code ?: s.selected
  val country = s.country(target)
  val (title, sub, label) = heroWords(s, phase, country, screen.tv)
  val busy = phase == Phase.BUSY || s.restoring
  val awake = !busy && s.lost == null && !s.profiles.stopped && (phase == Phase.ON || phase == Phase.GLOBAL)

  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    Column(
      Modifier.widthIn(max = 622.dp).fillMaxWidth().padding(horizontal = 4.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Toast(s, nav, toasting, orbFocus)
      Spacer(Modifier.height(if (screen.short) 8.dp else 16.dp))
      if (target?.startsWith("cfg-") == true) Cable(awake, m.face)
      else Image(
        painterResource(if (awake) R.drawable.connection_awake else R.drawable.connection_asleep),
        null, Modifier.size(m.face),
      )
      Spacer(Modifier.height(12.dp))
      Status(title, sub, active = awake, busy = busy, warning = s.lost != null || s.profiles.stopped, config = target?.startsWith("cfg-") == true)
      if (awake && !s.ipChecking && !s.relayOn && s.ip != null) {
        val p = LocalPalette.current
        val w = LocalWords.current
        val ip = "\u2066${s.ip}\u2069"
        CssText(w.t("Exit IP {}", ip), Modifier.padding(top = 5.dp), style = baseText().css(12f, color = p.ink3).copy(textAlign = TextAlign.Center))
      }
      Spacer(Modifier.height(20.dp))
      Btn(
        label, Modifier.widthIn(max = 344.dp).fillMaxWidth().focusRequester(orbFocus),
        icon = if (busy) (if (s.cancellable && !s.restoring) R.drawable.ic_close else null) else R.drawable.ic_power,
        primary = !awake && !busy, height = 48.dp, size = 14f, wrap = true,
        enabled = !s.restoring && (phase != Phase.BUSY || s.cancellable) && (s.signedIn || s.guest != null),
      ) { Client.fire("power") }
      Cards(s, country, nav, m)
    }
  }
}

/** What the orb and the lines under it say (app.js renderHero): a title, a line with the location, the orb's label. */
@Composable
private fun heroWords(s: State, ph: Phase, c: Country?, tv: Boolean): Triple<String, String, String> {
  val w = LocalWords.current
  val where = where(c)
  // "Fox Knocks Hub" has no country: where it comes out, once that's known (its row's exit), "for now!" while it's
  // what's connected, else where it came out last time (app.js renderHero)
  val exit = if (c?.code == HUB) c.exit else null
  val whereOn = if (exit?.now == true) w.t("{}: {}, for now!", where, exitPlace(exit, w)) else where
  val whereOff = if (exit != null && !exit.now) w.t("{} · last time {}", where, exitPlace(exit, w)) else where
  val device = if (tv) w.t("TV") else w.t("phone")
  val tap = if (tv) w.t("Press OK") else w.t("Tap")
  return when {
    s.restoring -> Triple(w.t("Restoring…"), w.t("Putting your routes and DNS back"), w.t("Wait"))
    ph == Phase.BUSY -> Triple(if (s.connecting != null) w.t("Connecting…") else w.t("Working…"), s.message?.text ?: "", if (s.cancellable) w.t("Cancel") else w.t("Wait"))
    s.profiles.stopped -> Triple(w.profile("stopped"), w.profile("retry"), w.t("Disconnect"))
    s.lost != null -> {
      val cut = s.lost == "cut"
      Triple(
        if (cut) w.t("International internet looks cut off") else w.t("You're offline"),
        if (s.relayOn) (if (cut) w.t("Mardas Cloak reconnects through your relay by itself once it's back") else w.t("Mardas Cloak reconnects through your relay by itself once you're back online"))
        else if (cut) w.t("Mardas Cloak reconnects to {} by itself once it's back", where) else w.t("Mardas Cloak reconnects to {} by itself once you're back online", where),
        w.t("Disconnect"),
      )
    }
    ph == Phase.GLOBAL && s.relayOn -> Triple(w.t("Relay, system-wide"), w.t("The web through your relay · the rest direct"), w.t("Disconnect"))
    ph == Phase.ON && s.relayOn -> Triple(
      w.t("Relay on"),
      w.t("Through your Google script · apps set to use the proxy"),
      w.t("Disconnect"),
    )
    ph == Phase.GLOBAL && (s.splitSummary != null || s.split.push) -> Triple(
      w.t("Connected"),
      listOfNotNull(whereOn, s.splitSummary, w.t("Notifications around the VPN").takeIf { s.split.push }).joinToString(" · "),
      w.t("Disconnect"),
    )
    ph == Phase.GLOBAL -> Triple(w.t("Fully protected"), w.t("{} · all of this {}'s traffic", whereOn, device), w.t("Disconnect"))
    ph == Phase.ON -> Triple(w.t("Connected"), w.t("{} · apps set to use the proxy", whereOn), w.t("Disconnect"))
    s.paused != null -> Triple(w.t("Paused"), w.t("{} to resume · {}", tap, whereOff), w.t("Resume"))
    s.entitled == false -> Triple(w.t("VPN not turned on"), w.t("Turn it on in Firefox, for this account"), w.t("Connect"))
    // the one picked is blocked here: said before it's tried (the list says so too), "Fastest here" never is
    c?.here?.blocked == true && c.code != s.active && c.code != FASTEST -> Triple(w.t("Not connected"), w.t("{} is blocked on this network", where), w.t("Connect"))
    // signed out, none of its own picked: Relay, or the sign-in Connect brings up for Firefox VPN's
    c == null && s.guest != null -> Triple(
      w.t("Not connected"),
      if (s.country(RELAY) != null) w.t("Pick Fox Knocks Hub or Relay, or sign in for Firefox VPN's locations")
      else if (s.country(HUB) != null) w.t("Pick Fox Knocks Hub, or sign in for Firefox VPN's locations")
      else w.t("Sign in to a Mozilla account to connect"),
      w.t("Connect"),
    )
    else -> Triple(w.t("Not connected"), if (c != null) w.t("{} to connect · {}", tap, whereOff) else w.t("Pick a location to connect"), w.t("Connect"))
  }
}

@Composable
private fun Status(title: String, sub: String, active: Boolean, busy: Boolean, warning: Boolean, config: Boolean) {
  val p = LocalPalette.current
  val color = when {
    active -> if (config) p.cloak else p.mint
    busy || warning -> p.amber
    else -> p.ink4
  }
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
      val spin = if (busy) rememberSpinClock() else null
      Canvas(Modifier.size(if (busy) 14.dp else 7.dp)) {
        if (busy) drawArc(color, ((spin?.value ?: 0f) * 280f) % 360f - 90f, 265f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        else drawCircle(color)
      }
      CssText(
        title, style = baseText().css(26f, 700, p.ink, lineHeight = 1.18f).copy(textAlign = TextAlign.Center),
      )
    }
    if (sub.isNotBlank()) FlagText(sub, baseText().css(14f, 400, p.ink2), Modifier.padding(top = 6.dp), maxLines = 4, align = TextAlign.Center)
  }
}


/** The Shield's lists, by id: their icon and name (app.js LISTS_SHOWN). */
@Composable
fun listsShown(): Map<String, Pair<Int, String>> {
  val w = LocalWords.current
  return mapOf(
    "malware" to (R.drawable.ic_bug to w.t("Malware")),
    "ads" to (R.drawable.ic_eye to w.t("Ads and trackers")),
    "social" to (R.drawable.ic_share to w.t("Social networks")),
    "porn" to (R.drawable.ic_eggplant to w.t("Porn")),
    "gambling" to (R.drawable.ic_dice to w.t("Gambling")),
    "clickbait" to (R.drawable.ic_hook to w.t("Clickbait and fake news")),
    "vpns" to (R.drawable.ic_lock to w.t("Other VPNs and proxies")),
    "crypto" to (R.drawable.ic_coin to w.t("Crypto miners")),
  )
}

/** The cards (app.js renderCards; a phone's: Location, Shield, Split tunneling, Proxy; no Network card). */
@Composable
private fun Cards(s: State, c: Country?, nav: Nav, m: HomeSize) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val v = baseText().css(15f, 680).merge(TextStyle(fontFeatureSettings = "tnum"))
  val small = baseText().css(12f, 400, p.ink3)
  val lists = s.shield.lists.filter { it.on }
  val names = listsShown()
  val forWhat = if (s.splitSummary != null || s.split.push) w.t("Tap to change") else w.t("for the whole system")
  val location: @Composable (Modifier) -> Unit = { mod ->
    Box(mod) {
      rememberMinute() // "Fastest here"'s line says how long ago it was heard
      // connected or connecting through "Fastest here" (its pick is the one shown): the card says so, as the Locations do
      val fast = s.country(FASTEST)
      val l = if (s.selected == FASTEST && fast != null && c != null && c.code == fast.to) fast else c
      Card(
        { if (l?.code?.startsWith("cfg-") == true) CardIcon(R.drawable.ic_plug) else if (l != null) Flag(l.code, 28.dp) else CardIcon(R.drawable.ic_globe) },
        if (l?.code?.startsWith("cfg-") == true) w.profile("mine") else w.t("Location"),
        { Line(l?.name ?: w.t("Pick a location"), v, maxLines = 2) },
        // the one picked is blocked here (ServerCheck), said before it's tried: not once it's connected. "Fastest here":
        // where it goes now (Locations.kt fastestLine)
        {
          // only through the user's bridge ("Fastest here": where it goes now), its tag after it, as its row has
          val via = if (l?.code == FASTEST) s.country(l.to) else l
          val bridged = via?.here?.ok == true && via.here.bridge
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false)) {
              when {
                l?.code == FASTEST -> FlagText(fastestLine(l, s, w), small)
                l?.here?.blocked == true && l.code != s.active -> Line(w.t("Blocked on this network"), small.copy(color = p.rose))
                l?.code == HUB && l.exit != null -> FlagText(hubLine(l.exit, w), small) // where it comes out, as its row has it
                else -> Line(w.t("Tap to change"), small)
              }
            }
            if (bridged) BridgeTag(12f, hub = via?.here?.hub == true, guest = s.guest != null)
          }
        },
        Modifier.fillMaxSize(), onClick = { nav.open(SheetId.LOCATIONS) }, end = { Chevron() },
      )
    }
  }
  val shield: @Composable (Modifier) -> Unit = { mod ->
    Box(mod) {
      val named = if (lists.size <= 2) lists.joinToString(if (w.lang == "fa") "، " else ", ") { names[it.id]?.second ?: it.id } else w.t("{} lists", lists.size)
      Card(
        { CardIcon(R.drawable.ic_shield) },
        w.t("Shield"),
        { Line(if (lists.isNotEmpty()) named else w.t("Off"), if (lists.isNotEmpty()) v else v.merge(TextStyle(color = p.ink3)), maxLines = 2) },
        {
          // how many sites it's stopped since Foxhole started (app.js renderCards), in "for the whole system"'s place:
          // a phone's always is, and the card's half a phone wide
          val stopped = if (s.shield.blocked > 0) w.t("{} sites blocked", "%,d".format(java.util.Locale.US, s.shield.blocked)) else forWhat
          Line(if (lists.isNotEmpty()) stopped else w.t("Block ads, trackers and malware"), small)
        },
        Modifier.fillMaxSize(), onClick = { nav.open(SheetId.SHIELD) }, end = { Chevron() },
      )
    }
  }
  val split: @Composable (Modifier) -> Unit = { mod ->
    Box(mod) {
      val sum = s.splitSummary
      Card(
        { CardIcon(R.drawable.ic_split) },
        w.t("Split tunneling"),
        { Line(sum ?: if (s.split.push) w.t("Notifications around the VPN") else w.t("Off"), if (sum != null || s.split.push) v else v.merge(TextStyle(color = p.ink3)), maxLines = 2) },
        { Line(if (sum != null || s.split.push) forWhat else w.t("everything through the {}", if (s.relayOn) w.t("relay") else "VPN"), small) },
        Modifier.fillMaxSize(), onClick = { nav.open(SheetId.SPLIT) }, end = { Chevron() },
      )
    }
  }
  val proxy: @Composable (Modifier) -> Unit = { mod ->
    val px = s.proxy
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
      if (copied) {
        delay(1400)
        copied = false
      }
    }
    Card(
      { CardIcon(R.drawable.ic_plug) },
      w.t("Proxy"),
      {
        // an address reads left to right in Persian too
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Line(px?.addr ?: "—", if (px != null) v else v.merge(TextStyle(color = p.ink3)), Modifier.fillMaxWidth(), align = if (LocalType.current.rtl) TextAlign.Right else TextAlign.Left)
        }
      },
      { Line(if (px != null) w.t("SOCKS5 + HTTP{}", if (px.shared) w.t(" · shared") else "") else w.t("SOCKS5 + HTTP, once connected"), small) },
      mod,
      end = {
        if (px != null) Mini(R.drawable.ic_copy, w.t("Copy the address"), done = copied) {
          Client.fire("copy", px.addr)
          copied = true
        }
      },
    )
  }
  val inner = Modifier.fillMaxWidth()
  Column(Modifier.fillMaxWidth().padding(top = m.cardsTop), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    androidx.compose.runtime.CompositionLocalProvider(LocalCardPad provides m.cardPad) {
      if (m.twoColumns) {
        location(inner)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          shield(Modifier.weight(1f).fillMaxHeight())
          split(Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          proxy(Modifier.weight(1f).fillMaxHeight())
          Spacer(Modifier.weight(1f))
        }
      } else {
        location(inner)
        shield(inner)
        split(inner)
        proxy(inner)
      }
    }
  }
}

/** Inline notices leave navigation, server choices and connection controls unobstructed. */
@Composable
private fun Toast(s: State, nav: Nav, toasting: MutableState<Boolean>?, orbFocus: FocusRequester) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val msg = s.message?.takeUnless { it.statusOnly || s.phase == Phase.BUSY }
  var dismissed by remember(msg?.id) { mutableStateOf(false) }
  val visible = msg != null && !dismissed
  LaunchedEffect(visible) { toasting?.value = visible }
  LaunchedEffect(msg?.id) {
    if (msg != null && msg.act == null && msg.tone in setOf("ok", "info")) {
      delay(6000)
      dismissed = true
    }
  }
  if (msg == null || !visible) return
  val tone = when (msg.tone) {
    "ok" -> p.mint
    "warn" -> p.amber
    "error" -> p.rose
    else -> p.sky
  }
  val icon = when (msg.tone) {
    "ok" -> R.drawable.ic_check
    "warn", "error" -> R.drawable.ic_alert
    else -> R.drawable.ic_info
  }
  val shape = RoundedCornerShape(8.dp)
  val action = actLabel(msg.act, s, w)
  val tv = LocalScreen.current.tv
  Column(
    Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line2, shape)
      .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Ico(icon, size = 18.dp, tint = tone)
      CssText(w.tr(msg.text) ?: msg.text, Modifier.weight(1f).padding(vertical = 8.dp), style = baseText().css(13f, 500, p.ink))
      IconBtn(R.drawable.ic_close, w.t("Close")) { dismissed = true }
    }
    if (action != null) {
      if (msg.act?.kind == "relay" || msg.act?.kind == "setupRelay") Tier(w.t("Emergency use only"), TierKind.SOS)
      Btn(action, Modifier.padding(bottom = 5.dp), primary = true, wrap = true) {
        dismissed = true
        doAct(msg.act, nav)
        if (tv) runCatching { orbFocus.requestFocus() }
      }
    } else if (msg.line != null && msg.tone in setOf("warn", "error")) {
      Btn(w.t("Logs"), Modifier.padding(bottom = 5.dp), icon = R.drawable.ic_terminal) {
        dismissed = true
        nav.open(SheetId.LOGS, msg.line)
      }
    }
  }
}

/** A message's button (controller.js #message's act), in words; null for none (app.js actLabel). */
private fun actLabel(a: Act?, s: State, w: Words): String? = when (a?.kind) {
  "relay" -> w.t("Use Relay")
  "setupRelay" -> w.t("Set up Relay")
  "setupBridge" -> w.t("Set up a bridge")
  "connect" -> s.country(a.code)?.let { if (s.active != null) w.t("Switch to {}", it.name) else w.t("Connect to {}", it.name) }
  else -> null
}

/**
 * Does what a message's button offers (app.js doAct): connects there, or to the relay, or opens the relay's setup, or
 * the bridge's (Firefox VPN blocked here, or Fox Knocks Hub signed out).
 */
private fun doAct(a: Act?, nav: Nav) {
  when (a?.kind) {
    "setupRelay" -> nav.show(DialogId.RELAY_INTRO)
    "setupBridge" -> goSetUp(nav, "bridge")
    "relay" -> Client.fire("connect", RELAY)
    "connect" -> a.code?.let { Client.fire("connect", it) }
  }
}
