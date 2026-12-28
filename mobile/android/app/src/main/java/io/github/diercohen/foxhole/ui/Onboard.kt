package io.github.diercohen.foxhole.ui

import io.github.diercohen.foxhole.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The sign-in screen (index.html #onboard, app.js renderOnboard): over the home screen, its sheets and dialogs, till
 * the account's signed in and its token got. A phone signs in on Mozilla's page in the app (SignIn.kt), or from
 * another device; a TV, from another device (its QR code and code here), or on Mozilla's page with the remote.
 */
@Composable
fun Onboard(s: State, nav: Nav) {
  val a = s.auth
  // up till it's signed in with, unless it's closed (hideSignIn: Relay needs no account); a connect to
  // Firefox VPN brings it back (controller.js signInOpen). A TV's is up all along: it has no Relay row
  val on = s.signInOpen
  SideEffect { nav.overlay(on) }
  // shown only if the check takes a while (style.css .overlay.on.wait): it fades in after 1.2 s, if it's still on
  val fade = remember { Animatable(0f) }
  var shown by remember { mutableStateOf(false) }
  val waiting = a.stage == "checking"
  LaunchedEffect(on, waiting) {
    if (on) {
      if (waiting && fade.value == 0f) delay(1200)
      shown = true
      fade.keptTo(1f, tween(600, easing = Out)) // with Reduce Motion too, quicker
    } else {
      fade.keptTo(0f, tween(600, easing = Out))
      shown = false
    }
  }
  // as it fades out, what it said last stays (app.js: "ready" leaves the box as it was)
  var said by remember { mutableStateOf(a) }
  if (on) said = a
  if (!shown) return
  val screen = LocalScreen.current
  val p = LocalPalette.current
  val tv = LocalTv.current
  Box(
    Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }
      // radial-gradient(900px 600px at 50% 30%, the fox's 10% → transparent 70%), on Android's solid ground
      .background(p.bg)
      .drawBehind {
        drawRect(radial(0.5f, 0.3f, Stop(p.fox.copy(alpha = 0.1f)), Stop(Color.Transparent, 0.7f), rx = 900.dp.toPx() / size.width, ry = 600.dp.toPx() / size.height))
      }
      .pointerInput(Unit) { detectTapGestures { } }, // the home screen under it isn't tapped
  )
  val pad = if (screen.phone) Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)
  else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 24.dp, end = 24.dp, top = 70.dp, bottom = 24.dp)
  BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.then(pad), contentAlignment = Alignment.Center) {
    val wide = tv && (said.stage == "choose" || said.stage == "expired")
    Box(Modifier.width(minOf(if (wide) 980.dp else 600.dp, maxWidth)).heightIn(max = maxHeight).layer(nav, Layer.OVERLAY).setupSurface(p)) {
      Column(
        Modifier.scrolls(rememberScrollState())
          .then(if (screen.phone) Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 26.dp) else Modifier.padding(start = 40.dp, end = 40.dp, top = 38.dp, bottom = 34.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        val w = LocalWords.current
        if (!tv) Btn(w.profile("mine"), Modifier.fillMaxWidth().padding(top = 22.dp), icon = R.drawable.ic_plug) {
          Client.fire("hideSignIn")
          nav.profiles = true
          nav.open(SheetId.LOCATIONS)
        }
        val html = onboardHtml(said, s, w, tv)
        val nodes = remember(html) { parseHtml(html) }
        val others = s.accounts.filter { !it.current }
        Blocks(nodes, BlockLook.OVERLAY, rise = said.stage, onTap = { signInTap(it, nav, tv) }) { e ->
          when {
            e.tag == "x-fox" -> ({ FoxHero() })
            // a phone's Sign in, Kit looking over it (style.css #onboard .choice.primary)
            e.tag == "div" && e.has("buttons") && said.stage == "choose" && !tv -> ({ Buttons(e, Modifier, { signInTap(it, nav, tv) }, kit = true) })
            e.tag == "div" && e.has("tvpair") -> ({ TvPair(e, s, relay = false, look = BlockLook.OVERLAY) { signInTap(it, nav, tv) } })
            e.tag == "div" && e.has("accounts") -> ({ Accounts(others) })
            // Fox Knocks Hub at its foot (Ways.kt): it needs no account (a phone's; a TV has no signed-out locations)
            e.tag == "x-ways" -> ({ SignInWays(s, nav) })
            else -> null
          }
        }
      }
      // closed, Foxhole's screens are there, Relay needs no account; a connect to Firefox VPN brings it back
      // (app.js #onboard-close): a phone's
      if (!tv) Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
        IconBtn(R.drawable.ic_close, LocalWords.current.t("Not now")) { Client.fire("hideSignIn") }
      }
    }
  }
}

/**
 * What the sign-in screen says at each stage, as the window's HTML (app.js renderOnboard): a phone's and a TV's own
 * stages, then the ones they share, and under each, the other languages. Its fox, the TV's QR code and the accounts
 * are drawn apart (<x-fox>, .tvpair, .accounts).
 */
private fun onboardHtml(a: Auth, s: State, w: Words, tv: Boolean): String = stageHtml(a, s, w, tv) + (if (tv) "" else "<x-ways></x-ways>") + langLink(w)

/** The sign-in screen's way to the other languages, before Settings can be reached (app.js langLink): each in itself. */
private fun langLink(w: Words) =
  """<p class="fine lang-link">""" + LANGS.filter { it != w.lang }.joinToString(" · ") { """<span class="link" data-lang="$it" lang="$it">${LANG_NAMES[it]}</span>""" } + "</p>"

private fun stageHtml(a: Auth, s: State, w: Words, tv: Boolean): String {
  val fox = "<x-fox></x-fox>"
  val err = if (a.error != null) """<div class="err-box">${esc(a.error)}</div>""" else ""
  fun wait(text: String) = """<div class="waiting"><span class="spin"></span>$text</div>"""
  // the other accounts on the list, to use one of them instead
  val others = s.accounts.filter { !it.current }
  val rest = if (others.isNotEmpty()) w.t("""<p class="fine">Or use another account:</p><div class="accounts">{}</div>""", "") else ""
  // or a sign-in sent from a device that's signed in, as a TV gets its own (tvModal)
  val from = """<button class="btn" type="button" data-from>${icon("monitor")}${w.t("Sign in from another device")}</button>"""
  val fromToo = if (tv) "" else w.t("""<p class="fine">Or <span class="link" data-from>get the sign-in from another device</span> with Mardas Cloak, signed in to it.</p>""")
  val email = esc(a.email ?: w.t("your account"))
  // the user's own bridge, the way past a block: a TV's from a phone or computer; a phone's set up here, step by step
  val bridged = s.settings.bridges.isNotEmpty()
  fun getBridge(primary: Boolean) = """<button class="btn${if (primary) " primary" else ""} cf" id="onboard-bridge${if (tv) "-get" else ""}">${icon("spark")}${if (tv) w.t("Get a bridge from your phone or computer") else w.t("Set up a bridge")}</button>"""
  val checking = w.t("""{}<h2>Waking up the fox…</h2><p>Getting the VPN token from your Mozilla account.</p>{}""", fox, wait(w.t("One moment")))
  // a TV: signed in from a phone or computer on its network (tvPanel)
  if (tv) when (a.stage) {
    "checking" -> return checking
    "choose" -> return w.t(
      """<h2>Sign in to your Mozilla account</h2>
        <p>Mardas Cloak uses Firefox's free VPN, which comes with a <b>Mozilla account</b>. Sign in to yours from your phone or computer, with Mardas Cloak on it:</p>
        {}{}""",
      err, tvPanel(s, w, true),
    )
    "expired" -> return w.t(
      """<h2>Sign in again</h2>
        <p>The sign-in to <b>{}</b> has ended. Sign in again from your phone or computer, with Mardas Cloak on it:</p>
        {}<div class="buttons"><button class="btn" data-act="removeAccount" data-arg="{}">{}Remove it</button></div>{}""",
      email, tvPanel(s, w, true), esc(a.id), icon("logout"), rest,
    )
  }
  // a phone: Mozilla's sign-in page opens in the app itself, no Firefox needed
  when (a.stage) {
    "choose" -> return w.t(
      """{}<h2>Sign in to your Mozilla account</h2>
        <p>Mardas Cloak uses Firefox's free VPN, which comes with a <b>Mozilla account</b>: the one Firefox signs in with. Sign in with yours, or make one: it's free.</p>
        {}
        <div class="buttons"><button class="btn primary" data-act="addAccount" data-arg="mozilla">{}Sign in</button>{}</div>
        <p class="fine">You sign in on Mozilla's own page. Mardas Cloak keeps the sign-in on this phone, to get the VPN's token with.</p>{}""",
      fox, err, icon("user"), from, "",
    )
    "expired" -> return w.t(
      """{}<h2>Sign in again</h2>
        <p>The sign-in to <b>{}</b> has ended: signed out elsewhere, or expired.</p>
        <div class="buttons"><button class="btn primary" data-act="addAccount" data-arg="mozilla">{}Sign in again</button>
        <button class="btn" data-act="removeAccount" data-arg="{}">{}Remove it</button></div>{}""",
      fox, email, icon("user"), esc(a.id), icon("logout"), fromToo + rest,
    )
    // blocked here (guardian.ts mozillaFetch): the user's own bridge gets the token through, and set, it's tried at once
    "offline" -> return when {
      a.blocked != null -> w.t(
        """{}<h2>Mozilla's VPN service is blocked here</h2>
          <p>It seems your government or internet provider blocks Mozilla's server for the VPN (<b>{}</b>), so Mardas Cloak can't get the VPN's token for <b>{}</b>.</p>""",
        fox, esc(a.blocked), email,
      ) +
        // the bridge, alone (the relay's for emergencies, and Mozilla's account server turns it away); one kept that
        // doesn't get through either: its Manage
        "<p>" + (if (bridged) w.t("Your bridge didn't get through either: check it in Manage.") else if (tv) w.t("Your own Cloudflare bridge gets you through: a free Worker on your Cloudflare account that carries Firefox VPN, Mozilla's sign-in and Mardas Cloak's updates past the block. It's made on a computer, then brought here.") else w.t("Your own Cloudflare bridge gets you through: a free Worker on your Cloudflare account that carries Firefox VPN, Mozilla's sign-in and Mardas Cloak's updates past the block. Setting it up takes a few minutes, and Mardas Cloak shows you each click.")) + "</p>" +
        """<div class="buttons">${if (bridged) """<button class="btn primary cf" id="onboard-bridge">${icon("sliders")}${w.t("Manage")}</button>""" else getBridge(true)}<button class="btn" data-act="retrySignIn">${icon("refresh")}${w.t("Try again")}</button></div>
          ${wait(w.t("Trying again in a moment…"))}$rest"""
      // no internet (controller.js #netOff): it signs in by itself once it's back
      a.net != null -> {
        val cut = a.net == "cut"
        val how = if (tv) w.t("Check the TV's Wi-Fi or its cable.") else w.t("Turn on Wi-Fi or mobile data.")
        "$fox<h2>${if (cut) w.t("International internet looks cut off") else w.t("You're offline")}</h2>" +
          "<p>${if (cut) w.t("Your country's own sites open, but nothing abroad does, so Mardas Cloak can't reach Mozilla for the VPN's token. It isn't your Wi-Fi, nor Mardas Cloak.") else w.t("Mardas Cloak can't reach the internet, so it can't get the VPN's token for <b>{}</b> yet. {}", email, how)}</p>" +
          """<div class="buttons"><button class="btn primary" data-act="retrySignIn">${icon("refresh")}${w.t("Try again")}</button></div>""" +
          wait(if (cut) w.t("Waiting for it to come back… Mardas Cloak signs in by itself as soon as it does.") else w.t("Waiting for the internet… Mardas Cloak signs in by itself as soon as you're back online.")) + rest
      }
      else -> w.t(
        """{}<h2>Can't reach Mozilla</h2>
        <p>Mardas Cloak couldn't get the VPN's token for <b>{}</b>.</p>{}
        <div class="buttons"><button class="btn primary" data-act="retrySignIn">{}Try again</button>{}</div>
        {}{}{}""",
        // it may be blocked, though it isn't known to be (the relay turned away says so): a bridge, while there's none
        fox, email, err + if (bridged) "" else "<p>" + w.t("If it's blocked on this network, your own Cloudflare bridge gets you through.") + "</p>",
        icon("refresh"), if (bridged) "" else getBridge(false), wait(w.t("Trying again in a moment…")), "", rest,
      )
    }
    // checking, and the desktop's stages (Firefox's sign-in), which a phone's core hasn't
    else -> return checking
  }
}

/** The other accounts, to use one of them instead (.accounts): a tap on one puts it in use. */
@Composable
private fun Accounts(others: List<Account>) {
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (x in others) AccountRow(x) { Client.fire("useAccount", x.id) }
  }
}

/** Kit's head's size (its width) at the sign-in screen's Sign in, and how much of it is over the button: its flat cut, 127 of its 160 high. */
val KIT_HEAD = 44.dp
const val KIT_HEAD_OVER = 127f / 186f

/**
 * Kit, Firefox's fox (Firefox's Kit card; kit_head.xml, kit_tail.xml), at the sign-in screen's Sign in and Add
 * account's way to sign in (style.css .choice.primary): its head (`head` wide, `start` in) looking over the button's
 * top edge near its start, its flat cut on the edge, and its tail (`tail` high) curling out of its start side, turned
 * to come out that way, and back over it. Over what the button draws, within its padding; in Persian, from its other
 * side. The room above for the head is the caller's.
 */
@Composable
fun Modifier.kit(head: Dp = KIT_HEAD, tail: Dp = 36.dp, start: Dp = 34.dp): Modifier {
  val headPic = painterResource(R.drawable.kit_head)
  val tailPic = painterResource(R.drawable.kit_tail)
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  return drawWithContent {
    drawContent()
    // a picture `w` wide at `start` from the button's start, `top` from its top; turned (scaleX(-1)) or not
    fun put(p: androidx.compose.ui.graphics.painter.Painter, start: Float, top: Float, w: Float, h: Float, turned: Boolean) {
      val x = if (rtl) size.width - start - w else start
      translate(x, top) {
        scale(if (turned) -1f else 1f, 1f, pivot = Offset(w / 2, h / 2)) { with(p) { draw(Size(w, h)) } }
      }
    }
    val hw = head.toPx()
    put(headPic, start.toPx(), -hw * KIT_HEAD_OVER, hw, hw * 160f / 186f, turned = rtl)
    val th = tail.toPx()
    // its foot's cut, 48 of its 159 wide from the side it comes out of, on the button's start
    put(tailPic, -th * 48f / 248f, -8.dp.toPx(), th * 159f / 248f, th, turned = !rtl)
  }
}

/** An account's row (app.js accountRow): its picture, its email and how it is, and its data left as a ring. */
@Composable
fun AccountRow(x: Account, remove: (() -> Unit)? = null, onClick: () -> Unit) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val shape = RoundedCornerShape(8.dp)
  val left = x.usage?.let {
    if (it.unlimited) w.t("Unlimited")
    else w.t("{} of {} left this month{}", it.left, it.max, if (it.reset != null) w.t(" · resets {}", it.reset) else "")
  } ?: ""
  val what = listOf(if (x.current) w.t("In use") else "", x.error ?: left, if (x.firefox) w.t("Firefox's sign-in") else "").filter { it.isNotEmpty() }.joinToString(" · ")
  Row(
    Modifier.fillMaxWidth().background(if (x.current) p.subtle else p.surface, shape)
      .border(1.dp, if (x.current) p.violet.copy(alpha = 0.55f) else p.line, shape).padding(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      Modifier.weight(1f).then(if (x.current) Modifier else Modifier.tap(6.dp, onClick = onClick))
        .semantics { selected = x.current }.padding(6.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
      Avatar(x.email, 34.dp, 8.dp)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Line(x.email ?: if (x.firefox) w.t("Firefox's account") else w.t("Mozilla account"), baseText().css(14f, 650), maxLines = 2)
        if (what.isNotEmpty()) CssText(what, style = baseText().css(12.5f, color = p.ink3))
      }
      if (x.current) Ico(R.drawable.ic_check, size = 16.dp, tint = p.violet)
    }
    if (remove != null) IconBtn(R.drawable.ic_logout, if (x.firefox) w.t("Stop using Firefox's sign-in (Firefox stays signed in)") else w.t("Sign out of this account"), onClick = remove)
  }
}
