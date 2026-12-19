package com.nhatky.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "entries")
data class DiaryEntry(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val content: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Màu nền ARGB. */
    val bgColor: Int,
    /** Tên file ảnh nền nằm trong filesDir/backgrounds (null nếu dùng màu). */
    val bgImage: String? = null,
    /** Thời điểm chuyển vào thùng rác (null = bài bình thường). */
    val deletedAt: Long? = null,
    /** Hashtag chuẩn hoá, dạng ",vui_vẻ,buồn," (suy ra từ nội dung). */
    val tags: String? = null,
    /** Số lần đã sửa nội dung / màu / ảnh nền sau khi tạo. */
    @ColumnInfo(defaultValue = "0") val editCount: Int = 0,
    /** Thời điểm ghim (null = không ghim). Bài ghim luôn nằm đầu danh sách. */
    val pinnedAt: Long? = null,
    /** Ảnh/video đính kèm: tên tệp cách nhau bằng dấu phẩy (xem [Media]). */
    val media: String? = null,
    /** Bài bảo mật: [content] là bản mã hoá (xem [Crypto]); timeline không hiện nội dung. */
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false
)
