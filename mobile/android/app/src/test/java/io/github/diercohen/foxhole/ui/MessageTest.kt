package io.github.diercohen.foxhole.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageTest {
  @Test
  fun connectionStatusIsMarkedAsStatusOnly() {
    val message = Message.of(JSONObject("""{"id":7,"tone":"info","text":"disconnected","statusOnly":true}"""))

    assertTrue(message.statusOnly)
  }

  @Test
  fun ordinaryNoticesKeepTheirActionsAndLogReference() {
    val message = Message.of(JSONObject(
      """{"id":8,"tone":"warn","text":"Blocked here","line":"00:00:08  Blocked here","act":{"kind":"setupBridge"}}""",
    ))

    assertFalse(message.statusOnly)
    assertEquals("00:00:08  Blocked here", message.line)
    assertEquals("setupBridge", message.act?.kind)
  }
}
