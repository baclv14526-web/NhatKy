package com.nhatky.app.data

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
    val deletedAt: Long? = null
)
