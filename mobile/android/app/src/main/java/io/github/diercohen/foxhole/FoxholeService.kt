package io.github.diercohen.foxhole

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.text.format.Formatter
import android.os.SystemClock
import android.os.PowerManager
import android.os.Looper
import android.os.Handler
import android.os.ParcelFileDescriptor
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import hev.htproxy.TProxyService
import java.io.File
import org.json.JSONObject
import kotlin.concurrent.thread

/** The connection and any recovery action reported by the core. */
data class Shade(
  val title: String,
  val text: String,
  val paused: Boolean,
  val switchTo: String? = null,
  val switchLabel: String? = null,
  val live: Boolean = false,
  val pingMs: Long? = null,
  val location: String? = null,
  val connecting: Boolean = false,
)

class FoxholeService : VpnService() {
  @Volatile private var tun: ParcelFileDescriptor? = null
  @Volatile private var tunnelGeneration = 0
  private var starts = 0
  private var shortcut: Any? = null
  private var shortcutSent = false
  private val speed = TunnelSpeed()
  private var measuredGeneration = -1
  private var rates: TunnelRates? = null
  private var sampling = false
  private val sample = Runnable { sampleSpeed() }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    running = this
    val action = intent?.action
    val state = Status.read(this)
    val startShortcut = action == QUICK_CONNECT && shortcut == null && !state.phase.disconnectable
    if (startShortcut) shortcut = Any()
    if (action == VPN_ON) starts++
    ServiceCompat.startForeground(this, NOTE_ID, notification(this, note, rates, starting = note == null), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    when (action) {
      VPN_ON -> {
        val id = intent.getIntExtra("id", 0)
        val port = intent.getIntExtra("port", 0)
        val skip = intent.getStringArrayListExtra("skip").orEmpty()
        val only = intent.getStringArrayListExtra("only").orEmpty()
        thread {
          try {
            tunnelOn(id, port, skip, only)
          } finally {
            main.post {
              starts--
              if (running === this) update()
            }
          }
        }
      }
      QUICK_CONNECT -> if (startShortcut) startShortcut(checkNotNull(shortcut))
      DISCONNECT -> disconnect()
      PAUSE, RESUME -> Core.send(JSONObject().put("t", action).toString())
      SWITCH -> intent.getStringExtra("code")?.let { Core.send(JSONObject().put("t", "switch").put("code", it).toString()) }
    }
    update()
    return START_NOT_STICKY
  }

  private fun startShortcut(request: Any) {
    FoxholeTile.redraw()
    val context = applicationContext
    thread(name = "quick-connect") {
      val result = runCatching { Core.start(context) }
      main.post {
        if (shortcut !== request || running !== this) return@post
        if (result.isFailure) {
          Log.w("foxhole", "Quick connect couldn't start the core", result.exceptionOrNull())
          finishShortcut()
        } else {
          shortcutSent = true
          Core.send("""{"t":"tile"}""")
        }
      }
    }
  }

  private fun disconnect() {
    if (shortcut != null && !shortcutSent) finishShortcut()
    else Core.send("""{"t":"disconnect"}""")
  }

  private fun finishShortcut() {
    shortcut = null
    shortcutSent = false
    FoxholeTile.redraw()
    update()
  }

  private fun update() {
    if (note == null && tun == null && starts == 0 && shortcut == null) {
      stopSampling()
      val keepIdle = shouldShowIdle(this)
      ServiceCompat.stopForeground(this, if (keepIdle) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE)
      running = null
      showIdle(this)
      stopSelf()
      return
    }
    if (note?.live == true && tun != null && canPost(this)) {
      if (!sampling) {
        sampling = true
        main.postDelayed(sample, SPEED_INTERVAL_MS)
      }
    } else stopSampling()
    publish()
  }

  private fun publish() {
    manager(this).notify(NOTE_ID, notification(this, note, rates, starting = note == null))
  }

  private fun stopSampling() {
    main.removeCallbacks(sample)
    sampling = false
    speed.reset()
    rates = null
  }

  private fun sampleSpeed() {
    if (!sampling || running !== this || tun == null || note?.live != true || !canPost(this)) {
      stopSampling()
      return
    }
    if (getSystemService(PowerManager::class.java).isInteractive) {
      // A timer must respect a user's dismissal of an ongoing notification on Android 14+.
      if (manager(this).activeNotifications.none { it.id == NOTE_ID }) {
        stopSampling()
        return
      }
      if (measuredGeneration != tunnelGeneration) {
        speed.reset()
        measuredGeneration = tunnelGeneration
      }
      val next = speed.sample(TProxyService.TProxyGetStats(), SystemClock.elapsedRealtime())
      if (next != rates) {
        rates = next
        publish()
      }
    } else speed.reset()
    main.postDelayed(sample, SPEED_INTERVAL_MS)
  }

  /**
   * Split tunneling's apps: `skip` stay out of the VPN (direct); `only`, when any, are the only ones in it. An app
   * that's gone since is passed over.
   */
  @Synchronized
  private fun tunnelOn(id: Int, port: Int, skip: List<String>, only: List<String>) {
    // turned off since it was asked (the core gave up on it, vpnOff): it doesn't come up after all, unknown to it
    if (id < stoppedAt) return Core.fail(id, "turned off meanwhile")
    try {
      tunnelOff()
      val builder = Builder()
        .setSession("Mardas Cloak")
        .setMtu(8500)
        .addAddress("198.18.0.1", 32)
        .addRoute("0.0.0.0", 0)
        .addAddress("fc00::1", 128) // IPv6 into the tunnel too, or it would go around the VPN
        .addRoute("::", 0)
        .addDnsServer("198.18.0.2") // the tunnel's DNS (mapdns): names go to the proxy as names
        .setConfigureIntent(openApp(this))
      // the proxy's own connections go out to the VPN servers, or direct: this app is never in it
      // (none of `only` installed: everything in, everything else's way, direct, done by the proxy)
      val allowed = (only - packageName).count { pkg -> installed { builder.addAllowedApplication(pkg) } }
      if (allowed == 0) for (pkg in skip + packageName) installed { builder.addDisallowedApplication(pkg) }
      if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false) // as metered as the network under it (Android 10+)
      val fd = builder.establish() ?: error("Android didn't let Mardas Cloak start its VPN")
      val config = File(filesDir, "tunnel.yml").apply { writeText(tunnelConfig(port)) }
      // the tunnel uses the descriptor but leaves closing it to us (tunnelOff)
      if (!TProxyService.TProxyStartService(config.path, fd.fd)) {
        fd.close()
        error("the tunnel didn't start")
      }
      Thread.sleep(300)
      if (!TProxyService.TProxyIsRunning()) { // e.g. its settings refused: it says why in the log
        TProxyService.TProxyStopService()
        fd.close()
        error("the tunnel stopped at once")
      }
      tunnelGeneration++
      tun = fd
      Core.answer(id, allowed > 0)
    } catch (e: Exception) {
      Log.w("foxhole", "VPN: $e")
      Core.fail(id, e.message ?: "$e")
    }
  }

  /** Runs `add` for an app, false if it isn't installed (any more). */
  private fun installed(add: () -> Unit) =
    try {
      add()
      true
    } catch (_: PackageManager.NameNotFoundException) {
      false
    }

  @Synchronized
  private fun tunnelOff() {
    val fd = tun ?: return
    tun = null
    TProxyService.TProxyStopService()
    fd.close()
  }

  /** Android took the VPN away; the controller reconciles the connection. */
  override fun onRevoke() {
    tunnelOff()
    Core.send("""{"t":"vpnStopped"}""")
    main.post { if (running === this) update() }
  }

  override fun onDestroy() {
    stopSampling()
    if (running === this) running = null
    tunnelOff()
    super.onDestroy()
  }

  companion object {
    private const val CHANNEL = "connection"
    private const val ALERTS = "alerts"
    private const val NOTE_ID = 1
    private const val BRIDGE_ID = 2
    private const val HUB_ID = 3
    private const val VPN_ON = "vpn-on"
    private const val DISCONNECT = "disconnect"
    private const val PAUSE = "pause"
    private const val RESUME = "resume"
    private const val SWITCH = "switch"
    private const val QUICK_CONNECT = "quick-connect"
    private const val SPEED_INTERVAL_MS = 2_500L
    private val main = Handler(Looper.getMainLooper())

    private fun manager(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    private fun canPost(ctx: Context): Boolean =
      manager(ctx).areNotificationsEnabled() && manager(ctx).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun shouldShowIdle(ctx: Context): Boolean = !Phone.isTv(ctx) && Disguise.code(ctx) == null && canPost(ctx)

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
      ctx, 0, Intent(ctx, FoxholeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(ctx: Context, command: String): PendingIntent =
      PendingIntent.getForegroundService(ctx, 1, Intent(ctx, FoxholeService::class.java).setAction(command), PendingIntent.FLAG_IMMUTABLE)

    private fun notification(ctx: Context, n: Shade?, rates: TunnelRates?, starting: Boolean = false): Notification {
      val w = Status.words(ctx)
      val idle = n == null && !starting
      val title = n?.title ?: w.getString(R.string.app_name)
      val text = n?.text ?: w.getString(if (starting) R.string.connecting else R.string.vpn_disconnected)
      val metrics = if (n?.live == true) {
        val ping = n.pingMs?.let { w.getString(R.string.ping_ms, it) } ?: w.getString(R.string.ping_unknown)
        val down = rates?.let { Formatter.formatShortFileSize(w, it.download) }
        val up = rates?.let { Formatter.formatShortFileSize(w, it.upload) }
        w.getString(R.string.vpn_metrics, ping, down?.let { w.getString(R.string.rate_per_second, it) } ?: "—", up?.let { w.getString(R.string.rate_per_second, it) } ?: "—")
      } else null
      val switch = n?.switchTo?.let {
        PendingIntent.getForegroundService(
          ctx, 2, Intent(ctx, FoxholeService::class.java).setAction(SWITCH).putExtra("code", it),
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
      }
      channel(ctx, CHANNEL)
      return NotificationCompat.Builder(ctx, CHANNEL)
        .setSmallIcon(R.drawable.ic_notify)
        .setColor(0xFFFF7A1A.toInt())
        .setContentTitle(title)
        .setContentText(metrics ?: text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(metrics, text.takeIf { it.isNotBlank() }).joinToString("\n")))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setContentIntent(openApp(ctx))
        .apply {
          if (switch != null) addAction(0, n?.switchLabel ?: n?.switchTo, switch)
          if (idle) {
            val connect = if (Status.read(ctx).canConnect && VpnService.prepare(ctx) == null) action(ctx, QUICK_CONNECT) else openApp(ctx)
            addAction(0, w.getString(R.string.connect), connect)
          } else {
            if (n != null && !n.connecting) {
              addAction(0, w.getString(if (n.paused) R.string.resume else R.string.pause), action(ctx, if (n.paused) RESUME else PAUSE))
            }
            addAction(0, w.getString(if (starting || n?.connecting == true) R.string.cancel else R.string.disconnect), action(ctx, DISCONNECT))
          }
        }
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()
    }

    private fun showIdle(ctx: Context) {
      if (shouldShowIdle(ctx)) manager(ctx).notify(NOTE_ID, notification(ctx, null, null))
      else manager(ctx).cancel(NOTE_ID)
    }

    /** Also called after permission is granted, and when returning from Android's notification settings. */
    fun refreshNotification(ctx: Context) = main.post {
      if (running != null) running?.update() else if (note == null) showIdle(ctx)
    }

    fun shortcutStarting() = running?.shortcut != null

    fun quickConnect(ctx: Context) {
      ContextCompat.startForegroundService(ctx, Intent(ctx, FoxholeService::class.java).setAction(QUICK_CONNECT))
    }

    fun quickDisconnect() {
      val service = running
      if (service != null) service.disconnect() else Core.send("""{"t":"disconnect"}""")
    }

    fun shortcutDone() {
      val service = running ?: return
      if (service.shortcutSent) service.finishShortcut()
    }


    @Volatile private var running: FoxholeService? = null
    /** The notification's title, text and whether it's paused (Resume in place of Pause); null when not connected or paused. */
    @Volatile private var note: Shade? = null

    /** A channel, `id`, its name in Android's settings in Foxhole's language (made again, it's renamed): the connection's, quiet; or the alerts', heard. */
    private fun channel(ctx: Context, id: String) {
      val (name, importance) = if (id == ALERTS) R.string.alerts to NotificationManager.IMPORTANCE_DEFAULT else R.string.channel to NotificationManager.IMPORTANCE_LOW
      ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, Status.words(ctx).getString(name), importance))
    }

    /**
     * A bridge's requests run out for the day (main.mjs, controller.js #usageSaid): a notification of its own, gone by
     * itself once they're back (`until`, ms). A tap opens the bridges' Manage.
     */
    fun bridgeOut(ctx: Context, title: String, text: String, until: Long) = alert(ctx, BRIDGE_ID, title, text, Uri.parse("foxhole://bridge"), until)

    /**
     * Fox Knocks Hub on another of the hub's proxies now, or on none that works (main.mjs, controller.js #tellHub): a
     * notification of its own, the newest in place of the one before. A tap opens Foxhole.
     */
    fun hubNote(ctx: Context, title: String, text: String) = alert(ctx, HUB_ID, title, text, null)

    /**
     * An alert: notification `noteId`, gone by itself at `until` (ms, if given), a tap on it opening Foxhole (at `link`).
     * Disguised as a calculator, it's as quiet as the connection's. A TV shows no notifications over what's on: a toast
     * says it there.
     */
    private fun alert(ctx: Context, noteId: Int, title: String, text: String, link: Uri?, until: Long = 0) {
      val id = if (Disguise.code(ctx) != null) CHANNEL else ALERTS
      channel(ctx, id)
      val open = Intent(ctx, FoxholeActivity::class.java).setData(link).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
      val note = NotificationCompat.Builder(ctx, id)
        .setSmallIcon(R.drawable.ic_notify)
        .setColor(0xFFFF7A1A.toInt())
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)) // whole, opened out
        .setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(ctx, if (noteId == BRIDGE_ID) 3 else 4, open, PendingIntent.FLAG_IMMUTABLE))
      val left = until - System.currentTimeMillis()
      if (left > 0) note.setTimeoutAfter(left)
      ctx.getSystemService(NotificationManager::class.java).notify(noteId, note.build())
      if (Phone.isTv(ctx) && FoxholeActivity.shown == null) Toast.makeText(ctx, "$title\n$text", Toast.LENGTH_LONG).show()
    }

    /** Main-thread handoff from the core, including the idle notification. */
    fun keep(ctx: Context, what: Shade?) {
      if (note?.location != what?.location) running?.stopSampling()
      note = what
      val service = running
      when {
        service != null -> service.update()
        what != null -> ContextCompat.startForegroundService(ctx, Intent(ctx, FoxholeService::class.java))
        else -> showIdle(ctx)
      }
    }

    /** Whole-system mode on, through the proxy on `port` (apps: see tunnelOn); answers the core's ask `id` once it's up (or not). */
    fun vpnOn(ctx: Context, id: Int, port: Int, skip: ArrayList<String>, only: ArrayList<String>) =
      ContextCompat.startForegroundService(
        ctx,
        Intent(ctx, FoxholeService::class.java).setAction(VPN_ON).putExtra("id", id).putExtra("port", port)
          .putStringArrayListExtra("skip", skip).putStringArrayListExtra("only", only),
      )

    /** The core's last vpnStop (its ask's id): a start it asked for before that doesn't come up after it (tunnelOn). */
    @Volatile private var stoppedAt = 0

    /** Whole-system mode off: the core's ask `id`. */
    fun vpnOff(id: Int) {
      stoppedAt = maxOf(stoppedAt, id)
      val service = running ?: return
      service.tunnelOff()
      main.post { if (running === service) service.update() }
    }

    /**
     * hev-socks5-tunnel's settings: TCP to the proxy over SOCKS5, and UDP by its UDP ASSOCIATE (the proxy carries what
     * the VPN takes: calls), DNS answered in the tunnel itself. A TCP connection that says nothing is left open for two
     * hours, as a router leaves one: the tunnel's own time for it is 5 minutes (tcp-read-write-timeout: set to 20 s, it
     * closed Android's push connection after 20), which an app waiting for its messages is silent for longer than. The
     * VPN's own servers still close a silent one at 4.5 minutes (proxy.ts): this is for what goes direct.
     */
    private fun tunnelConfig(port: Int) = """
      |tunnel:
      |  mtu: 8500
      |  ipv4: 198.18.0.1
      |  ipv6: 'fc00::1'
      |socks5:
      |  address: 127.0.0.1
      |  port: $port
      |  udp: 'udp'
      |mapdns:
      |  address: 198.18.0.2
      |  port: 53
      |  network: 100.64.0.0
      |  netmask: 255.192.0.0
      |  cache-size: 10000
      |misc:
      |  task-stack-size: 81920
      |  tcp-read-write-timeout: 7500000
      |  log-file: stderr
      |  log-level: warn
      |""".trimMargin()
  }
}
