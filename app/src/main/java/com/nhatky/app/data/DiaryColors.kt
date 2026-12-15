package com.nhatky.app.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

object DiaryColors {
    val palette: List<Int> = listOf(
        0xFFFFFFFF, // trắng
        0xFFFFF3B0, // vàng
        0xFFFFD6DD, // hồng
        0xFFCFE8FF, // xanh dương
        0xFFD3F3D0, // xanh lá
        0xFFE4D6FF, // tím
        0xFFFFDDBA, // cam
        0xFFB8E6E0, // ngọc
        0xFF37474F  // xám đậm
    ).map { it.toInt() }

    val default: Int = palette[0]

    /** Màu hashtag nổi bật trên nền sáng / tối (fg là màu chữ thường). */
    fun hashtagOn(fg: Color): Color =
        if (fg == Color.White) Color(0xFFFFD27A) else Color(0xFF3949AB)

    /** Màu chữ dễ đọc trên nền [bg]. */
    fun textOn(bg: Color): Color =
        if (bg.luminance() > 0.5f) Color(0xFF1F1F1F) else Color.White
}
