package io.github.diercohen.foxhole.ui

/** Same rules as the desktop search field. See test/search-cases.json. */
internal fun searchKey(text: String): String = buildString {
  for (ch in text.lowercase()) {
    when (ch) {
      'ي', 'ى' -> append('ی')
      'ك' -> append('ک')
      '\u200c', '\ufeff' -> Unit
      else -> if (!ch.isWhitespace()) append(ch)
    }
  }
}
