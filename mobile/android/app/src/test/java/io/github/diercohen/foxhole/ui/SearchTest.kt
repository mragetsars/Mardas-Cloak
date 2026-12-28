package io.github.diercohen.foxhole.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import org.json.JSONArray

class SearchTest {
  @Test fun sharedKeyboardCases() {
    val cases = JSONArray(File("../../../test/search-cases.json").readText())
    for (i in 0 until cases.length()) {
      val row = cases.getJSONArray(i)
      assertEquals(row.getString(1), searchKey(row.getString(0)))
    }
  }
}
