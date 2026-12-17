package io.github.diercohen.foxhole.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.diercohen.foxhole.R
import kotlinx.coroutines.delay
import org.json.JSONObject

// Split tunneling (index.html #sheet-split; app.js renderSplit, drawRecent, checkTyped, drawCheck): the way of
// everything else, a country's sites direct (none, Iran's or Russia's) and saving data, adding a site or app (its
// check, the sites seen lately, the apps), and the rules; and the app picker (#apps-modal; app.js openPicker, drawPicker).

/** What the sheet holds while it's open: what's typed, and the typed site's check. */
class SplitDraft {
  var typed by mutableStateOf("")

  /** The check shown: checking (`checking` the site), or its answer; null, none. */
  var check by mutableStateOf<Check?>(null)

  /** Counts the checks: only the latest one's answer is shown. */
  var checks = 0
}

/** A site's check (controller.js checkSite), or one under way (`result` null). */
data class Check(val text: String, val result: JSONObject?)

/** The verdicts' icons (app.js VERDICT_ICON). */
private fun verdictIcon(v: String) = when (v) {
  "blocked" -> R.drawable.ic_shield
  "sanctioned", "partly" -> R.drawable.ic_lock
  "open" -> R.drawable.ic_check
  "down" -> R.drawable.ic_close
  else -> R.drawable.ic_search
}

/** A tone's color (style.css data-tone, .check[data-v]). */
@Composable
fun toneColor(tone: String?): Color? {
  val p = LocalPalette.current
  return when (tone) {
    "error", "blocked" -> p.rose
    "warn", "sanctioned", "partly" -> p.amber
    "ok", "open" -> p.mint
    else -> null
  }
}

/** The sheet's groups (style.css .group): a line under each, rising in one after another as the sheet opens. */
@Composable
fun Group(line: Boolean = true, gap: Dp = 10.dp, bottom: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
  val p = LocalPalette.current
  Column(
    Modifier.fillMaxWidth()
      .then(if (line) Modifier.drawBehind { drawLine(p.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) } else Modifier)
      .padding(top = 14.dp, bottom = bottom),
    verticalArrangement = Arrangement.spacedBy(gap),
    content = content,
  )
}

/** A group's label (style.css .label). */
@Composable
fun Label(text: String, count: String = "") {
  val p = LocalPalette.current
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    CssText(
      text, Modifier.weight(1f, fill = false).semantics { heading() },
      style = baseText().css(14f, 650, p.ink), maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    if (count.isNotEmpty()) CssText(count, style = baseText().css(12f, 550, p.ink3), maxLines = 1)
  }
}

/** A hint (style.css .hint): small and grey, its <b> lighter. */
@Composable
fun Hint(html: String, modifier: Modifier = Modifier, size: Float = 12.5f, color: Color? = null) {
  val p = LocalPalette.current
  Rich(html, modifier, style = baseText().css(size, 400, color ?: p.ink3), bold = if (color != null) color else p.ink2)
}

/** A note (style.css .note): the core's word on the last change, in its tone. */
@Composable
fun NoteLine(note: Note?, modifier: Modifier = Modifier) {
  if (note == null || note.text.isEmpty()) return
  val p = LocalPalette.current
  CssText(note.text, modifier, style = baseText().css(12.5f, 600, toneColor(note.tone) ?: p.ink))
}

/** The sheet's scrolling body (style.css .scroll). */
@Composable
fun ColumnScope.SheetBody(content: @Composable ColumnScope.() -> Unit) {
  val phone = LocalScreen.current.phone
  val pad = if (phone) PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp) else PaddingValues(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 24.dp)
  Column(Modifier.weight(1f).fillMaxWidth().scrolls(rememberScrollState()).padding(pad), content = content)
}

/** The sheet (index.html #sheet-split). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.Split(s: State, nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val sp = s.split
  val apps = sp.apps != null // iOS: only sites
  val what = if (apps) w.t("sites and apps") else w.t("sites")
  val draft = nav.split
  SheetHead(R.drawable.ic_split, w.t("Split tunneling"), w.t("Choose which {} use the VPN and which go direct.", what), nav)
  // a TV's remote starts on Add, as the window's first press lands on the sheet's primary button
  val tv = LocalTv.current
  LaunchedEffect(nav.opened) {
    if (!tv) return@LaunchedEffect
    delay(150)
    runCatching { nav.splitFirst.requestFocus() }
  }
  SheetBody {
    // ── everything else, and smart
    Group {
      Label(w.t("Everything else"))
      val them = if (apps) w.t("Sites and apps") else w.t("Sites")
      val hint = (if (sp.default == "vpn") w.t("{} not listed use the <b>VPN</b>: list the ones to bypass it.", them)
      else w.t("{} not listed go <b>direct</b>: list the ones that need the VPN.", them)) +
        (if (sp.defaultHits > 0) w.t(" · {} matched", sp.defaultHits) else "")
      Hint(hint)
      Seg(
        listOf(null to "VPN", null to w.t("Direct")),
        if (sp.default == "vpn") 0 else 1,
        { Client.fire("setSplitDefault", if (it == 0) "vpn" else "direct") },
        Modifier.widthIn(max = 360.dp).fillMaxWidth(), fill = true,
      )
      if (sp.default == "vpn") Smart(s, Modifier.padding(top = 8.dp))
    }
    // ── adding a site or app
    Group { Add(s, nav, draft) }
    // ── the rules
    Group {
      Label(if (apps) w.t("Sites and apps") else w.t("Sites"), if (sp.rules.isNotEmpty()) "(${sp.rules.size})" else "")
      Rules(s, nav, what)
    }
    val fine = w.t(
      "{} covers its subdomains, and the most specific rule wins. Direct {} see your real IP. Changes apply to new connections.",
      if (apps) w.t("An app's rule covers all its connections; a site") else w.t("A site"), what,
    )
    CssText(fine, Modifier.padding(top = 16.dp), style = baseText().css(12f, 400, p.ink3, lineHeight = 1.55f))
  }
}

/** Smart's countries, as the core names them: none, Iran's sites direct, Russia's (controller.js setSmart). */
private val COUNTRIES = listOf(null, "ir", "ru")

/** Local routing and push delivery controls use the same fieldset as the rest of the sheet. */
@Composable
private fun Smart(s: State, modifier: Modifier) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val sp = s.split
  val matched = if (sp.smart != null && sp.smartHits > 0) w.t(" · {} matched", sp.smartHits) else ""
  Column(modifier.fillMaxWidth().fieldsetSurface(p)) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      SmartRow(
        {
          val country = sp.smart
          if (country != null) Flag(country.uppercase(), 24.dp) else Ico(R.drawable.ic_globe, tint = p.ink3)
        },
        w.t("Your country's sites direct"),
        when (sp.smart) {
          "ir" -> w.t("Iran's banks, shops and other sites skip the VPN, on Iran's cheaper data.{}", matched)
          "ru" -> w.t("Russia's banks, Gosuslugi and other sites skip the VPN: many turn foreign IPs away.{}", matched)
          else -> w.t("Pick your country: its banks, shops and other sites skip the VPN.")
        },
      )
      Seg(
        listOf(null to w.t("Off"), null to w.t("Iran"), null to w.t("Russia")),
        COUNTRIES.indexOf(sp.smart).coerceAtLeast(0),
        { Client.fire("setSmart", COUNTRIES[it]) },
        Modifier.fillMaxWidth(), padX = 8.dp, fill = true,
      )
    }
    if (sp.smart == "ir" || sp.smart == "ru") {
      Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
      val iran = sp.smart == "ir"
      SmartRow(
        { Ico(R.drawable.ic_spark, tint = p.ink3) },
        w.t("Save data"),
        if (iran) w.t("Other sites go direct too where they open; blocked ones use the VPN. Your internet provider sees which sites you visit.")
        else w.t("Iran only: Russia slows sites down more than it blocks them, and a direct try can't catch that."),
        Modifier.padding(14.dp), checked = if (iran) sp.probe else null,
      ) { Client.fire("setSmart", "ir", !sp.probe) }
    }
    if (!LocalTv.current) {
      Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
      SmartRow(
        { Ico(R.drawable.ic_phone, tint = p.ink3) },
        w.t("Notifications around the VPN"),
        w.t("Google push notifications can bypass the VPN to arrive on time. Google can see your real IP."),
        Modifier.padding(14.dp), checked = sp.push,
      ) { Client.fire("setPush", !sp.push) }
    }
  }
}

@Composable
private fun SmartRow(
  lead: @Composable () -> Unit,
  title: String,
  hint: String,
  modifier: Modifier = Modifier,
  checked: Boolean? = null,
  onClick: () -> Unit = {},
) {
  val p = LocalPalette.current
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { lead() }
      CssText(title, Modifier.weight(1f), style = baseText().css(14f, 650, p.ink))
      if (checked != null) Switch(checked, title, onClick = onClick)
    }
    Hint(hint)
  }
}

/** Adding a site or app (index.html #split-add): the field, Check and Add, the check, notes, and chips to add from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Add(s: State, nav: Nav, draft: SplitDraft) {
  val w = LocalWords.current
  val sp = s.split
  val apps = sp.apps != null
  val keyboard = LocalSoftwareKeyboardController.current
  Label(if (apps) w.t("Add a site or app") else w.t("Add a site"))
  fun add() {
    val typed = draft.typed
    Client.scope.launchCatching {
      if (Client.act("addRule", typed) == true && draft.typed == typed) {
        draft.typed = ""
        draft.checks++
        draft.check = null
      }
    }
  }
  fun check() {
    val text = draft.typed.trim()
    val n = ++draft.checks
    draft.check = Check(text, null)
    Client.scope.launchCatching {
      val c = Client.act("checkSite", text) as? JSONObject
      if (n != draft.checks) return@launchCatching
      draft.check = if (c == null) null else Check(text, c) // not a site: the note says so
    }
  }
  val example = if (apps) w.t("bbc.co.uk, *.ir, 1.2.3.4 or an app: Telegram") else w.t("bbc.co.uk, *.ir, 1.2.3.4 or 10.0.0.0/8")
  val field: @Composable (Modifier) -> Unit = { modifier ->
    TextBox(
      draft.typed,
      {
        draft.typed = it
        draft.checks++
        draft.check = null
      },
      if (apps) w.t("Site or app name") else w.t("Site or address"),
      modifier, height = 44.dp, latin = true, ime = ImeAction.Done, onAction = { add() },
    )
  }
  FieldActions(field) { paired ->
    val size = if (paired) Modifier.weight(1f) else Modifier
    Btn(w.t("Check"), size, icon = R.drawable.ic_search, wrap = true) {
      keyboard?.hide()
      check()
    }
    Btn(w.t("Add"), size.focusRequester(nav.splitFirst), icon = R.drawable.ic_plus, primary = true, wrap = true) { add() }
  }
  if (draft.typed.isBlank()) Hint(example)
  draft.check?.let { CheckBox(it, s, draft) }
  val newHint = w.t(
    "A new {} goes <b>{}</b>: the other way from the rest.",
    if (apps) w.t("site or app") else w.t("site"), if (sp.default == "vpn") w.t("direct") else w.t("through the VPN"),
  )
  Hint(newHint)
  NoteLine(s.splitNote)
  val typed = draft.typed.trim().lowercase()
  val found = sp.recent.filter { typed in it }.take(10)
  if (found.isNotEmpty()) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Key(kLabel(w.t("<span class=\"k\">Seen lately</span>{}", "")), Modifier.fillMaxWidth().padding(bottom = 2.dp))
      for (site in found) ChipBtn(site) { Client.fire("addRule", site) }
    }
  }
  if (sp.apps != null) {
    val icons by Client.appIcons.collectAsState()
    val shown = sp.apps.filter { typed in it.name.lowercase() }.take(if (typed.isNotEmpty()) 11 else 8)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Key(kLabel(w.t("<span class=\"k\">Apps</span>{}{}", "", "")), Modifier.fillMaxWidth().padding(bottom = 2.dp))
      for (a in shown) ChipBtn(a.name, icons[a.id]) { Client.fire("addRule", "app:${a.id}") }
      // last, every app: the picker, searching for what's typed
      ChipBtn(if (sp.apps.isNotEmpty()) w.t("All {} apps", sp.apps.size) else w.t("All apps"), more = true) {
        nav.picker = draft.typed.trim()
        nav.show(DialogId.APPS)
      }
    }
  }
  // Android's own VPN does apps (whole-system mode, Android's only one), and while some apps are listed for the VPN with
  // everything else direct, only they go into it
  val appRules = sp.rules.filter { it.app != null }
  val appsHint = when {
    appRules.isEmpty() -> ""
    sp.default == "direct" && appRules.any { it.via == "vpn" } && sp.rules.any { it.app == null && it.via == "vpn" } ->
      w.t("With apps listed for the VPN, only they use it: the sites listed for the VPN do too, but only in those apps.")
    else -> ""
  }
  if (appsHint.isNotEmpty()) Hint(esc(appsHint))
}

/** A chips' label (style.css .chips .k), out of its template: `<span class="k">…</span>…`. */
private fun kLabel(html: String) = plain(Regex("""<span class="k">(.*?)</span>""").find(html)?.groupValues?.get(1) ?: html)

/** A chip to add from (style.css .chip-btn): a site, an app with its icon, or every app (`more`). */
@Composable
fun ChipBtn(text: String, icon: ImageBitmap? = null, more: Boolean = false, onClick: () -> Unit) {
  val p = LocalPalette.current
  val shape = RoundedCornerShape(6.dp)
  Row(
    Modifier.heightIn(min = 40.dp).tap(6.dp, label = text, onClick = onClick)
      .background(if (more) p.subtle else p.surface, shape).border(1.dp, p.line, shape)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (icon != null) AppIcon(icon, 18.dp)
    if (more) Ico(R.drawable.ic_apps, size = 15.dp, tint = p.ink2)
    CssText(text, style = baseText().css(12f, 550, if (more) p.ink else p.ink2, lineHeight = 1.3f), maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
fun AppIcon(icon: ImageBitmap, size: Dp, modifier: Modifier = Modifier) {
  Image(icon, null, modifier.size(size), contentScale = ContentScale.Fit)
}

/**
 * The typed site's check (style.css .check): checking, then its verdict in its tone, each way's try, how it goes now,
 * and the way to send it if that's not what the verdict wants.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckBox(c: Check, s: State, draft: SplitDraft) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val narrow = LocalScreen.current.w <= 520.dp
  val r = c.result
  val verdict = r?.optString("verdict").orEmpty()
  val tone = toneColor(verdict) ?: p.ink2
  val sub = baseText().css(12.5f, 400, p.ink3)
  val mono = baseText().css(12f, 500, p.ink2).copy(fontFamily = Mono, textDirection = TextDirection.Ltr)
  val box = Modifier.fillMaxWidth().fieldsetSurface(p).semantics { liveRegion = LiveRegionMode.Polite }
    .padding(horizontal = 14.dp, vertical = 12.dp)
  if (r == null) {
    // checking: the window's template, its site and how
    val how = if (s.active != null) w.t("Directly and through the VPN") else w.t("Directly")
    val html = w.t("<span class=\"spin\"></span><div><b>Checking {}</b><span>{}: a few seconds.</span></div>", esc(c.text.ifEmpty { "…" }), how)
    val div = parseHtml(html).filterIsInstance<El>().firstOrNull { it.tag == "div" }
    Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Spinner(16.dp, p.ink2, p.line2)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (e in div?.elements.orEmpty()) {
          if (e.tag == "b") CssText(plain(e.inner), style = baseText().css(14f, 700, tone))
          else CssText(plain(e.inner), style = sub)
        }
      }
    }
    return
  }
  val site = r.optString("site")
  val now = r.optString("now")
  val offer = r.str("offer")
  val nowText = if (now == "probe") w.t("Save data sends it the way it opens.") else w.t("It {} now.", if (now == "vpn") w.t("uses the VPN") else w.t("goes direct"))
  val more = r.str("more")?.let { w.tr(it) }
  // the ways' line, from the window's template (its key)
  val template = w.t(
    "<span class=\"dot\">{}</span> <div><b>{}<span class=\"site\">{}</span></b>{} <span class=\"ways\">Directly: {} · VPN: {}</span><span>{}</span></div> {}",
    "", "", "", "", esc(w.tr(r.optString("direct"))), esc(w.tr(r.optString("vpn"))), "", "",
  )
  val ways = Regex("""<span class="ways">(.*?)</span>""", RegexOption.DOT_MATCHES_ALL).find(template)?.groupValues?.get(1)?.let(::plain).orEmpty()
  val dot = @Composable {
    Ico(verdictIcon(verdict), size = 20.dp, tint = tone)
  }
  val words = @Composable { m: Modifier ->
    Column(m, verticalArrangement = Arrangement.spacedBy(3.dp)) {
      if (narrow) {
        CssText(w.tr(r.optString("title")).orEmpty(), style = baseText().css(14f, 700, tone))
        CssText(site, Modifier.padding(top = 2.dp), style = mono)
      } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
          CssText(w.tr(r.optString("title")).orEmpty(), Modifier.weight(1f, fill = false), style = baseText().css(14f, 700, tone), maxLines = 1, overflow = TextOverflow.Ellipsis)
          CssText(site, Modifier.padding(start = 8.dp), style = mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      if (!more.isNullOrEmpty()) CssText(more, style = sub)
      // Shield blocks it here, which the check itself goes past (app.js shieldSays)
      r.str("shield")?.let { by ->
        ShieldSays(by) {
          Client.scope.launchCatching {
            if (Client.act("addBlockRule", site, "allow") == true) draft.check = c.copy(result = JSONObject(r.toString()).put("shield", JSONObject.NULL))
          }
        }
      }
      CssText(ways, style = baseText().css(11.5f, 400, p.ink2).copy(fontFamily = Mono))
      CssText(nowText, style = sub)
    }
  }
  val button = @Composable { m: Modifier ->
    if (offer != null) {
      Btn(if (offer == "vpn") w.t("Use the VPN") else w.t("Send direct"), m, height = 44.dp, padX = 12.dp, size = 12.5f, wrap = true) {
        Client.scope.launchCatching {
          if (Client.act("addRule", site, offer) == true) {
            draft.check = c.copy(result = JSONObject(r.toString()).put("now", offer).put("offer", JSONObject.NULL))
          }
        }
      }
    }
  }
  if (narrow) {
    // style.css @media max-width 520px: the words beside the dot, the button under them
    Column(box) {
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        dot()
        words(Modifier.weight(1f))
      }
      if (offer != null) button(Modifier.padding(top = 12.dp).align(Alignment.End))
    }
  } else {
    Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      dot()
      words(Modifier.weight(1f))
      button(Modifier)
    }
  }
}

/** Check's line when Shield blocks the site here (style.css .check .shield-says): why, and Let it through. */
@Composable
private fun ShieldSays(by: String, onLet: () -> Unit) {
  val w = LocalWords.current
  val ink = LocalPalette.current.rose
  val why = if (by == "rule") w.t("Shield blocks it: one of your own rules.") else w.t("Shield blocks it: it's on the {} list.", blockedBy(by))
  Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Ico(R.drawable.ic_shield, Modifier.padding(top = 1.dp), size = 15.dp, tint = ink)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      CssText(why, style = baseText().css(12.5f, 400, ink))
      InlineLink(w.t("Let it through"), onClick = onLet)
    }
  }
}

/** The rules (style.css .rules, .rule): Split tunneling's, each a site or an app, its matches and way; or none yet. */
@Composable
private fun Rules(s: State, nav: Nav, what: String) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val sp = s.split
  val icons by Client.appIcons.collectAsState()
  val empty = w.t(
    "<div class=\"empty\"><b>No {} yet</b>Everything goes {}.</div>",
    what, if (sp.default == "vpn") w.t("through the VPN") else w.t("direct"),
  )
  RuleList(sp.rules, { it.match }, empty, nav.splitFirst, "removeRule") { r, mod ->
    RuleRow(mod, way = { Via(if (r.via == "vpn") "VPN" else w.t("Direct"), r.via == "vpn", { Client.fire("toggleRule", r.match) }) }) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (r.app != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val icon = icons[r.match.removePrefix("app:")]
            if (icon != null) AppIcon(icon, 18.dp)
            else Ico(R.drawable.ic_apps, size = 18.dp, tint = p.ink3)
            CssText(r.app, Modifier.weight(1f), style = baseText().css(13f, 600), maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        } else RuleAddress(r.match, Modifier.fillMaxWidth())
        if (r.hits > 0) CssText(w.t("{} matched", r.hits), style = baseText().css(11.5f, 400, p.ink3), maxLines = 2)
      }
    }
  }
}

/** A rule's row as it's drawn: popping in (`fresh`), sliding out (`leaving`); its Remove, for a TV's remote. */
class RuleMod(val fresh: Boolean, val leaving: Boolean, val removeFocus: FocusRequester, val onRemove: () -> Unit)

/**
 * Rules (style.css .rules): each a row, new ones popping in, one removed sliding out before the core's told (`remove`);
 * none, the `empty` box. A TV's remote goes from a Remove to the next one's (the one before, for the last; `fallback`,
 * for the only one), not to wherever Compose would put it once that row's gone.
 */
@Composable
fun <T> RuleList(rules: List<T>, match: (T) -> String, empty: String, fallback: FocusRequester, remove: String, row: @Composable (T, RuleMod) -> Unit) {
  // A new rule fades in after the first drawing.
  val known = remember { mutableStateOf<Set<String>?>(null) }
  val before = known.value
  LaunchedEffect(rules) { known.value = rules.map(match).toSet() }
  val leaving = remember { mutableStateListOf<String>() }
  val tv = LocalTv.current
  val removes = remember { HashMap<String, FocusRequester>() }
  if (rules.isEmpty()) {
    Empty(empty, Modifier.padding(top = 10.dp))
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    rules.forEachIndexed { i, r ->
      val m = match(r)
      androidx.compose.runtime.key(m) {
        val mod = RuleMod(before != null && m !in before, m in leaving, removes.getOrPut(m) { FocusRequester() }) {
          if (tv) {
            val next = (rules.getOrNull(i + 1) ?: rules.getOrNull(i - 1))?.let { removes[match(it)] } ?: fallback
            runCatching { next.requestFocus() }
          }
          leaving += m
          Client.scope.launchCatching {
            delay(260)
            try {
              Client.act(remove, m)
            } finally {
              leaving -= m
            }
          }
        }
        row(r, mod)
      }
    }
  }
}

/** Isolates Latin addresses while the row follows the interface's direction. */
@Composable
fun RowScope.RuleSite(match: String) = RuleAddress(match, Modifier.weight(1f))

@Composable
private fun RuleAddress(match: String, modifier: Modifier) {
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  CssText(
    match, modifier,
    style = baseText().css(13f).copy(fontFamily = Mono, textDirection = TextDirection.Ltr, textAlign = if (rtl) TextAlign.Right else TextAlign.Left),
    maxLines = 2, overflow = TextOverflow.Ellipsis,
  )
}

@Composable
fun RuleRow(mod: RuleMod, way: @Composable () -> Unit, what: @Composable RowScope.() -> Unit) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val pop = remember { Animatable(if (mod.fresh) 0f else 1f) }
  LaunchedEffect(Unit) { if (mod.fresh) pop.keptTo(1f, tween(160)) }
  val out by keptFloatAsState(if (mod.leaving) 1f else 0f, tween(160))
  Row(
    Modifier.fillMaxWidth().graphicsLayer { alpha = pop.value * (1f - out) }
      .fieldsetSurface(p).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    what()
    way()
    Mini(R.drawable.ic_trash, w.t("Remove"), modifier = Modifier.focusRequester(mod.removeFocus), onClick = mod.onRemove)
  }
}

/** The current routing choice is also its edit control. */
@Composable
fun Via(text: String, vpn: Boolean, onClick: () -> Unit, tone: Color? = null) {
  val p = LocalPalette.current
  val accent = tone ?: if (vpn) p.mint else p.amber
  val shape = RoundedCornerShape(6.dp)
  CssText(
    text,
    Modifier.widthIn(max = 112.dp).heightIn(min = 40.dp).tap(6.dp, label = text, onClick = onClick)
      .background(accent.copy(alpha = 0.08f), shape).border(1.dp, p.line, shape)
      .padding(horizontal = 8.dp, vertical = 4.dp).wrapContentHeight(Alignment.CenterVertically),
    style = baseText().css(12f, 600, accent, lineHeight = 1.3f).copy(textAlign = TextAlign.Center),
    maxLines = 2, overflow = TextOverflow.Ellipsis,
  )
}

/** An empty list's words (style.css .rules .empty): its heading, and what to do, in a faint box. */
@Composable
fun Empty(html: String, modifier: Modifier = Modifier) {
  val p = LocalPalette.current
  val (head, rest) = Regex("<b>(.*?)</b>(.*?)</div>", RegexOption.DOT_MATCHES_ALL).find(html)?.destructured?.let { (a, b) -> a to b } ?: ("" to "")
  Column(
    modifier.fillMaxWidth().fieldsetSurface(p)
      .padding(horizontal = 16.dp, vertical = 22.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    CssText(plain(head), Modifier.padding(bottom = 4.dp), style = baseText().css(12.5f, 700, p.ink2).copy(textAlign = TextAlign.Center))
    CssText(plain(rest), style = baseText().css(12.5f, 400, p.ink3).copy(textAlign = TextAlign.Center))
  }
}

// ── The app picker ─────────────────────────────────────────────────────────────────────────────

/** `name` with where `q` is in it marked, in the fox's color (style.css .app-row mark). */
private fun marked(name: String, q: String, fox: Color) = buildAnnotatedString {
  val i = if (q.isNotEmpty()) name.lowercase().indexOf(q) else -1
  if (i < 0) append(name)
  else {
    append(name.substring(0, i))
    withStyle(SpanStyle(color = fox)) { append(name.substring(i, i + q.length)) }
    append(name.substring(i + q.length))
  }
}

/** The apps that have what's searched for, those starting with it first; by package too (app.js pickerApps). */
private fun pickerApps(all: List<App>, q: String): List<App> {
  if (q.isEmpty()) return all
  val has = all.filter { it.name.lowercase().contains(q) || (it.id != it.name && it.id.lowercase().contains(q)) }
  return has.filter { it.name.lowercase().startsWith(q) } + has.filter { !it.name.lowercase().startsWith(q) }
}

/** The app picker (index.html #apps-modal): every app, found by name; the one picked goes the other way from the rest. */
@Composable
fun ColumnScope.Picker(s: State, nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val tv = LocalTv.current
  val sp = s.split
  val icons by Client.appIcons.collectAsState()
  val typed = nav.picker.trim()
  val q = typed.lowercase()
  val all = sp.apps.orEmpty()
  val found = remember(all, q) { pickerApps(all, q) }
  val way = if (sp.default == "vpn") w.t("Direct") else "VPN"
  fun pick(id: String) = Client.scope.launchCatching { if (Client.act("addRule", "app:$id") == true) nav.hide(DialogId.APPS) }
  val n = all.size
  val count = if (sp.appsLoading && n == 0) w.t("Looking for apps…")
  else w.t("{} app{}{}", n, if (n == 1) "" else "s", if (q.isNotEmpty()) w.t(" · {} found", found.size) else "")
  Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f)) {
      CssText(w.t("Pick an app"), style = baseText().css(20f, 760, lineHeight = 1.25f))
      CssText(count, Modifier.padding(top = 2.dp), style = baseText().css(12.5f, 400, p.ink3), maxLines = 1)
    }
    IconBtn(R.drawable.ic_close, w.t("Close")) { nav.hide(DialogId.APPS) }
  }
  TextBox(
    nav.picker, { nav.picker = it }, w.t("Search apps"), Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
    icon = R.drawable.ic_search, height = 44.dp, size = 15f, ime = ImeAction.Go,
    onAction = {
      // Enter picks the first one found, or adds what's typed
      found.firstOrNull()?.let { pick(it.id) } ?: run { if (sp.canTypeApp && typed.isNotEmpty()) pick(typed) }
    },
  )
  val list = rememberLazyListState()
  val first = remember { FocusRequester() }
  // a TV's remote starts in the list (↑ to the field), as the window's
  LaunchedEffect(Unit) {
    if (!tv) return@LaunchedEffect
    delay(120)
    runCatching { first.requestFocus() }
  }
  Box(Modifier.weight(1f).fillMaxWidth().bleed(6.dp)) {
    if (found.isEmpty()) {
      Column(Modifier.align(Alignment.Center).padding(horizontal = 18.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val (head, rest) = when {
          sp.appsLoading -> w.t("<div class=\"empty\"><b>Looking for apps…</b></div>") to ""
          q.isNotEmpty() -> w.t("<div class=\"empty\"><b>No app has “{}”</b>{}</div>", esc(typed), "") to
            (if (sp.canTypeApp) "typed" else w.t("Only apps with an icon in the launcher are here."))
          else -> w.t("<div class=\"empty\"><b>No apps found</b>{}</div>", "") to (if (sp.canTypeApp) w.t("Type an app's name to add it.") else "")
        }
        val b = Regex("<b>(.*?)</b>", RegexOption.DOT_MATCHES_ALL).find(head)?.groupValues?.get(1).orEmpty()
        CssText(plain(b), Modifier.padding(bottom = 4.dp), style = baseText().css(13f, 700, p.ink2).copy(textAlign = TextAlign.Center))
        if (rest == "typed") {
          val html = w.t(
            "Not running now? Add it by its name.<br><button type=\"button\" class=\"btn\" data-pick-typed>{}Add “{}”</button>",
            "", esc(typed.take(40)),
          )
          val words = html.substringBefore("<br>")
          val label = plain(html.substringAfter("<br>"))
          CssText(plain(words), style = baseText().css(13f, 400, p.ink3).copy(textAlign = TextAlign.Center))
          Btn(label, Modifier.padding(top = 14.dp), icon = R.drawable.ic_plus) { pick(typed) }
        } else if (rest.isNotEmpty()) CssText(rest, style = baseText().css(13f, 400, p.ink3).copy(textAlign = TextAlign.Center))
      }
    } else {
      LazyColumn(
        Modifier.fillMaxWidth().focusProperties { canFocus = false },
        state = list,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        items(found.size, key = { found[it].id }) { i ->
          val a = found[i]
          AppRow(a, icons[a.id], q, way, if (i == 0) Modifier.focusRequester(first) else Modifier) { pick(a.id) }
        }
      }
    }
  }
  val hint = s.splitNote?.let { esc(it.text) }
    ?: w.t("The app you pick goes <b>{}</b>: the other way from the rest.", if (sp.default == "vpn") w.t("direct") else w.t("through the VPN"))
  Hint(hint, Modifier.padding(horizontal = 4.dp), size = 12f, color = toneColor(s.splitNote?.tone))
}

/** An app in the picker (style.css .app-row): its icon (or its first letter), its name and package, where it goes. */
@Composable
private fun AppRow(a: App, icon: ImageBitmap?, q: String, way: String, modifier: Modifier, onClick: () -> Unit) {
  val p = LocalPalette.current
  val tv = LocalTv.current
  val shape = RoundedCornerShape(8.dp)
  var focused by remember { mutableStateOf(false) }
  Row(
    modifier.fillMaxWidth().heightIn(min = 48.dp)
      .onFocusChanged { focused = it.hasFocus }
      .tap(8.dp, label = a.name, onClick = onClick)
      .background(if (focused && tv) p.subtle else p.surface, shape)
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (icon != null) AppIcon(icon, 30.dp)
    else {
      Box(Modifier.size(30.dp).background(p.subtle, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
        CssText(a.name.take(1).uppercase(), style = baseText().css(13f, 700, p.ink2, lineHeight = 1.2f))
      }
    }
    Column(Modifier.weight(1f)) {
      CssText(marked(a.name, q, p.fox), style = baseText().css(14f, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (a.id != a.name) {
        CssText(marked(a.id, q, p.fox), style = baseText().css(11.5f, 500, p.ink3).copy(textDirection = TextDirection.Ltr), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    // a finger: where it goes always shows (no hover); a remote: on the one focused
    if (!tv || focused) {
      val pill = RoundedCornerShape(6.dp)
      CssText(way, Modifier.background(p.subtle, pill).border(1.dp, p.line, pill).padding(horizontal = 9.dp, vertical = 3.dp), style = baseText().css(11f, 700, p.ink3, lineHeight = 1.2f), maxLines = 1)
    }
  }
}
