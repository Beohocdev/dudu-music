package com.dudumusic.app.library

import java.text.Normalizer

/** Vietnamese-insensitive text: "Đừng Như Thói Quen" -> "dung nhu thoi quen". */
object VnText {
    private val marks = Regex("\\p{Mn}+")
    private val nonWord = Regex("[^a-z0-9]+")

    fun norm(s: String?): String {
        if (s.isNullOrBlank()) return ""
        val d = Normalizer.normalize(s.lowercase().replace('đ', 'd'), Normalizer.Form.NFD)
        return marks.replace(d, "").replace(nonWord, " ").trim()
    }

    fun tokens(s: String?): List<String> = norm(s).split(' ').filter { it.isNotEmpty() }
}
