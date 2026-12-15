package io.github.diercohen.foxhole.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FoxTest {
  @Test
  fun brandAndNotificationUseTheSameCutouts() {
    val source = File("../../../assets/brand/foxhole-black.svg").readText()
    val outline = source.substringAfter(" d=\"").substringBefore("\"")
    assertTrue(outline.startsWith("M"))
    for (name in listOf("fox", "ic_notify", "ic_launcher_monochrome")) {
      val xml = File("src/main/res/drawable/$name.xml").readText()
      assertEquals(name, outline, xml.substringAfter("android:pathData=\"").substringBefore("\""))
      assertTrue(name, xml.contains("android:fillType=\"evenOdd\""))
    }
  }
}
