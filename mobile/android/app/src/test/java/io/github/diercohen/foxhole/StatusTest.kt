package io.github.diercohen.foxhole

import io.github.diercohen.foxhole.Status.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusTest {
  @Test fun phaseIsConsistentWhileSwitchingOrResuming() {
    assertEquals(Phase.BUSY, Phase.from(true, true, true, true))
    assertEquals(Phase.INTERRUPTED, Phase.from(false, true, true, false))
    assertEquals(Phase.ON, Phase.from(false, false, true, true))
    assertEquals(Phase.PAUSED, Phase.from(false, false, false, true))
    assertEquals(Phase.OFF, Phase.from(false, false, false, false))
  }

  @Test fun tileCanDisconnectAnInterruptedTunnel() {
    for (phase in listOf(Phase.ON, Phase.BUSY, Phase.INTERRUPTED)) assertTrue(phase.disconnectable)
    for (phase in listOf(Phase.OFF, Phase.PAUSED)) assertFalse(phase.disconnectable)
  }
}
