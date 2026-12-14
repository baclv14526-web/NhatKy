package com.nhatky.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Lưu ảnh nền vào bộ nhớ riêng của app (đã thu nhỏ) để không phụ thuộc ảnh gốc. */
object ImageStore {
    fun dir(context: Context): File = File(context.filesDir, "backgrounds").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    fun delete(context: Context, name: String?) {
        if (name != null) file(context, name).delete()
    }

    fun saveFromUri(context: Context, uri: Uri, maxSide: Int = 1280): String {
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
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        return name
    }
}
