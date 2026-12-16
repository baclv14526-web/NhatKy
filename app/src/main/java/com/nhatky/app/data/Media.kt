package com.nhatky.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Vi phạm giới hạn (ví dụ video quá dung lượng). */
class MediaLimitException(message: String) : Exception(message)

/**
 * Ảnh / video đính kèm bài viết. Tệp nằm trong filesDir/media; cột `media` của bài lưu
 * danh sách tên tệp cách nhau bằng dấu phẩy. Loại (ảnh hay video) suy ra từ đuôi tệp.
 */
object Media {
    // ---------- Giới hạn cho mỗi bài viết ----------
    const val MAX_PHOTOS = 50
    const val MAX_VIDEOS = 10
    const val MAX_VIDEO_MB = 300
    const val MAX_VIDEO_BYTES = MAX_VIDEO_MB * 1024L * 1024L

    /** Còn thêm được 1 ảnh (hoặc 1 video) vào danh sách [current] không? */
    fun canAdd(current: List<String>, video: Boolean): Boolean {
        val videos = current.count { isVideo(it) }
        return if (video) videos < MAX_VIDEOS else (current.size - videos) < MAX_PHOTOS
    }

    fun isVideoUri(context: Context, uri: Uri): Boolean =
        context.contentResolver.getType(uri)?.startsWith("video/") == true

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
        val tooBig = MediaLimitException("Video quá $MAX_VIDEO_MB MB")

        // Kiểm tra nhanh theo dung lượng do hệ thống báo (nếu có) để khỏi sao chép vô ích
        val declared = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst() && i >= 0 && !c.isNull(i)) c.getLong(i) else null
            }
        if (declared != null && declared > MAX_VIDEO_BYTES) throw tooBig

        val dest = file(context, name)
        val input = context.contentResolver.openInputStream(uri) ?: error("Không mở được video")
        try {
            input.use { src ->
                FileOutputStream(dest).use { dst ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_VIDEO_BYTES) throw tooBig // đếm thực tế khi chép
                        dst.write(buf, 0, n)
                    }
                }
            }
        } catch (e: Exception) {
            dest.delete() // không để lại tệp dở dang
            throw e
        }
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
