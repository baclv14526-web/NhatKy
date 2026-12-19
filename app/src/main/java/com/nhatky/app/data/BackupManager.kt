package com.nhatky.app.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * File backup .zip gồm:
 *   diary.json          - toàn bộ bài viết
 *   images/<tên file>   - các ảnh nền được dùng
 *
 * Uri do Storage Access Framework cấp nên có thể trỏ tới bộ nhớ máy HOẶC Google Drive.
 */
object BackupManager {
    private const val JSON_NAME = "diary.json"
    private const val IMG_DIR = "images/"
    private const val MEDIA_DIR = "media/"

    fun defaultFileName(): String =
        "nhat-ky-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".zip"

    fun export(context: Context, uri: Uri, entries: List<DiaryEntry>): Int {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("content", e.content)
                    .put("createdAt", e.createdAt)
                    .put("updatedAt", e.updatedAt)
                    .put("bgColor", e.bgColor)
                    .put("bgImage", e.bgImage ?: "")
                    .put("deletedAt", e.deletedAt ?: 0L)
                    .put("editCount", e.editCount)
                    .put("pinnedAt", e.pinnedAt ?: 0L)
                    .put("media", e.media ?: "")
                    .put("locked", e.locked)
            )
        }
        val root = JSONObject()
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("entries", arr)

        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Không mở được file đích")
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(root.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            entries.mapNotNull { it.bgImage }.distinct().forEach { name ->
                val f = ImageStore.file(context, name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry(IMG_DIR + name))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }

            entries.flatMap { Media.decode(it.media) }.distinct().forEach { name ->
                val f = Media.file(context, name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry(MEDIA_DIR + name))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return entries.size
    }

    /** Gộp (merge) vào dữ liệu hiện có: bài trùng id sẽ được ghi đè, bài mới được thêm. */
    suspend fun import(context: Context, uri: Uri, dao: DiaryDao): Int {
        var json: String? = null
        val input = context.contentResolver.openInputStream(uri) ?: error("Không mở được file")
        ZipInputStream(BufferedInputStream(input)).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val name = e.name
                if (!e.isDirectory) {
                    if (name == JSON_NAME) {
                        json = zin.readBytes().toString(Charsets.UTF_8)
                    } else if (name.startsWith(IMG_DIR)) {
                        val safe = File(name).name // chống zip-slip
                        if (safe.isNotBlank()) {
                            FileOutputStream(ImageStore.file(context, safe)).use { zin.copyTo(it) }
                        }
                    } else if (name.startsWith(MEDIA_DIR)) {
                        val safe = File(name).name // chống zip-slip
                        if (safe.isNotBlank()) {
                            FileOutputStream(Media.file(context, safe)).use { zin.copyTo(it) }
                        }
                    }
                }
                zin.closeEntry()
                e = zin.nextEntry
            }
        }

        val text = json ?: error("Không phải file sao lưu nhật ký (thiếu diary.json)")
        val arr = JSONObject(text).getJSONArray("entries")
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val img = o.optString("bgImage", "").takeIf {
                it.isNotBlank() && it != "null" && ImageStore.file(context, it).exists()
            }
            val created = o.getLong("createdAt")
            DiaryEntry(
                id = o.getString("id"),
                content = o.getString("content"),
                createdAt = created,
                updatedAt = o.optLong("updatedAt", created),
                bgColor = o.optInt("bgColor", DiaryColors.default),
                bgImage = img,
                deletedAt = o.optLong("deletedAt", 0L).takeIf { it > 0 },
                locked = o.optBoolean("locked", false),
                tags = if (o.optBoolean("locked", false)) null
                else Hashtags.encode(Hashtags.extract(o.getString("content"))),
                editCount = o.optInt("editCount", 0),
                pinnedAt = o.optLong("pinnedAt", 0L).takeIf { it > 0 },
                media = Media.encode(
                    Media.decode(o.optString("media", "")).filter { Media.file(context, it).exists() }
                )
            )
        }
        dao.upsertAll(list)
        return list.size
    }
}
