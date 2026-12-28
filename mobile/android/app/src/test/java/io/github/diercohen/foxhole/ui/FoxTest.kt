package io.github.diercohen.foxhole.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FoxTest {
  @Test
  fun brandAndNotificationUseTheSameCutouts() {
    val source = File("../../../assets/brand/Cloak.svg").readText()
    val outline = Regex("""<path[^>]+ d="([^"]+)"""").find(source)!!.groupValues[1].replace(Regex("""\s+"""), " ")
    assertTrue(outline.startsWith("M"))
    for (name in listOf("ic_cloak", "ic_notify", "ic_launcher_monochrome")) {
      val xml = File("src/main/res/drawable/$name.xml").readText()
      assertEquals(name, outline, xml.substringAfter("android:pathData=\"").substringBefore("\""))
      val viewport = if (name == "ic_launcher_monochrome") 108 else 1024
      assertTrue(name, xml.contains("android:viewportWidth=\"$viewport\""))
      assertTrue(name, xml.contains("android:viewportHeight=\"$viewport\""))
    }
  }
}
