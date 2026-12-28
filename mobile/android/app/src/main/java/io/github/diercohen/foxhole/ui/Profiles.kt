package io.github.diercohen.foxhole.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.diercohen.foxhole.R
import java.math.BigDecimal
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.json.JSONObject

@Immutable data class Balance(val remaining: Long, val total: Long, val estimate: Boolean, val manual: Boolean) {
  val fraction get() = (remaining.toFloat() / total.coerceAtLeast(1)).coerceIn(0f,1f)
  fun display(): String {
    val (unit, scale) = when {
      remaining >= 1000000000000 -> "TB" to 12
      remaining >= 1000000000 -> "GB" to 9
      remaining >= 1000000 -> "MB" to 6
      remaining >= 1000 -> "KB" to 3
      else -> "B" to 0
    }
    return (if (estimate) "≈ " else "") + BigDecimal.valueOf(remaining,scale).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " " + unit
  }
}
@Immutable data class Profile(val id:String, val name:String, val source:String, val protocol:String, val ms:Int?, val balance:Balance?, val updated:Long,
    val engine:String = "", val network:String = "", val security:String = "", val available:Boolean = true,
    val metrics:Quality? = null, val subscription:Subscription? = null) {
  val latency get() = if ((metrics?.attempts ?: 0) > 0) metrics?.delay ?: -1 else ms
  companion object {
    fun parse(o:JSONObject) = Profile(o.str("code") ?: o.getString("id"), o.optString("name"), o.optString("source"), o.optString("protocol"),
      if (o.has("ms")) o.optInt("ms",-1) else null,
      o.obj("quota")?.let { Balance(it.getLong("remaining"), it.getLong("total"), it.optBoolean("estimated"), it.optBoolean("manual")) },
      o.optLong("updated"),o.optString("engine"),o.optString("network"),o.optString("security"),o.optBoolean("available",true),
      o.obj("metrics")?.let(Quality::parse), if (o.has("id")) Subscription.parse(o) else null)
  }
}
@Immutable data class Profiles(val rows:List<Profile>, val feeds:List<Profile>, val testing:Boolean, val busy:Boolean, val locked:Boolean, val stopped:Boolean, val probing:String? = null) {
  companion object {
    fun parse(o:JSONObject): Profiles {
      val c = o.obj("configs") ?: JSONObject()
      return Profiles(c.optJSONArray("rows").map(Profile::parse), c.optJSONArray("feeds").map(Profile::parse),
        c.optBoolean("testing"),c.optBoolean("busy"),c.optBoolean("locked") || c.optBoolean("saveFailed"),o.optBoolean("configStopped"),c.str("probing"))
    }
  }
}

private val labels = mapOf(
 "details" to listOf("Connection details","جزئیات اتصال","Сведения о подключении"),
 "file" to listOf("Open file","انتخاب فایل","Открыть файл"),
 "probe" to listOf("Test via tunnel","آزمون از داخل تونل","Проверить через туннель"),
 "speed" to listOf("Test speed & UDP","آزمون سرعت و UDP","Скорость и UDP"),
 "cancelProbe" to listOf("Stop test","توقف آزمون","Остановить тест"),
 "probeFailed" to listOf("Tunnel test failed","آزمون تونل ناموفق بود","Ошибка проверки туннеля"),
 "cancelled" to listOf("Test stopped","آزمون متوقف شد","Проверка остановлена"),
 "activeOnly" to listOf("Test the connected server while VPN mode is on.","در حالت VPN فقط سرور متصل را آزمایش کنید.","В режиме VPN проверяйте подключённый сервер."),
 "notice" to listOf("Tests use Cloudflare via this tunnel. Speed adds 320 KiB of payload and 5 DNS queries to 1.1.1.1. Rates are estimates.","آزمون از طریق این تونل به Cloudflare متصل می‌شود. آزمون سرعت ۳۲۰ کیبی‌بایت داده و ۵ درخواست DNS به 1.1.1.1 اضافه می‌کند. سرعت تقریبی است.","Тесты через туннель используют Cloudflare. Тест скорости добавляет 320 КиБ данных и 5 запросов DNS к 1.1.1.1. Скорость приблизительная."),
 "unavailable" to listOf("Engine missing","موتور نصب نیست","Нет движка"),
 "expiry" to listOf("Expires","انقضا","Истекает"),
 "expired" to listOf("Expired","منقضی شده","Истёк"),
 "autoOn" to listOf("Enable auto-refresh","فعال کردن به‌روزرسانی خودکار","Включить автообновление"),
 "autoOff" to listOf("Disable auto-refresh","توقف به‌روزرسانی خودکار","Отключить автообновление"),
 "interval" to listOf("Refresh interval","فاصلهٔ به‌روزرسانی","Интервал обновления"),
 "hour" to listOf("h","ساعت","ч"),
 "day" to listOf("d","روز","дн."),
 "updated" to listOf("Last update","آخرین به‌روزرسانی","Обновлено"),
 "total" to listOf("Total","حجم کل","Всего"),
 "up" to listOf("Upload","ارسال","Отправка"),
 "down" to listOf("Download","دریافت","Загрузка"),
 "exit" to listOf("Exit IP","آی‌پی خروجی","Внешний IP"),
 "jitter" to listOf("Jitter","نوسان تأخیر","Джиттер"),
 "udpLoss" to listOf("UDP unanswered","UDP بی‌پاسخ","Без ответа UDP"),
 "tested" to listOf("Last test","آخرین آزمون","Проверено"),
 "startup" to listOf("Startup","راه‌اندازی","Запуск"),
 "engine" to listOf("Engine","موتور","Движок"),
 "unknown" to listOf("Unknown","نامشخص","Неизвестно"),
 "format" to listOf("Format","قالب","Формат"),
 "hint" to listOf("Links, Base64, Clash YAML, sing-box or Xray JSON, WireGuard, OpenVPN","لینک‌، Base64، فایل‌های Clash، ‏sing-box، ‏Xray، ‏WireGuard و OpenVPN","Ссылки, Base64, Clash YAML, sing-box или Xray JSON, WireGuard, OpenVPN"),
 "preview" to listOf("Preview","پیش‌نمایش","Предпросмотр"),
 "ready" to listOf("Engine installed","موتور آماده","Движок установлен"),
 "skipped" to listOf("Skipped","رد شد","Пропущено"),
 "mine" to listOf("My configs","کانفیگ‌های من","Мои конфиги"),
 "add" to listOf("Add config or subscription","افزودن کانفیگ یا اشتراک","Добавить конфиг или подписку"),
 "address" to listOf("Paste link","لینک را وارد کنید","Вставьте ссылку"),
 "alias" to listOf("Name (optional)","نام اختیاری","Название (необязательно)"),
 "personal" to listOf("Personal","شخصی","Личные"),
 "subs" to listOf("Subscriptions","اشتراک‌ها","Подписки"),
 "ping" to listOf("Check TCP latency","سنجش تأخیر TCP","Проверить задержку TCP"),
 "search" to listOf("Search configs or protocols","جست‌وجوی نام یا پروتکل","Поиск по имени или протоколу"),
 "all" to listOf("All","همه","Все"),
 "none" to listOf("No matching configs","کانفیگی پیدا نشد","Нет совпадений"),
 "options" to listOf("Manage","مدیریت","Управление"),
 "expand" to listOf("Expand all","باز کردن همه","Развернуть все"),
 "collapse" to listOf("Collapse all","بستن همه","Свернуть все"),
 "refresh" to listOf("Update subscription","به‌روزرسانی اشتراک","Обновить подписку"),
 "fast" to listOf("Fastest first","سریع‌ترین در ابتدا","Сначала быстрые"),
 "remove" to listOf("Remove","حذف","Удалить"),
 "confirm" to listOf("Confirm removal","تأیید حذف","Подтвердить удаление"),
 "balance" to listOf("Remaining data (GB)","حجم باقی‌مانده (GB)","Остаток (ГБ)"),
 "estimate" to listOf("≈ Estimated on this device. Clear to remove.","≈ تخمین مصرف این دستگاه. برای حذف مقدار را پاک کنید.","≈ Оценка на этом устройстве. Очистите для удаления."),
 "stopped" to listOf("Config stopped","اتصال متوقف شد","Соединение остановлено"),
 "retry" to listOf("Pick a config to reconnect","برای اتصال دوباره کانفیگ انتخاب کنید","Выберите конфиг для переподключения"),
 "active" to listOf("Disconnect this server first","ابتدا این سرور را قطع کنید","Сначала отключите этот сервер"),
 "storage" to listOf("Secure storage unavailable","ذخیره‌سازی امن در دسترس نیست","Защищённое хранилище недоступно"),
 "network" to listOf("Could not load subscription. Try with a working config.","دریافت نشد. با کانفیگ فعال دوباره امتحان کنید.","Не удалось загрузить. Попробуйте через активный конфиг."),
 "duplicate" to listOf("Already saved","قبلاً ذخیره شده","Уже сохранено"),
 "amount" to listOf("Enter a valid amount in GB","عدد معتبری به گیگابایت وارد کنید","Введите объём в ГБ"),
 "url" to listOf("Enter a valid HTTPS subscription URL","نشانی معتبر HTTPS اشتراک را وارد کنید","Введите адрес подписки HTTPS"),
 "busy" to listOf("Saving…","در حال ذخیره…","Сохранение…"),
 "limit" to listOf("Import limited to 1,000 configs and 2 MB","حداکثر ۱۰۰۰ کانفیگ و ۲ مگابایت در هر بار ورود","До 1000 конфигов и 2 МБ за один импорт"),
 "invalid" to listOf("Invalid or unsupported input","ورودی نامعتبر یا پشتیبانی‌نشده","Неверный или неподдерживаемый ввод"),
 "save" to listOf("Save","ذخیره","Сохранить")
)
fun Words.profile(key:String) = labels.getValue(if (key in labels) key else "invalid")[when(lang) { "fa" -> 1; "ru" -> 2; else -> 0 }]

@Composable
fun ColumnScope.ProfilesPanel(s:State, nav:Nav) {
  val c = s.profiles
  val w = LocalWords.current
  val p = LocalPalette.current
  val scope = rememberCoroutineScope()
  val prefs = LocalContext.current.getSharedPreferences("profiles",0)
  var closed by remember { mutableStateOf(prefs.getStringSet("fold", emptySet()).orEmpty().toSet()) }
  fun fold(ids:Set<String>) { closed = ids; prefs.edit().putStringSet("fold",ids).apply() }
  var tab by remember { mutableIntStateOf(nav.profileTab) }
  SideEffect { nav.profileTab = tab }
  var search by remember { mutableStateOf("") }
  var fast by remember { mutableStateOf(false) }
  var form by remember { mutableStateOf("") }
  var selection by remember { mutableStateOf<Profile?>(null) }
  var link by remember { mutableStateOf("") }
  var title by remember { mutableStateOf("") }
  var error by remember { mutableStateOf("") }
  var preview by remember(link) { mutableStateOf("") }
  var saving by remember { mutableStateOf(false) }
  fun edit(mode:String, item:Profile? = null) {
    form = mode
    selection = item
    title = item?.name.orEmpty()
    link = if (mode == "balance") item?.balance?.let { BigDecimal.valueOf(it.remaining,9).stripTrailingZeros().toPlainString() }.orEmpty() else ""
    error = ""
  }
  fun apply(op:String, value:String, name:String = "") {
    if (saving) return
    saving = true
    scope.launch {
      try {
        val result = Client.act("config",op,value,name) as JSONObject
        val reason = result.err("error")
        if (reason == null) {
          if (op == "preview") {
            if (link == value) preview = listOfNotNull(
              result.str("format"), result.optJSONArray("protocols")?.join(", ")?.replace("\"",""),
              w.profile("ready") + " " + result.optInt("ready"),
              result.optInt("missing").takeIf { it > 0 }?.let { w.profile("unavailable") + " " + it },
              result.optInt("skipped").takeIf { it > 0 }?.let { w.profile("skipped") + " " + it },
              result.obj("quota")?.let { w.t("{} left",Balance(it.getLong("remaining"),it.getLong("total"),false,false).display()) },
              result.str("expires")?.toLongOrNull()?.let { w.profile("expiry") + " " + DateFormat.getDateInstance().format(Date(it)) }
            ).joinToString(" · ")
            error = ""
            return@launch
          }
          if (op == "add") { tab = 0; search = "" }
          if (op !in listOf("diagnose","speed","auto")) edit("") else error = ""
        } else error = w.profile(reason)
      } catch (_: Exception) { error = w.profile("invalid") }
      finally { saving = false }
    }
  }
  Column(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.ime).padding(horizontal=16.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
      Line(w.profile("mine"),baseText().css(18f,720),Modifier.weight(1f))
      if (form.isEmpty()) {
        IconBtn(R.drawable.ic_refresh,w.profile("ping"),active=c.testing) { if (!c.testing) Client.fire("config","ping","") }
        IconBtn(R.drawable.ic_plus,w.profile("add")) { edit("add") }
      }
      IconBtn(R.drawable.ic_close,w.t("Close")) { if (form.isEmpty()) nav.close() else if (!saving) edit("") }
    }
    if (c.locked) Hint(w.profile("storage"),color=p.rose)
    if (form.isNotEmpty()) {
      val item = selection?.let { entry -> c.rows.find { it.id == entry.id } ?: c.feeds.find { it.id == entry.id } ?: entry }
      LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
          Label(if (item == null) w.profile("add") else item.name)
        }
        if (form == "add" || form == "manage") {
          item { TextBox(title,{title=it.take(100)},w.profile("alias"),Modifier.fillMaxWidth()) }
          if (item == null) item {
            if (link.length > 4096 || link.contains('\n')) {
              Btn(w.t("Close") + " · " + link.length, Modifier.fillMaxWidth(), enabled=!saving) { link = "" }
            } else TextBox(link,{link=it},w.profile("address"),Modifier.fillMaxWidth(),latin=true,hidden=true,keys=KeyboardType.Password)
            Hint(w.profile("hint"))
            ProfileImport(!saving, { link = it; error = "" }, { error = w.profile(it) })
            Btn(w.profile("preview"), Modifier.fillMaxWidth(), enabled=!saving && link.isNotBlank()) { apply("preview", link) }
            if (preview.isNotEmpty()) Line(preview,baseText().css(13f,500,p.ink2),maxLines=8)
          }
          item {
            Btn(if (saving) "…" else w.profile("save"),Modifier.fillMaxWidth(),primary=true,enabled=!saving && (if (item == null) link.isNotBlank() else title.isNotBlank())) {
              if (item == null) apply("add",link,title) else apply("rename",item.id,title)
            }
          }
          if (item != null) {
            item {
              val owner = if (item.subscription != null) item else c.feeds.find { it.id == item.source }
              ProfileDetails(item,owner,c.probing,!saving) { op ->
                apply(op,item.id,if (op == "auto" && item.subscription?.auto != true) "on" else "off")
              }
            }
            if (item.protocol.isEmpty()) item { Btn(w.profile("refresh"),Modifier.fillMaxWidth(),icon=R.drawable.ic_refresh, enabled=!saving) { apply("refresh",item.id) } }
            if (item.network !in listOf("udp","quic")) item { Btn(w.profile("ping"),Modifier.fillMaxWidth(),icon=R.drawable.ic_bolt,enabled=!saving) { Client.fire("config","ping",item.id); edit("") } }
            if (item.source.isEmpty()) {
              if (item.balance?.manual != false) item { Btn(w.profile("balance"),Modifier.fillMaxWidth(),enabled=!saving) { edit("balance",item) } }
              item { Btn(w.profile("remove"),Modifier.fillMaxWidth(),icon=R.drawable.ic_trash,ink=p.rose,enabled=!saving) { edit("confirm",item) } }
            } else item { Btn(w.profile("subs"),Modifier.fillMaxWidth()) { tab=2; search=""; fold(closed-item.source); edit("") } }
          }
        } else if (item != null && form == "confirm") {
          item { Btn(w.profile("confirm"),Modifier.fillMaxWidth(),ink=p.rose,enabled=!saving) { apply("remove",item.id) } }
        } else if (item != null) {
          item { TextBox(link,{link=it},w.profile("balance"),Modifier.fillMaxWidth(),keys=KeyboardType.Decimal); Hint(w.profile("estimate")) }
          item { Btn(w.profile("save"),Modifier.fillMaxWidth(),primary=true,enabled=!saving) {
            val bytes = runCatching { BigDecimal(link.trim().replace('٫','.').replace(',','.')).movePointRight(9).longValueExact() }.getOrNull()
            if (link.isBlank()) apply("quota",item.id)
            else if (bytes == null || bytes < 0 || bytes > 9007199254740991L) error = w.profile("invalid")
            else apply("quota",item.id,bytes.toString())
          } }
        }
        if (error.isNotEmpty()) item { Hint(error,color=p.rose) }
      }
      return@Column
    }
    Btn(w.t("Locations"),Modifier.fillMaxWidth(), icon=R.drawable.ic_globe) { nav.profiles = false }
    if (c.rows.isEmpty()) {
      Btn(w.profile("add"),Modifier.fillMaxWidth(),primary=true,icon=R.drawable.ic_plus) { edit("add") }
      return@Column
    }
    TextBox(search,{ search=it },w.profile("search"),Modifier.fillMaxWidth(),icon=R.drawable.ic_search)
    Seg(listOf("all","personal","subs").map { null to w.profile(it) },tab,{tab=it},Modifier.fillMaxWidth(),fill=true,padX=4.dp,size=12f)
    val query = searchKey(search)
    val sources = c.feeds.associateBy { it.id }
    val visible = c.rows.filter { row ->
      (tab == 0 || (row.source.isEmpty() == (tab == 1))) &&
        (query.isEmpty() || searchKey(row.name + row.protocol + (sources[row.source]?.name ?: w.profile("personal"))).contains(query))
    }.let { if (!fast) it else it.sortedBy { r -> r.latency?.takeIf { it > 0 } ?: Int.MAX_VALUE } }
    if (visible.size > 1) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
      if (tab == 2 && c.feeds.size > 1 && query.isEmpty()) {
        val open = c.feeds.any { it.id !in closed }
        Btn(w.profile(if (open) "collapse" else "expand"),Modifier.weight(1f),size=12f,height=38.dp,padX=6.dp) {
          fold(if (open) sources.keys else emptySet())
        }
      }
      Btn(w.profile("fast"),Modifier.weight(1f),icon=R.drawable.ic_bolt,size=12f,height=38.dp,padX=6.dp,ink=if (fast) p.violet else p.ink2) { fast = !fast }
    }
    if (visible.isEmpty()) Hint(w.profile("none"))
    val groups = visible.groupBy { it.source }
    val pick: (Profile) -> Unit = { if (!s.busy) { nav.close(); Client.fire("connect",it.id) } }
    val manage: (Profile) -> Unit = { edit("manage",it) }
    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
      if (tab == 2) {
        for (feed in c.feeds) {
          val rows = groups[feed.id] ?: continue
          val expanded = query.isNotEmpty() || feed.id !in closed
          item(key=feed.id) {
            val shape = RoundedCornerShape(10.dp)
            Row(Modifier.fillMaxWidth().border(1.dp, if (rows.any { it.id == s.active }) p.violet else p.line2,shape).padding(end=4.dp),verticalAlignment=Alignment.CenterVertically) {
              Row(Modifier.weight(1f).tap(10.dp,enabled=query.isEmpty()) { fold(if (expanded) closed+feed.id else closed-feed.id) }.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                Ico(R.drawable.ic_chevron, Modifier.rotate(if (expanded) 90f else if (w.lang=="fa") 180f else 0f), tint=p.ink3)
                Column(Modifier.weight(1f).padding(start=6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                  Line(feed.name+" · "+rows.size,baseText().css(14f,650))
                  val q = feed.balance
                  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    if (q != null) Line(w.t("{} left",q.display()),baseText().css(12f,550,if (q.fraction < .1f) p.rose else p.ink2),Modifier.weight(1f))
                    Line(DateFormat.getDateInstance(DateFormat.SHORT).format(Date(feed.updated)),baseText().css(11f,450,p.ink3))
                  }
                  feed.subscription?.takeIf { it.expires > 0 }?.let {
                    Line(w.profile("expiry") + " · " + it.expiry(w), baseText().css(12f,500,if (it.expires <= System.currentTimeMillis()) p.rose else p.ink2))
                  }
                  if (q != null) Box(Modifier.fillMaxWidth().height(3.dp).background(p.line2)) {
                    Box(Modifier.fillMaxWidth(q.fraction).height(3.dp).background(if (q.fraction < .1f) p.rose else p.violet))
                  }
                }
              }
              IconBtn(R.drawable.ic_sliders,w.profile("options"),size=40.dp) { manage(feed) }
            }
          }
          if (expanded) items(rows,key={it.id}) { ProfileLine(it,feed.name,s,pick,manage) }
        }
      } else items(visible,key={it.id}) { ProfileLine(it,sources[it.source]?.name ?: w.profile("personal"),s,pick,manage) }
    }
  }
}

@Composable
private fun ProfileLine(row:Profile, source:String, s:State, pick:(Profile)->Unit, manage:(Profile)->Unit) {
  val p = LocalPalette.current
  val w = LocalWords.current
  val active = row.id == s.active && !s.profiles.stopped
  Row(Modifier.fillMaxWidth().background(if (active) p.selected else p.bg,RoundedCornerShape(10.dp)).padding(end=4.dp),verticalAlignment=Alignment.CenterVertically) {
    Row(Modifier.weight(1f).tap(10.dp,enabled=!s.busy) { if (row.available) pick(row) else manage(row) }.padding(horizontal=8.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
      Ico(if (active) R.drawable.ic_check else R.drawable.ic_plug,tint=if (active || s.selected == row.id) p.violet else p.ink3)
      Column(Modifier.weight(1f)) {
        Line(row.name,baseText().css(14f,650))
        Line(row.protocol+" · "+(if (!row.available) w.profile("unavailable")+" · "+row.engine else source),baseText().css(12f,450,p.ink3))
      }
      val ms = row.latency
      val kind = if ((row.metrics?.attempts ?: 0) > 0) "HTTPS" else "TCP"
      Line(when { s.connecting == row.id || s.profiles.probing == row.id -> "…"; ms == null -> "—"; ms < 0 -> "×"; else -> "$kind $ms ms" },
        baseText().css(12f,550,if (ms == -1) p.rose else if (active) p.mint else p.ink2))
    }
    IconBtn(R.drawable.ic_sliders,w.profile("options"),size=40.dp) { manage(row) }
  }
}
