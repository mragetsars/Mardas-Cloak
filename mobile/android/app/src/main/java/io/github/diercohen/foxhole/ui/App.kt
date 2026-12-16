package io.github.diercohen.foxhole.ui

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsEndWidth
import androidx.compose.foundation.layout.windowInsetsStartWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.diercohen.foxhole.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The screens' frame: the backdrop, the home screen, a sheet over it (one at a time, as the window's), and Back.

/** The status bar's glass, the title bar's and the navigation buttons' (style.css body.android::before, ::after). */
val BAR = Color(0xF507060C)

/** The screen's measures and kind, for style.css's layouts. */
@Stable
data class Screen(val w: Dp, val h: Dp, val tv: Boolean) {
  /**
   * A phone's layout (style.css's @media (max-width: 760px), (max-height: 600px) and (pointer: coarse)): one column
   * that scrolls, with full-width panels below the toolbar. Wider layouts use a panel on the end edge.
   */
  val phone: Boolean get() = w <= 760.dp || (h <= 600.dp && !tv)

  /** A short screen's measures (style.css's @media (max-height: 730px)). */
  val short: Boolean get() = h <= 730.dp

  val toolbarHeight: Dp get() = if (phone) 52.dp else 56.dp
}

val LocalScreen = staticCompositionLocalOf { Screen(412.dp, 915.dp, false) }

/** The sheets (index.html's .sheet, and the Locations, a phone's sheet). */
enum class SheetId { LOCATIONS, SPLIT, SHIELD, SETTINGS, ACCOUNT, DATA, LOGS, NEWS }

/** The full-screen layers over the home screen that aren't a sheet nor a dialog. */
enum class Layer {
  /** The sign-in screen (index.html #onboard), over the sheets and the dialogs below it. */
  OVERLAY,

  /** Mozilla's sign-in page (SignIn.kt), over everything. */
  PAGE,
}

/**
 * Where the screens are: the sheet open over the home screen, the dialogs over it, the sign-in screen and Mozilla's
 * page; and for a TV's remote, what opened each, to go back to as it goes.
 */
@Stable
class Nav(val tv: Boolean = false) {
  /** The sheet open; null: the home screen. */
  var sheet by mutableStateOf<SheetId?>(null)
    private set

  /** The dialogs open, the last opened on top (Back closes it first). */
  val dialogs = mutableStateListOf<DialogId>()

  /** The sign-in screen is up (the state says: signed out, or the token's being got). */
  var overlay by mutableStateOf(false)
    private set

  /** Mozilla's sign-in page is open. */
  var page by mutableStateOf(false)
    private set

  /** A step back in Mozilla's page, if it has one to go back to. */
  var pageBack: () -> Boolean = { false }

  /**
   * The Logs opened by a dialog's See logs (app.js showSheet's `from`): over the dialog, which waits under them (the
   * offline one's connect still waiting for the internet), and back to it as they close.
   */
  var logsOver by mutableStateOf(false)
    private set

  /** The Logs over a dialog are drawn there (Sheets' `over`) till they've slid out, then under the dialogs again. */
  var logsOverDrawn by mutableStateOf(false)

  /** A dialog's See logs: the Logs over it. */
  fun seeLogs() {
    open(SheetId.LOGS)
    logsOver = true
    logsOverDrawn = true
  }

  /** The Logs' line to show, highlighted: a toast's, tapped. */
  var line by mutableStateOf<String?>(null)
    private set

  /** What's typed in the Locations' search: it stays as the sheet closes, as the window's field does. */
  var search by mutableStateOf("")

  /** Split tunneling's field and check: they stay as the sheet closes, as the window's do. */
  val split = SplitDraft()

  /** Shield's field, and its custom rules open or not. */
  val shield = ShieldDraft()

  /** Shield's first list's switch: where a TV's remote starts in it. */
  val shieldFirst = FocusRequester()

  /** Shield's Block: where a TV's remote goes once its only rule's removed. */
  val shieldAdd = FocusRequester()

  /** Split tunneling's Add: where a TV's remote starts in it. */
  val splitFirst = FocusRequester()

  /** Settings' fields, as typed, and the account the sign-out's asked about. */
  val settings = SettingsDraft()

  /** Sign in a TV or phone's dialog, as it goes. */
  val send = SendDraft()

  /** The bridge's or Relay's Manage (Ways.kt): whose it is, what's typed in it, each table's word. */
  val ways = WaysDraft()

  /** Their setup step by step (Setup.kt), a phone's: where it is. */
  val setup = SetupDraft()

  /**
   * Opens Sign in a TV or phone (app.js tvSendOpen), or (`mode` "bridge" or "relay") Send your bridge, or your relay; with a QR code's `link`
   * (scanned with the camera app), it sends at once.
   */
  fun sendOpen(link: String?, mode: String = "signin") {
    send.mode = mode
    send.link = link
    send.relayToo = true
    send.code = ""
    send.note = null
    send.sending = false
    send.found = null
    send.empty = 0
    send.scanning = false
    send.gotRelay = false
    send.opened++
    show(DialogId.TVSEND)
  }

  /** What the notice dialog says: a notice's, or the news's. */
  var alert by mutableStateOf<Alert?>(null)

  /** The motion's notice shown (AlertsFromState), till the core's is gone: not again for a state from before its OK. */
  var motionSaid = false

  /** Usage reports' question asked here: not again for a state from before its answer (Alerts.kt). */
  var reportsAsked = false

  /** Something else came up by itself since Foxhole opened: usage reports' question waits for the next time. */
  var cameUp = false

  /** The post of Foxhole's news in its dialog (News.kt): it stays as the dialog goes, to say what it said while it does. */
  var post by mutableStateOf<Post?>(null)

  /** The posts closed here (app.js postsClosed): a state from before the core knew doesn't bring one up again. */
  val postsClosed = mutableStateListOf<String>()

  /** Settings → News: every post for this device, the newest first, as last asked for. */
  var postList by mutableStateOf<List<Post>>(emptyList())

  /** A post in its dialog: by itself as the state brings it, or picked in Settings → News. */
  fun showPost(p: Post) {
    post = p
    show(DialogId.POST)
  }

  /** The low-data warning last shown, for an account and amount (app.js lowShown): once, until it changes. */
  var lowShown = ""

  /** What's searched for in the app picker: what was typed in the sheet, as it opened. */
  var picker by mutableStateOf("")

  /** Counts the Data sheet's Usage monitor changes from its dialog: the sheet asks the core again at each. */
  var counted by mutableIntStateOf(0)

  /** Counts the openings: a sheet's opening work is done again at each. */
  var opened by mutableIntStateOf(0)
    private set

  /**
   * What's on top, which a TV's remote stays in: Mozilla's page, a dialog (the sign-in's own over the sign-in screen,
   * others under it), the sign-in screen, a sheet; null, the home screen.
   */
  val top: Any?
    get() = when {
      page -> Layer.PAGE
      logsOver && sheet == SheetId.LOGS -> SheetId.LOGS // over the dialog that opened them
      dialogs.any { it.high } -> dialogs.last { it.high }
      overlay -> Layer.OVERLAY
      dialogs.isNotEmpty() -> dialogs.last()
      else -> sheet
    }

  // each layer's opener: the layer on top as it opened, and the control pressed in it; as it closes, the remote goes back
  private val openers = HashMap<Any, Pair<Any?, FocusRequester?>>()
  private var back: Pair<Any?, FocusRequester?>? = null

  private fun opening(layer: Any) {
    if (layer !in openers) openers[layer] = top to Pressed.last
  }

  private fun closing(layer: Any) {
    back = openers.remove(layer) ?: return
  }

  /** The control to go back to, if the layer that just closed was opened from `layer` (null: the home screen). */
  fun backTo(layer: Any?): FocusRequester? = back?.takeIf { it.first == layer }?.second.also { back = null }

  /** Opens a sheet (app.js showSheet), and tells the core of the ones it gets ready for. */
  fun open(id: SheetId, line: String? = null) {
    logsOver = false
    logsOverDrawn = false
    sheet?.let { if (it != id) openers[id] = openers.remove(it) ?: (null to null) }
    opening(id)
    this.line = line
    sheet = id
    opened++
    if (Client.state.value?.reports?.on == true) Client.fire("opened", id.name.lowercase()) // counted (reports.ts)
    if (id == SheetId.SETTINGS || id == SheetId.ACCOUNT) Client.fire("openSettings")
    if (id == SheetId.SPLIT) Client.fire("openSplit")
    if (id == SheetId.LOCATIONS) Client.fire("checkServers") // which of them answer here, if not looked at lately
  }

  fun toggle(id: SheetId) {
    if (sheet == id) close() else open(id)
  }

  fun close() {
    sheet?.let(::closing)
    sheet = null
    logsOver = false // drawn over the dialog till they've slid out (logsOverDrawn)
  }

  /** Opens a dialog, on top of the others. */
  fun show(d: DialogId) {
    opening(d)
    dialogs.remove(d)
    dialogs += d
  }

  /** Closes a dialog. */
  fun hide(d: DialogId) {
    if (dialogs.remove(d)) closing(d)
  }

  /** The sign-in screen's up or gone, as the state says. */
  fun overlay(on: Boolean) {
    if (on == overlay) return
    if (on) opening(Layer.OVERLAY) else closing(Layer.OVERLAY)
    overlay = on
  }

  /** Mozilla's page opened or closed. */
  fun page(on: Boolean) {
    if (on == page) return
    if (on) opening(Layer.PAGE) else closing(Layer.PAGE)
    page = on
  }

  /** Back (as the window's foxholeBack and Escape): the page, the top dialog, the sheet; false if nothing was open. */
  fun back(): Boolean {
    when (val t = top) {
      Layer.PAGE -> if (!pageBack()) Client.closeSignIn()
      is DialogId -> t.dismiss(this)
      Layer.OVERLAY -> return dialogs.lastOrNull()?.let { it.dismiss(this); true } ?: (sheet?.let { close(); true } ?: false)
      is SheetId -> close()
      else -> return false
    }
    return true
  }

  /** The title bar's Update button (app.js "update"). */
  fun update(up: Update?) {
    if (up == null) return Client.open("releases")
    if (up.phase != null) return
    if (!up.auto || (!up.ready && up.error == null)) return show(DialogId.NOTES) // what's new first; its button gets it
    if (up.ready) return show(DialogId.UPDATE) // (a phone's last try at Android's installer failed: why, in it)
    startUpdate() // failed before: tries again
  }

  /** Downloads the new version (app.js startUpdate); once it's ready, asks to install it. */
  /** The Update button's download asked for, the core not yet saying it's under way (app.js updateAsked): it answers the press at once. */
  var updateAsked by mutableStateOf(false)

  fun startUpdate() {
    updateAsked = true
    Client.scope.launchCatching {
      try {
        if (Client.act("update") == true) show(DialogId.UPDATE)
      } finally {
        updateAsked = false
      }
    }
  }
}

/** Foxhole's screens: the state, in the language and colors it has. */
@Composable
fun App() {
  val state by Client.state.collectAsState()
  val words by Client.language.collectAsState()
  val palette = phasePalette(state)
  val clock = rememberClock(Motion.still)
  val context = LocalContext.current
  val activity = LocalActivity.current
  // a TV (Android TV): its remote's focus shows, it signs in from another device
  val tv = remember { (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION }
  val nav = remember { Nav(tv) }
  // Reduce Motion (Motion.kt): drawn as the core says; the device told to it once a start
  LaunchedEffect(state?.motion) {
    Motion.follow(state?.motion)
    Motion.tell(state?.motion, context, tv)
  }
  Themed(words, palette) {
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.bg)) {
      val screen = Screen(maxWidth, maxHeight, tv)
      CompositionLocalProvider(LocalClock provides clock, LocalScreen provides screen, LocalTv provides tv) {
        Backdrop(state?.phase ?: Phase.OFF)
        val s = state
        if (s != null) {
          Home(s, nav)
          Sheets(s, nav, over = false)
          Dialogs(s, nav, high = false)
          Onboard(s, nav)
          Dialogs(s, nav, high = true)
          Sheets(s, nav, over = true) // the Logs a dialog's See logs opened: over it
          WaitFor(s, nav, tv)
          SayBlocked(s, nav)
          AskTrust(s, nav)
          AlertsFromState(s, nav)
          Switched(s, nav)
          TvLink(nav)
          BridgeWanted(nav)
          AskNotify(s, nav)
          SetupAgain(nav)
        }
        SignInPage(nav)
        // three-button navigation (Android 9's too): its buttons on the status bar's glass, not over the page; a
        // gesture bar has none, and stays clear
        Box(Modifier.fillMaxSize()) {
          val bars = WindowInsets.tappableElement
          Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(bars).background(BAR))
          Spacer(Modifier.align(Alignment.CenterStart).fillMaxHeight().windowInsetsStartWidth(bars).background(BAR))
          Spacer(Modifier.align(Alignment.CenterEnd).fillMaxHeight().windowInsetsEndWidth(bars).background(BAR))
        }
        SetupFloating(nav) // the window as the setup's small one, over the browser
      }
    }
  }
  // Back: what's on top goes (Mozilla's page steps back first), else the app goes to the back (the VPN stays on), as
  // the window's
  BackHandler {
    // a phone's sign-in screen, nothing over it: closed, Foxhole's screens there (app.js Escape: hideSignIn)
    if (nav.top == Layer.OVERLAY && !tv && state?.auth?.stage != "ready") return@BackHandler Client.fire("hideSignIn")
    if (!nav.back()) activity?.moveTaskToBack(true)
  }
}

/**
 * The notification that keeps Foxhole running while connected, and its Pause: Android 13 and later ask whether it may
 * be shown, on the first connect (once while the app runs, as Android asks only so often).
 */
@Composable
private fun AskNotify(s: State, nav: Nav) {
  if (Build.VERSION.SDK_INT < 33) return
  val context = LocalContext.current
  val asked = remember { longArrayOf(0) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    if (SystemClock.elapsedRealtime() - asked[0] > 700) nav.cameUp = true // on screen, not refused for good before
  }
  val on = s.active != null
  LaunchedEffect(on) {
    if (!on || Client.notifyAsked) return@LaunchedEffect
    Client.notifyAsked = true
    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      asked[0] = SystemClock.elapsedRealtime()
      ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
}

/** Switched to another account (app.js renderSwitched): Settings closes, the toast says so. */
@Composable
private fun Switched(s: State, nav: Nav) {
  val seen = remember { intArrayOf(s.switched) }
  LaunchedEffect(s.switched) {
    if (s.switched != seen[0] && (nav.sheet == SheetId.SETTINGS || nav.sheet == SheetId.ACCOUNT)) nav.close()
    seen[0] = s.switched
  }
}

/** A TV's QR code scanned with the camera app, opening Foxhole with it (foxhole://tv?l=…): Sign in a TV or phone sends it. */
@Composable
private fun TvLink(nav: Nav) {
  val link by Client.tvLink.collectAsState()
  LaunchedEffect(link) {
    val l = link ?: return@LaunchedEffect
    Client.tvLink.value = null
    nav.sendOpen(l)
  }
}

/** The notification of a bridge's requests run out, tapped (main.js's click): the bridges' Manage, to add one on another account. */
@Composable
private fun BridgeWanted(nav: Nav) {
  val wanted by Client.bridgeWanted.collectAsState()
  LaunchedEffect(wanted) {
    if (!wanted) return@LaunchedEffect
    Client.bridgeWanted.value = false
    manage(nav, "bridge")
  }
}

/** A setup left open, Android having closed Foxhole behind the browser it's done in: it's back as Foxhole is, where it was. */
@Composable
private fun SetupAgain(nav: Nav) {
  LaunchedEffect(Unit) { if (!nav.tv) nav.setup.left()?.let { nav.setupOpen(it, again = true) } }
}

/** The certificate's question (app.js renderTrust): open while the core asks it, for relay mode or YouTube's ads. */
@Composable
private fun AskTrust(s: State, nav: Nav) {
  LaunchedEffect(s.trustAsk) {
    if (s.trustAsk != null) nav.show(DialogId.TRUST) else nav.hide(DialogId.TRUST)
  }
}

/**
 * A connect found Mozilla's VPN service blocked (app.js sayBlocked): its dialog, the bridge's, once for each, unless a
 * bridge's set up; it goes if one is set up meanwhile.
 */
@Composable
private fun SayBlocked(s: State, nav: Nav) {
  val kept = bridgeKept(s)
  LaunchedEffect(s.blocked, kept) {
    if (s.blocked > Client.blockedSaid && !kept) nav.show(DialogId.BLOCKED)
    if (kept) nav.hide(DialogId.BLOCKED)
    Client.blockedSaid = s.blocked
  }
}

/**
 * What this device waits for from another on its network (app.js syncTv): a sign-in while its QR code is on screen
 * (its dialog, a TV's sign-in screen), a relay while the relay's dialog is open; nothing otherwise.
 */
@Composable
private fun WaitFor(s: State, nav: Nav, tv: Boolean) {
  val want = when {
    DialogId.RELAY_WAIT in nav.dialogs -> "relay"
    DialogId.TV_WAIT in nav.dialogs || (tv && nav.overlay && s.auth.stage in setOf("choose", "expired")) -> "signin"
    else -> null
  }
  val asked = remember { arrayOfNulls<String>(1) } // as last asked: null, nothing
  LaunchedEffect(want) {
    if (want == asked[0]) return@LaunchedEffect
    asked[0] = want
    Client.fire("tvWait", want != null, want ?: "signin")
  }
  // a relay came while the relay's dialog was open (the core's count went up): the dialog goes, and the test's, under
  // it, says from where (app.js renderTv). Left open, it said "Getting a code…" over the test, the wait over.
  val relayOpen = DialogId.RELAY_WAIT in nav.dialogs
  val got = remember { intArrayOf(s.relayGot) } // the core's count, as far as the dialog's seen
  LaunchedEffect(s.relayGot, relayOpen) {
    if (relayOpen && s.relayGot > got[0]) nav.hide(DialogId.RELAY_WAIT)
    got[0] = s.relayGot
  }
}

// ── Sheets ─────────────────────────────────────────────────────────────────────────────────────

/** The glass's lit edge (style.css .glass::before): 1 px, white at the top start, the phase's color at the bottom end. */
fun Modifier.litEdge(p: Palette, shape: Shape): Modifier = drawWithCache {
  val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
  val brush = linear(145f, Stop(Color.White.copy(alpha = 0.24f)), Stop(Color.Transparent, 0.28f), Stop(Color.Transparent, 0.66f), Stop(mix(p.a1, 0.5f)))
  val w = 1.dp.toPx()
  onDrawWithContent {
    drawContent()
    clipPath(path) { drawPath(path, brush, style = Stroke(2 * w)) }
  }
}

/**
 * Ordinary panels start below the toolbar. Logs opened from a dialog keep
 * their own layer over that dialog. Both respect the system bars and keyboard.
 */
@Composable
private fun Sheets(s: State, nav: Nav, over: Boolean) {
  val screen = LocalScreen.current
  val p = LocalPalette.current
  val open = nav.sheet.takeIf { nav.logsOverDrawn == over }
  var last by remember { mutableStateOf<SheetId?>(null) }
  SideEffect { if (open != null) last = open }
  val showing = open ?: last ?: return
  val shown by animateFloatAsState(if (open != null) 1f else 0f, tween(200, easing = Out), label = "sheet")
  val fade by keptFloatAsState(if (open != null) 1f else 0f, tween(160))
  if (open == null && shown == 0f && fade == 0f) {
    if (over && nav.logsOverDrawn && nav.sheet == null) SideEffect { nav.logsOverDrawn = false }
    return
  }
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val safeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
  Box(
    Modifier.fillMaxSize()
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
      .padding(top = safeTop + (if (over) 0.dp else screen.toolbarHeight)),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Box(
      Modifier.matchParentSize().graphicsLayer { alpha = fade }
        .background(Color.Black.copy(alpha = 0.46f))
        .then(if (open != null) Modifier.pointerInput(Unit) { detectTapGestures { nav.close() } } else Modifier),
    )
    val width = minOf(screen.w, if (over) 760.dp else 440.dp)
    val rail = if (screen.phone) Modifier.fillMaxWidth() else Modifier.width(width)
    Column(
      rail.fillMaxHeight()
        .graphicsLayer {
          translationX = (1f - moved(shown)) * size.width * (if (rtl) -1f else 1f)
          alpha = fade
        }
        .layer(nav, showing, holdFocus = over)
        .background(p.bg)
        .pointerInput(Unit) { detectTapGestures { } }
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
      key(showing) { Sheet(showing, s, nav) }
    }
  }
}

/** A sheet's content, by which it is. */
@Composable
private fun ColumnScope.Sheet(id: SheetId, s: State, nav: Nav) {
  val w = LocalWords.current
  when (id) {
    SheetId.LOGS -> Logs(nav)
    // the rest come in phases 5 to 7 (NATIVE-UI.md)
    SheetId.LOCATIONS -> Locations(s, nav)
    SheetId.SPLIT -> Split(s, nav)
    SheetId.SHIELD -> Shield(s, nav)
    SheetId.SETTINGS -> Settings(s, nav)
    SheetId.ACCOUNT -> Account(s, nav)
    SheetId.DATA -> Data(s, nav)
    SheetId.NEWS -> News(s, nav)
  }
}

/** A sheet's title, optional actions and close button. */
@Composable
fun SheetHead(icon: Int, title: String, sub: String, nav: Nav, extra: @Composable () -> Unit = {}) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val phone = LocalScreen.current.phone
  Row(
    Modifier.fillMaxWidth()
      .drawBehind { drawLine(p.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
      .padding(start = if (phone) 16.dp else 22.dp, end = if (phone) 16.dp else 22.dp, top = if (phone) 18.dp else 22.dp, bottom = if (phone) 14.dp else 18.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (phone) 12.dp else 14.dp),
  ) {
    Ico(icon, size = 18.dp, tint = p.ink3)
    Column(Modifier.weight(1f)) {
      Line(title, baseText().css(19f, 760, lineHeight = 1.25f, spacing = if (LocalType.current.rtl) 0f else -0.015f))
      if (sub.isNotEmpty()) Line(sub, baseText().css(if (phone) 12f else 12.5f, 400, p.ink3), Modifier.padding(top = 2.dp), maxLines = 3)
    }
    extra()
    IconBtn(R.drawable.ic_close, w.t("Close")) { nav.close() }
  }
}

// ── The Logs ───────────────────────────────────────────────────────────────────────────────────

/**
 * The Logs (index.html #sheet-logs; app.js drawLogs): all the core has logged, new lines as they come, the view staying
 * at the end unless scrolled up, or held at a toast's line, highlighted.
 */
@Composable
private fun ColumnScope.Logs(nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val phone = LocalScreen.current.phone
  val lines by Client.log.collectAsState()
  val list = rememberLazyListState()
  var hit by remember { mutableLongStateOf(-1L) }
  var follow by remember { mutableStateOf(true) }
  var copied by remember { mutableStateOf(false) }
  LaunchedEffect(copied) {
    if (copied) {
      delay(1400)
      copied = false
    }
  }
  val n = lines.size
  SheetHead(R.drawable.ic_terminal, w.t("Logs"), w.t("{} line{} · proxy failures and tun2socks output, live", n, if (n == 1) "" else "s"), nav) {
    // the window's "Copied" has its check icon before it ({}): the button draws its own
    Btn(if (copied) w.t("{}Copied", "") else w.t("Copy all"), icon = R.drawable.ic_copy, done = copied) {
      Client.scope.launchCatching { if (Client.act("copyLogs") == true) copied = true }
    }
  }
  // opened: all of it, at its end, or at the toast's line (its last time), held there
  LaunchedEffect(nav.opened) {
    hit = -1L
    Client.loadLog()
    val all = Client.log.value
    val at = nav.line?.let { line -> all.indexOfLast { it.text == line } } ?: -1
    if (at >= 0) {
      hit = all[at].n
      follow = false
      list.scrollToItem(at)
      val item = list.layoutInfo.visibleItemsInfo.find { it.index == at }
      if (item != null) list.scrollBy(-(list.layoutInfo.viewportSize.height - item.size) / 2f)
    } else {
      follow = true
      if (all.isNotEmpty()) list.scrollToItem(all.lastIndex)
    }
  }
  // scrolled by hand: it follows the new lines again once at the end
  LaunchedEffect(list) {
    snapshotFlow { list.isScrollInProgress to list.canScrollForward }.collect { (moving, more) -> if (moving) follow = !more }
  }
  LaunchedEffect(lines.lastOrNull()?.n) {
    if (follow && lines.isNotEmpty()) list.scrollToItem(lines.lastIndex)
  }
  val mono = TextStyle(fontFamily = Mono, color = p.ink2).css(12f, 400, p.ink2, lineHeight = 1.7f)
  val pad = if (phone) PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp) else PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 22.dp)
  if (lines.isEmpty()) {
    val (head, rest) = w.t("<div class=\"empty\"><b>Nothing logged yet</b>Proxy failures (e.g. ports the VPN refuses) and tun2socks output in whole-system mode appear here.</div>")
      .let { Regex("<b>(.*?)</b>(.*?)</div>", RegexOption.DOT_MATCHES_ALL).find(it) }
      ?.destructured?.let { (a, b) -> a to b } ?: ("" to "")
    Column(Modifier.fillMaxWidth().padding(pad).padding(top = 40.dp).padding(horizontal = 16.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Line(head, baseText().css(12f, 700, p.ink2, lineHeight = 1.7f), Modifier.padding(bottom = 4.dp), maxLines = 3, align = TextAlign.Center)
      Line(rest, baseText().css(12f, 400, p.ink3, lineHeight = 1.7f), maxLines = 6, align = TextAlign.Center)
    }
    return
  }
  // the log's words are the core's English: left to right, in Persian too
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth().clipToBounds(), state = list, contentPadding = pad) {
      items(lines, key = { it.n }) { l ->
        val isHit = l.n == hit
        val text = buildAnnotatedString {
          withStyle(SpanStyle(color = p.ink4)) { append(l.text.take(8)) }
          appendInlineContent("gap", " ")
          append(l.text.drop(10))
        }
        CssText(
          text,
          Modifier.fillMaxWidth().animateItem(fadeInSpec = tween(400), placementSpec = null, fadeOutSpec = null).then(
            // style.css .logs .ln.hit: out 8 px each side, a rose band, a bar at its start
            if (isHit) Modifier.bleed(8.dp).padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).background(mix(p.rose, 0.18f))
              .drawBehind { drawRect(p.rose, size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) }
              .padding(horizontal = 8.dp, vertical = 2.dp)
            else Modifier,
          ),
          style = if (isHit) mono.merge(TextStyle(color = p.ink)) else mono,
          inlineContent = GAP,
        )
      }
    }
  }
}

/** The room after a log line's time (style.css .logs .ln time: margin-right 10px, in 12px type). */
private val GAP = mapOf("gap" to InlineTextContent(Placeholder((10f / 12f).em, 1.em, PlaceholderVerticalAlign.TextCenter)) {})

/** Launches `block`, an action's failure logged rather than thrown (the core says it in the state where it matters). */
fun CoroutineScope.launchCatching(block: suspend () -> Unit) = launch {
  try {
    block()
  } catch (e: ActError) {
    android.util.Log.w("foxhole", e.message ?: "")
  }
}

/** Reaches `x` past the room it's given on both sides (CSS's negative margin), its content where it was. */
fun Modifier.bleed(x: Dp): Modifier = layout { m, c ->
  val px = x.roundToPx()
  val wide = if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth + 2 * px, maxWidth = c.maxWidth + 2 * px) else c
  val placed = m.measure(wide)
  layout(placed.width - 2 * px, placed.height) { placed.place(-px, 0) }
}
