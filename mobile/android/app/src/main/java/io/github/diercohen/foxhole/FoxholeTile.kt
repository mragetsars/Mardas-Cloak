package io.github.diercohen.foxhole

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** System UI owns placement. Once added, a tile tap can start the VPN without opening an Activity. */
class FoxholeTile : TileService() {
  override fun onTileAdded() = draw()

  override fun onStartListening() {
    listening = this
    draw()
  }

  override fun onStopListening() {
    if (listening === this) listening = null
  }

  override fun onClick() {
    if (isLocked && isSecure) unlockAndRun(::toggle) else toggle()
  }

  private fun toggle() {
    val s = Status.read(this)
    if (s.on || s.busy || FoxholeService.shortcutStarting()) {
      FoxholeService.quickDisconnect()
      return
    }
    if (!s.signedIn) return openApp(connect = false)
    if (VpnService.prepare(this) != null) return openApp(connect = true)
    try {
      FoxholeService.quickConnect(this)
      draw(starting = true)
    } catch (e: IllegalStateException) {
      // Some System UI implementations don't allow foreground service starts from the tile.
      openApp(connect = true)
    }
  }

  private fun openApp(connect: Boolean) {
    if (connect) connectAfterOpen = SystemClock.elapsedRealtime() + 15_000
    val intent = Intent(this, FoxholeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
    else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
  }

  private fun draw(starting: Boolean = FoxholeService.shortcutStarting()) {
    val tile = qsTile ?: return
    val s = Status.read(this)
    val busy = starting || s.busy
    val w = Status.words(this)
    val status = when {
      busy -> w.getString(R.string.connecting)
      s.on -> s.where.ifBlank { w.getString(R.string.vpn_connected) }
      s.paused -> w.getString(R.string.paused)
      else -> w.getString(R.string.widget_off)
    }
    tile.state = if (s.on || busy) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.label = w.getString(R.string.app_name)
    tile.contentDescription = w.getString(R.string.tile_description, tile.label, status)
    if (Build.VERSION.SDK_INT >= 29) tile.subtitle = status
    tile.updateTile()
  }

  companion object {
    private var listening: FoxholeTile? = null
    // An in-process request from this system-bound service, independent of exported Activity intent extras.
    private var connectAfterOpen = 0L

    fun consumeConnectRequest(): Boolean {
      val expires = connectAfterOpen
      connectAfterOpen = 0
      return expires > SystemClock.elapsedRealtime()
    }

    /** Draw only when System UI has the tile open. It reads the saved state on the next reveal. */
    fun redraw() {
      Handler(Looper.getMainLooper()).post { listening?.draw() }
    }

    fun requestAdd(context: Context) {
      val words = Status.words(context)
      if (Build.VERSION.SDK_INT < 33) return
      val bar = context.getSystemService(StatusBarManager::class.java) ?: return
      bar.requestAddTileService(
        ComponentName(context, FoxholeTile::class.java),
        words.getString(R.string.app_name),
        Icon.createWithResource(context, R.drawable.ic_notify),
        context.mainExecutor,
      ) { result ->
        val message = when (result) {
          StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED, StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.tile_available
          StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
          else -> R.string.tile_help
        }
        if (message != null) Toast.makeText(context, words.getString(message), Toast.LENGTH_LONG).show()
      }
    }
  }
}
