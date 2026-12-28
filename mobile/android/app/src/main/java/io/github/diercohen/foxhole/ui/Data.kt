package io.github.diercohen.foxhole.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.diercohen.foxhole.R
import kotlinx.coroutines.delay
import org.json.JSONObject

// The Data sheet (index.html #sheet-data, app.js drawData): the month's data left, and the sites that spent the VPN's,
// asked of the core every 2 s while it's open (controller.js traffic), as the counts climb while sites load.

/** A site in the list (controller.js traffic): its VPN data, and what can be done with it. */
@Immutable
data class SiteUse(val site: String, val vpn: Double, val size: String, val rule: String?, val stuck: Boolean, val hidden: Boolean)

/**
 * The core's answer: Usage monitor ("on", "paused" till Foxhole restarts, "off" for good), since when, what went
 * direct, whether "Send direct" makes sense, how many are hidden, the sites (none, not on).
 */
@Immutable
data class Traffic(val counting: String, val since: String, val direct: String, val canSend: Boolean, val hidden: Int, val sites: List<SiteUse>) {
  val on get() = counting == "on"

  companion object {
    fun of(o: JSONObject) = Traffic(
      o.optString("counting", "on"),
      o.optString("since"),
      o.optString("direct"),
      o.optBoolean("canSend"),
      o.optInt("hidden"),
      o.optJSONArray("sites")?.let { a ->
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i) }.map {
          SiteUse(it.optString("site"), it.optDouble("vpn", 0.0), it.optString("size"), it.str("rule"), it.optBoolean("stuck"), it.optBoolean("hidden"))
        }
      } ?: emptyList(),
    )
  }
}

/** The sheet. */
@Composable
fun ColumnScope.Data(s: State, nav: Nav) {
  val p = LocalPalette.current
  val w = LocalWords.current
  SheetHead(R.drawable.ic_chart, w.t("Data"), w.t("This month's VPN data, and the sites that spend it."), nav)
  // the switch is off each time the sheet opens; `ask` asks again at once, after a change (nav.counted: Count's dialog's)
  var showHidden by remember(nav.opened) { mutableStateOf(false) }
  var ask by remember { mutableIntStateOf(0) }
  var tf by remember(nav.opened) { mutableStateOf<Traffic?>(null) }
  LaunchedEffect(nav.opened, showHidden, ask, nav.counted) {
    while (true) {
      runCatching { (Client.act("traffic", showHidden) as? JSONObject)?.let { tf = Traffic.of(it) } }
      delay(2000)
    }
  }
  fun then(name: String, vararg args: Any?) = Client.scope.launchCatching {
    Client.act(name, *args)
    ask++
  }
  SheetBody {
    val u = s.usage
    // ── what's left, and how fast it goes
    Group {
      Left(
        when {
          u == null -> w.t("Not known yet <small>till connected</small>")
          u.unlimited -> w.t("Unlimited")
          else -> w.t("{} left <small>of {}{}</small>", esc(u.left), esc(u.max), if (u.reset != null) w.t(" · resets {}", esc(u.reset)) else "")
        },
      )
      val pace = when {
        u?.runsOut != null && tf?.on == false -> w.t("At this rate it runs out around {}.", u.runsOut) // no list below
        u?.runsOut != null -> w.t("At this rate it runs out around {}: send big sites direct below.", u.runsOut)
        u?.reset != null -> w.t("At this rate it lasts till it resets.")
        else -> ""
      }
      // an empty hint is still there, as the window's empty div: the group's gap stays
      if (pace.isNotEmpty()) CssText(pace, style = baseText().css(12.5f, 400, if (u?.runsOut != null) p.amber else p.ink3))
    }
    // ── the sites, while they're counted
    if (tf?.on != false) Group {
      Label(w.t("Through the VPN"), tf?.let { w.t("since {}", w.tr(it.since) ?: it.since) } ?: "")
      val t = tf
      if (t != null) {
        if (t.sites.isEmpty()) Empty(w.t("""<div class="empty"><b>Nothing through the VPN yet</b>Sites show here as they load.</div>"""), Modifier.padding(top = 10.dp))
        else Column {
          val top = t.sites.first().vpn.takeIf { it > 0 } ?: 1.0
          for (x in t.sites) key(x.site) {
            SiteRow(x, top, t.canSend, direct = { then("addRule", x.site) }, hide = { then("hideSite", x.site, !x.hidden) })
          }
        }
      }
      if (t != null && t.direct.isNotEmpty()) Hint(w.t("Direct this month: {}, none of it the VPN's data.", t.direct))
    }
    // ── the hidden ones, when there are
    if (tf?.on == true && (tf!!.hidden > 0 || showHidden)) Group {
      SwitchLine(
        { IconLabel(R.drawable.ic_eye, w.t("Show hidden sites")) },
        w.t("Hidden: {}", tf!!.hidden), showHidden, w.t("Show hidden sites"),
      ) { showHidden = !showHidden }
    }
    // ── Usage monitor: off asks till when (CountDialog), on is at once
    tf?.let { t ->
      Group {
        SwitchLine(
          { IconLabel(R.drawable.ic_chart, w.t("Usage monitor")) },
          when (t.counting) {
            "on" -> page("Which sites spend the VPN's data, kept on this computer for the month.")
            "paused" -> w.t("Paused till Mardas Cloak restarts.")
            else -> w.t("Off: Mardas Cloak keeps no list of the sites.")
          },
          t.on, w.t("Usage monitor"),
        ) { if (t.on) nav.show(DialogId.COUNT) else then("setCounting", "on") }
      }
    }
    // .fine: under the groups, 16 px down; the list's, so not while it's not counted
    if (tf?.on != false) CssText(
      page("Counted by Mardas Cloak on this computer, the sites' own data only. Your other devices on this account spend the same month's data."),
      Modifier.padding(top = 16.dp),
      style = baseText().css(12f, 400, p.ink3, lineHeight = 1.55f),
    )
  }
}

/** The data left (style.css .data-left): big, what's in its <small> small and grey. */
@Composable
private fun Left(html: String) {
  val p = LocalPalette.current
  val m = Regex("(.*?)<small>(.*?)</small>(.*)", RegexOption.DOT_MATCHES_ALL).find(html)
  val text = buildAnnotatedString {
    if (m == null) append(plain(html))
    else {
      append(plain(m.groupValues[1]))
      withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight(500), color = p.ink3, letterSpacing = 0.em)) { append(plain(m.groupValues[2])) }
      append(plain(m.groupValues[3]))
    }
  }
  CssText(text, style = baseText().css(22f, 700, p.ink).copy(letterSpacing = (-0.01).em))
}

/** The domain and byte count have their own row above the routing controls. */
@Composable
private fun SiteRow(x: SiteUse, top: Double, canSend: Boolean, direct: () -> Unit, hide: () -> Unit) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val text = if (x.hidden) p.ink3 else p.ink
  val share = (x.vpn / top).coerceIn(0.0, 1.0).toFloat()
  Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
      CssText(
        x.site, Modifier.weight(1f),
        style = baseText().css(13f, 500, text).copy(fontFamily = Mono, textDirection = TextDirection.Ltr),
        maxLines = 3, overflow = TextOverflow.Ellipsis,
      )
      CssText(
        x.size, Modifier.widthIn(max = 92.dp),
        style = baseText().css(12.5f, 500, p.ink2).copy(fontFamily = Mono, textDirection = TextDirection.Ltr, textAlign = TextAlign.End),
      )
    }
    Row(
      Modifier.fillMaxWidth().padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line2)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(if (x.hidden) p.ink4 else p.violet))
      }
      when {
        x.rule == "direct" -> Tag(plain(w.t("""<span class="tag-direct">Direct now</span>""")))
        canSend && x.rule == null && !x.stuck -> {
          val html = w.t("""<button class="btn" data-direct="{}" title="New connections to it skip the VPN">Send direct</button>""", esc(x.site))
          val b = findEl(html) { it.tag == "button" }
          Btn(plain(html), Modifier.widthIn(max = 146.dp), padX = 9.dp, size = 12f, wrap = true, label = b?.get("title") ?: plain(html), onClick = direct)
        }
        x.stuck -> Tag(w.t("Blocked here"))
      }
      IconBtn(
        if (x.hidden) R.drawable.ic_eye else R.drawable.ic_eye_off,
        if (x.hidden) w.t("Show it in this list again") else w.t("Hide it from this list"),
        onClick = hide,
      )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
  }
}

/** A word in the action's place (style.css .site-row .tag-direct): amber. */
@Composable
private fun Tag(text: String) {
  CssText(text, Modifier.padding(horizontal = 6.dp), style = baseText().css(12f, 400, LocalPalette.current.amber), maxLines = 1)
}

/**
 * Usage monitor turned off (#count-modal): till Foxhole restarts, or always, which forgets the month's list too;
 * Keep it on, as Back, leaves it on.
 */
@Composable
fun ColumnScope.CountDialog(nav: Nav) {
  val w = LocalWords.current
  val text = blockText(BlockLook.DIALOG, null).copy(textAlign = TextAlign.Center)
  fun off(how: String) {
    nav.hide(DialogId.COUNT)
    Client.scope.launchCatching {
      Client.act("setCounting", how)
      nav.counted++
    }
  }
  LockOrb(R.drawable.ic_chart)
  Title(w.t("Turn off the usage monitor?"), BlockLook.DIALOG)
  CssText(page("Mardas Cloak stops counting which sites spend the VPN's data on this computer. Data left still shows: it's Mozilla's own count."), style = text)
  CssText(w.t("Always also forgets this month's list. You can turn it back on here any time."), style = text)
  WrapActions(
    { Btn(w.t("Till Mardas Cloak restarts"), it) { off("paused") } },
    { Btn(w.t("Always"), it, primary = true) { off("off") } },
  )
  LinkPill(w.t("Keep it on")) { nav.hide(DialogId.COUNT) }
}
