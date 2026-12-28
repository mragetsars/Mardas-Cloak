package io.github.diercohen.foxhole

import android.content.Context
import android.content.res.Configuration
import org.json.JSONObject
import java.util.Locale

/**
 * What the Quick Settings tile (FoxholeTile) and the home screen's widget (DataWidget) show: whether Foxhole's on and
 * where, and the month's data left. The core tells it as it changes (Phone "status"); it's kept for when the core
 * isn't running, which means it's off.
 */
object Status {
  /** An interrupted tunnel is still installed. Its next action is Disconnect. */
  enum class Phase(val label: Int, val disconnectable: Boolean) {
    OFF(R.string.widget_off, false),
    PAUSED(R.string.paused, false),
    BUSY(R.string.connecting, true),
    INTERRUPTED(R.string.vpn_interrupted, true),
    ON(R.string.on_at, true);

    companion object {
      fun from(busy: Boolean, interrupted: Boolean, on: Boolean, paused: Boolean): Phase = when {
        busy -> BUSY
        interrupted -> INTERRUPTED
        on -> ON
        paused -> PAUSED
        else -> OFF
      }
    }
  }

  data class Now(
    val phase: Phase,
    val where: String, // the location's name
    val left: String, // "20 GB left", "Unlimited", or "" before it's known
    val fraction: Float, // of the data left, 0 to 1; under 0: not known
    val canConnect: Boolean, // the core can connect without the window
  )

  // Session state lives only as long as the core socket. A cold start may still
  // display the saved allowance and offer Connect before the first fresh status.
  @Volatile private var phase = Phase.OFF

  fun ended(ctx: Context) {
    phase = Phase.OFF
    redraw(ctx)
  }

  private fun prefs(ctx: Context) = ctx.getSharedPreferences("status", Context.MODE_PRIVATE)

  fun read(ctx: Context): Now =
    prefs(ctx).run {
      Now(
        phase,
        getString("where", "") ?: "",
        getString("left", "") ?: "",
        getFloat("fraction", -1f),
        getBoolean("canConnect", false),
      )
    }

  /** Foxhole's own words (res/values, values-fa, values-ru) in the language Settings has, whatever the phone's is. */
  fun words(ctx: Context): Context {
    val lang = prefs(ctx).getString("lang", null) ?: "en" // the core's not said yet
    return ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) })
  }

  /** The core's word (main.mjs push), kept and shown. */
  fun set(ctx: Context, o: JSONObject) {
    prefs(ctx).edit()
      .putString("where", o.optString("where"))
      .putString("left", o.optString("left"))
      .putFloat("fraction", o.optDouble("fraction", -1.0).toFloat())
      .putBoolean("canConnect", o.optBoolean("canConnect"))
      .putString("lang", o.optString("lang", "en"))
      .apply()
    phase = Phase.from(o.optBoolean("busy"), o.optBoolean("interrupted"), o.optBoolean("on"), o.optBoolean("paused"))
    redraw(ctx)
  }

  private fun redraw(ctx: Context) {
    FoxholeTile.redraw()
    DataWidget.redraw(ctx)
  }
}
