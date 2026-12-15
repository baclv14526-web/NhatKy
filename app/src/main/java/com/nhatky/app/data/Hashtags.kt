package com.nhatky.app.data

import java.text.Normalizer

data class Mood(val tag: String, val emoji: String, val label: String)
data class TagCount(val tag: String, val count: Int)

/**
 * Hashtag luôn được suy ra từ NỘI DUNG bài viết (gõ "#vui_vẻ" hoặc chạm chip tâm trạng).
 * Cột `tags` trong DB lưu dạng ",vui_vẻ,buồn," để lọc chính xác bằng SQL.
 */
object Hashtags {
    val regex = Regex("#([\\p{L}_][\\p{L}\\p{M}\\p{N}_]*)")

    private fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()

    val moods: List<Mood> = listOf(
        Mood(norm("vui_vẻ"), "😊", "Vui vẻ"),
        Mood(norm("hào_hứng"), "🤩", "Hào hứng"),
        Mood(norm("hạnh_phúc"), "🥰", "Hạnh phúc"),
        Mood(norm("biết_ơn"), "🙏", "Biết ơn"),
        Mood(norm("bình_yên"), "😌", "Bình yên"),
        Mood(norm("buồn"), "😢", "Buồn"),
        Mood(norm("phẫn_nộ"), "😡", "Phẫn nộ"),
        Mood(norm("lo_lắng"), "😰", "Lo lắng"),
        Mood(norm("mệt_mỏi"), "😴", "Mệt mỏi"),
        Mood(norm("cô_đơn"), "😔", "Cô đơn")
    )

    fun moodOf(tag: String): Mood? = moods.firstOrNull { it.tag == tag }

    fun extract(text: String): List<String> =
        regex.findAll(text).map { norm(it.groupValues[1]) }.distinct().toList()

    fun encode(tags: List<String>): String? =
        if (tags.isEmpty()) null else tags.joinToString(",", prefix = ",", postfix = ",")

    fun decode(column: String?): List<String> =
        column?.split(',')?.filter { it.isNotEmpty() } ?: emptyList()

    fun append(text: String, tag: String): String =
        if (text.isBlank()) "#$tag" else text.trimEnd() + " #" + tag

    fun remove(text: String, tag: String): String {
        val sb = StringBuilder(text)
        regex.findAll(text)
            .filter { norm(it.groupValues[1]) == tag }
            .toList()
            .asReversed()
            .forEach { m ->
                var start = m.range.first
                while (start > 0 && sb[start - 1] == ' ') start--
                sb.delete(start, m.range.last + 1)
            }
        return sb.toString().trim()
    }
}
