package com.nhatky.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Ảnh / video đính kèm bài viết. Tệp nằm trong filesDir/media; cột `media` của bài lưu
 * danh sách tên tệp cách nhau bằng dấu phẩy. Loại (ảnh hay video) suy ra từ đuôi tệp.
 */
object Media {
    private val VIDEO_EXT = setOf("mp4", "3gp", "webm", "mkv", "mov", "m4v")

    fun decode(column: String?): List<String> =
        column?.split(',')?.filter { it.isNotBlank() } ?: emptyList()

    fun encode(names: List<String>): String? =
        if (names.isEmpty()) null else names.joinToString(",")

    fun isVideo(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in VIDEO_EXT

    fun dir(context: Context): File = File(context.filesDir, "media").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    fun delete(context: Context, names: List<String>) {
        names.forEach { file(context, it).delete() }
    }

    /** Sao chép tệp được chọn vào bộ nhớ riêng của app. Ảnh được thu nhỏ; video giữ nguyên. */
    fun saveFromUri(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri).orEmpty()
        return if (mime.startsWith("video/")) saveVideo(context, uri, mime) else saveImage(context, uri)
    }

    private fun saveVideo(context: Context, uri: Uri, mime: String): String {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?.takeIf { it.lowercase() in VIDEO_EXT } ?: "mp4"
        val name = "${UUID.randomUUID()}.$ext"
        val input = context.contentResolver.openInputStream(uri) ?: error("Không mở được video")
        input.use { src -> FileOutputStream(file(context, name)).use { dst -> src.copyTo(dst) } }
        return name
    }

    private fun saveImage(context: Context, uri: Uri, maxSide: Int = 1600): String {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = maxSide.toFloat() / maxOf(w, h)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val name = "${UUID.randomUUID()}.jpg"
        FileOutputStream(file(context, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        return name
    }
}
