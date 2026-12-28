package io.github.diercohen.foxhole.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.diercohen.foxhole.R
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val LIMIT = 2 * 1024 * 1024

internal fun readProfile(input: InputStream): String {
  val output = ByteArrayOutputStream()
  val buffer = ByteArray(16384)
  while (true) {
    val n = input.read(buffer)
    if (n < 0) break
    require(output.size() + n <= LIMIT)
    output.write(buffer, 0, n)
  }
  return output.toString("UTF-8")
}

@Composable
internal fun ProfileImport(enabled:Boolean, onRead:(String) -> Unit, onError:(String) -> Unit) {
  val w = LocalWords.current
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var scanning by remember { mutableStateOf(false) }
  var loading by remember { mutableStateOf(false) }
  val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { scanning = it }
  val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) scope.launch {
      loading = true
      try {
        val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use(::readProfile) }
        if (text.isNullOrBlank()) onError("invalid") else onRead(text)
      } catch (_: IllegalArgumentException) { onError("limit") }
      catch (_: Exception) { onError("invalid") }
      finally { loading = false }
    }
  }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Btn(if (loading) "…" else w.profile("file"), Modifier.weight(1f), enabled=enabled && !loading) {
      scanning = false
      file.launch(arrayOf("*/*"))
    }
    if (ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
      Btn(if (scanning) w.t("Close") else w.t("Scan the QR code"),Modifier.weight(1f),icon=R.drawable.ic_camera,enabled=enabled && !loading) {
        if (scanning) scanning = false else camera.launch(Manifest.permission.CAMERA)
      }
    }
  }
  if (scanning) Scanner { if (scanning) { scanning = false; onRead(it) } }
}

@Immutable data class Quality(val delay:Int?, val jitter:Int?, val passed:Int, val attempts:Int,
    val exit:String?, val handshake:Int?, val startup:Int?, val down:String?, val up:String?, val loss:Int?, val at:Long) {
  companion object {
    fun parse(m:JSONObject) = Quality(m.str("delay")?.toIntOrNull(), m.str("jitter")?.toIntOrNull(),
      m.optInt("passed"), m.optInt("attempts"), m.str("exit"), m.str("handshake")?.toIntOrNull(),
      m.str("startup")?.toIntOrNull(), m.str("down"), m.str("up"), m.str("udpLoss")?.toIntOrNull(), m.optLong("at"))
  }
}

@Immutable data class Subscription(val expires:Long, val auto:Boolean, val interval:Int, val format:String?,
    val upload:Long?, val download:Long?, val total:Long?) {
  companion object {
    fun parse(o:JSONObject) = Subscription(o.optLong("expires"),o.optBoolean("auto"),o.optInt("interval",6),o.str("format"),
      o.str("upload")?.toLongOrNull(),o.str("download")?.toLongOrNull(),o.str("total")?.toLongOrNull())
  }
  fun expiry(w:Words, now:Long = System.currentTimeMillis()): String {
    if (expires <= 0) return w.profile("unknown")
    val left = expires - now
    if (left <= 0) return w.profile("expired")
    val hours = left / 3600000
    return when {
      hours >= 24 -> "${hours / 24} ${w.profile("day")} ${hours % 24} ${w.profile("hour")}"
      hours > 0 -> "$hours ${w.profile("hour")}"
      else -> "< 1 ${w.profile("hour")}"
    }
  }
}

@Composable
internal fun ProfileDetails(row:Profile, owner:Profile?, probing:String?, enabled:Boolean, run:(String) -> Unit) {
  val w = LocalWords.current
  val p = LocalPalette.current
  val m = row.metrics
  val sub = owner?.subscription
  val date = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT)
  val details = buildList {
    if (row.protocol.isNotEmpty()) {
      add(listOf(row.protocol, row.engine, row.network, row.security).filter(String::isNotEmpty).joinToString(" · "))
      row.ms?.let { add("TCP   " + if (it >= 0) "$it ms" else "×") }
      m?.startup?.let { add(w.profile("startup") + "   $it ms") }
      m?.handshake?.let { add("TLS   $it ms") }
      if (m != null && m.attempts > 0) add("HTTPS   " + (m.delay?.let { "$it ms" } ?: "×") + "   (${m.passed}/${m.attempts})")
      m?.jitter?.let { add(w.profile("jitter") + "   $it ms") }
      m?.exit?.let { add(w.profile("exit") + "   $it") }
      m?.down?.let { add(w.profile("down") + "   $it Mbps") }
      m?.up?.let { add(w.profile("up") + "   $it Mbps") }
      m?.loss?.let { add(w.profile("udpLoss") + "   $it%") }
      m?.at?.let { add(w.profile("tested") + "   " + date.format(Date(it))) }
    }
    (owner ?: row).balance?.let { add(w.t("{} left",it.display())) }
    if (sub != null) {
      fun volume(n:Long?) = n?.let { Balance(it,it,false,false).display() } ?: w.profile("unknown")
      sub.format?.let { add(w.profile("format") + "   $it") }
      add(w.profile("down") + "   " + volume(sub.download) + "   ·   " + w.profile("up") + "   " + volume(sub.upload))
      add(w.profile("total") + "   " + volume(sub.total))
      add(w.profile("expiry") + "   " + sub.expiry(w) + if (sub.expires > 0) "   ·   " + date.format(Date(sub.expires)) else "")
      add(w.profile("updated") + "   " + date.format(Date(owner.updated)))
      add(w.profile("interval") + "   ${sub.interval} " + w.profile("hour"))
    }
  }
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    details.forEach { Line(it,baseText().css(13f,500,p.ink2),maxLines=3) }
    if (row.subscription != null) {
      Btn(w.profile(if (row.subscription.auto) "autoOff" else "autoOn"),Modifier.fillMaxWidth(),enabled=enabled) { run("auto") }
    } else if (!row.available) Hint(w.profile("unavailable") + " · " + row.engine,color=p.rose)
    else if (probing == row.id) {
      Btn(w.profile("cancelProbe"),Modifier.fillMaxWidth()) { Client.fire("config","cancelProbe",row.id) }
    } else {
      Hint(w.profile("notice"))
      Btn(w.profile("probe"),Modifier.fillMaxWidth(),enabled=enabled && probing == null) { run("diagnose") }
      Btn(w.profile("speed"),Modifier.fillMaxWidth(),enabled=enabled && probing == null) { run("speed") }
    }
  }
}
