package io.github.diercohen.foxhole

import kotlin.math.roundToLong

internal data class TunnelRates(val download: Long, val upload: Long)

/** Rates in bytes per second from hev's TUN counters. TX is traffic read from Android's apps. */
internal class TunnelSpeed {
  private data class Reading(val download: Long, val upload: Long, val time: Long)
  private var previous: Reading? = null

  fun reset() {
    previous = null
  }

  fun sample(stats: LongArray, elapsedMs: Long): TunnelRates? {
    if (stats.size < 4 || stats[1] < 0 || stats[3] < 0) {
      reset()
      return null
    }
    val now = Reading(download = stats[3], upload = stats[1], time = elapsedMs)
    val before = previous
    previous = now
    if (before == null || now.time <= before.time || now.download < before.download || now.upload < before.upload) return null
    val scale = 1000.0 / (now.time - before.time)
    return TunnelRates(((now.download - before.download) * scale).roundToLong(), ((now.upload - before.upload) * scale).roundToLong())
  }
}
