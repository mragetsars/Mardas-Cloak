package io.github.diercohen.foxhole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TunnelSpeedTest {
  @Test
  fun readsDownloadAndUploadFromSeparateCounters() {
    val speed = TunnelSpeed()
    assertNull(speed.sample(longArrayOf(3, 1000, 4, 2000), 100))
    assertEquals(TunnelRates(2000, 100), speed.sample(longArrayOf(5, 1250, 7, 7000), 2600))
    assertEquals(TunnelRates(0, 0), speed.sample(longArrayOf(5, 1250, 7, 7000), 5100))
  }

  @Test
  fun startsOverWhenTheTunnelCountersReset() {
    val speed = TunnelSpeed()
    assertNull(speed.sample(longArrayOf(8, 4000, 16, 6000), 100))
    assertNull(speed.sample(longArrayOf(0, 0, 0, 0), 2600))
    assertEquals(TunnelRates(400, 200), speed.sample(longArrayOf(1, 200, 1, 400), 3600))
    speed.reset()
    assertNull(speed.sample(longArrayOf(1, 400, 1, 800), 4600))
  }
}
