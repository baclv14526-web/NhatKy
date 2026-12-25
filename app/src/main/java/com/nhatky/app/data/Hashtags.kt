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

    private fun m(tag: String, emoji: String, label: String) = Mood(norm(tag), emoji, label)

    /**
     * Danh sách tâm trạng (tag viết liền bằng dấu gạch dưới). 12 mục đầu hiện sẵn khi thu gọn,
     * các mục còn lại xem bằng nút "Xem tất cả". Có thể thêm bớt thoải mái: hashtag cũ vẫn
     * hoạt động vì tag luôn lưu theo nội dung bài.
     */
    val moods: List<Mood> = listOf(
        // ---- hay dùng nhất ----
        m("vui_vẻ", "😊", "Vui vẻ"),
        m("tuyệt_vời", "😄", "Tuyệt vời"),
        m("hạnh_phúc", "🥰", "Hạnh phúc"),
        m("hào_hứng", "🤩", "Hào hứng"),
        m("có_động_lực", "💪", "Có động lực"),
        m("biết_ơn", "🙏", "Biết ơn"),
        m("bình_yên", "🕊️", "Bình yên"),
        m("buồn", "😢", "Buồn"),
        m("mệt_mỏi", "😴", "Mệt mỏi"),
        m("kiệt_sức", "😵", "Kiệt sức"),
        m("lo_lắng", "😰", "Lo lắng"),
        m("phẫn_nộ", "😡", "Phẫn nộ"),
        // ---- tích cực ----
        m("phấn_khích", "🎉", "Phấn khích"),
        m("tràn_đầy_năng_lượng", "⚡", "Tràn đầy năng lượng"),
        m("được_yêu_thương", "💖", "Được yêu thương"),
        m("đang_yêu", "😍", "Đang yêu"),
        m("tự_hào", "🏆", "Tự hào"),
        m("lạc_quan", "🌈", "Lạc quan"),
        m("hy_vọng", "🌟", "Hy vọng"),
        m("quyết_tâm", "🎯", "Quyết tâm"),
        m("tự_tin", "😎", "Tự tin"),
        m("may_mắn", "🍀", "May mắn"),
        m("thoải_mái", "😌", "Thoải mái"),
        m("thư_giãn", "🧘", "Thư giãn"),
        m("háo_hức", "🤗", "Háo hức"),
        m("sáng_tạo", "🎨", "Sáng tạo"),
        m("tập_trung", "🧠", "Tập trung"),
        m("hài_lòng", "👍", "Hài lòng"),
        m("xúc_động", "🥹", "Xúc động"),
        m("ngạc_nhiên", "😲", "Ngạc nhiên"),
        m("hoài_niệm", "🕰️", "Hoài niệm"),
        m("điên_rồ", "🤪", "Điên rồ"),
        m("ngớ_ngẩn", "😜", "Ngớ ngẩn"),
        // ---- tiêu cực / nặng lòng ----
        m("cô_đơn", "😔", "Cô đơn"),
        m("nhớ_nhà", "🏠", "Nhớ nhà"),
        m("nhớ_nhung", "💭", "Nhớ nhung"),
        m("căng_thẳng", "😣", "Căng thẳng"),
        m("bực_bội", "😤", "Bực bội"),
        m("khó_chịu", "😒", "Khó chịu"),
        m("thất_vọng", "😞", "Thất vọng"),
        m("tổn_thương", "💔", "Tổn thương"),
        m("sợ_hãi", "😨", "Sợ hãi"),
        m("xấu_hổ", "😳", "Xấu hổ"),
        m("tội_lỗi", "🙇", "Tội lỗi"),
        m("ghen_tị", "💚", "Ghen tị"),
        m("chán_nản", "😑", "Chán nản"),
        m("bối_rối", "😕", "Bối rối"),
        m("trống_rỗng", "😶", "Trống rỗng"),
        m("bị_ốm", "🤒", "Bị ốm")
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
