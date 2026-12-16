package com.nhatky.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nhatky.app.data.Hashtags
import com.nhatky.app.data.TagCount

/** Tô đậm + đổi màu các #hashtag trong văn bản. */
fun buildHashtagString(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = SpanStyle(color = color, fontWeight = FontWeight.Bold)
    Hashtags.regex.findAll(text).forEach { addStyle(style, it.range.first, it.range.last + 1) }
}

/** Dùng cho TextField: tô màu hashtag ngay khi đang gõ. */
class HashtagTransformation(private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(buildHashtagString(text.text, color), OffsetMapping.Identity)
}

/** Thanh lọc theo hashtag ở đầu timeline. */
@Composable
fun TagFilterBar(stats: List<TagCount>, selected: String?, onSelect: (String?) -> Unit) {
    val shown = if (selected != null && stats.none { it.tag == selected }) {
        stats + TagCount(selected, 0)
    } else stats
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("Tất cả") }
            )
        }
        items(shown, key = { it.tag }) { s ->
            val mood = Hashtags.moodOf(s.tag)
            val name = if (mood != null) mood.emoji + " " + mood.label else "#" + s.tag
            FilterChip(
                selected = selected == s.tag,
                onClick = { onSelect(if (selected == s.tag) null else s.tag) },
                label = { Text("$name (${s.count})") }
            )
        }
    }
}

private val WHITESPACE = Regex("\\s+")

/** Số chữ (các từ cách nhau bởi khoảng trắng), không tính #hashtag. */
fun wordCount(text: String): Int =
    text.split(WHITESPACE).count { it.isNotBlank() && !it.startsWith("#") }

private val TOKEN = Regex("\\S+")

/**
 * Rút gọn nội dung còn tối đa [maxWords] chữ (không tính #hashtag) để hiện trên timeline.
 * Nếu bài dài hơn thì cắt và thêm "…"; nếu không thì trả về nguyên văn.
 */
fun truncateWords(text: String, maxWords: Int = 20): String {
    var count = 0
    var cutEnd = 0
    for (m in TOKEN.findAll(text)) {
        if (m.value.startsWith("#")) continue
        count++
        if (count == maxWords) {
            cutEnd = m.range.last + 1
        } else if (count > maxWords) {
            return text.substring(0, cutEnd).trimEnd() + "…"
        }
    }
    return text
}
