package io.github.diercohen.foxhole.ui

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProfileTest {
  @Test fun readsFilesWithoutFlatteningLines() {
    val text = "[Interface]\r\nAddress = 10.0.0.2/32\n# اشتراک"
    assertEquals(text, readProfile(text.byteInputStream()))
    assertThrows(IllegalArgumentException::class.java) {
      readProfile(ByteArray(2 * 1024 * 1024 + 1).inputStream())
    }
  }

  @Test fun tunnelTimeHasPriorityAndFailuresRemainVisible() {
    val o = JSONObject("""{"code":"cfg-x","ms":40,"engine":"sing-box","available":false,
      "metrics":{"attempts":3,"passed":2,"delay":150,"udpLoss":0,"exit":"192.0.2.3"}}""")
    val row = Profile.parse(o)
    assertEquals(150,row.latency)
    assertEquals(40,row.ms)
    assertFalse(row.available)
    assertEquals(0,row.metrics?.loss)
    o.getJSONObject("metrics").put("delay",JSONObject.NULL)
    assertEquals(-1,Profile.parse(o).latency)
    o.remove("metrics")
    assertEquals(40,Profile.parse(o).latency)
  }

  @Test fun missingMetadataIsNotZero() {
    val sub = Profile.parse(JSONObject("""{"id":"feed","upload":0,"auto":true,"expires":1800000000000}""")).subscription!!
    assertEquals(0L,sub.upload)
    assertNull(sub.download)
    assertNull(sub.total)
    assertTrue(sub.auto)
    assertEquals(1800000000000L,sub.expires)
  }
}
