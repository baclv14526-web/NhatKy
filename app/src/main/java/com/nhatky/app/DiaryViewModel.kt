package com.nhatky.app

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nhatky.app.data.AppDatabase
import com.nhatky.app.data.BackupManager
import com.nhatky.app.data.DiaryColors
import com.nhatky.app.data.DiaryEntry
import com.nhatky.app.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorState(
    val id: String? = null,
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val bgColor: Int = DiaryColors.default,
    val bgImage: String? = null,
    val originalImage: String? = null
)

class DiaryViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val dao = AppDatabase.get(ctx).dao()

    // ---------- Phân trang ----------
    /** Số bài đang được phép đọc từ DB. Mỗi lần "load more" tăng thêm PAGE_SIZE. */
    private val limit = MutableStateFlow(PAGE_SIZE)

    /** Chỉ các bài đã tải (10, 20, 30, ...). Vẫn tự cập nhật khi thêm / sửa / xoá. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<DiaryEntry>> = limit
        .flatMapLatest { dao.observePage(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Tổng số bài trong DB (để biết còn bài để tải hay không). */
    val totalCount: StateFlow<Int> = dao.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Các bài trong thùng rác (mới xoá nằm trên). */
    val trash: StateFlow<List<DiaryEntry>> = dao.observeTrash()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trashCount: StateFlow<Int> = dao.observeTrashCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Tải thêm 1 trang. Chỉ tăng khi trang trước đã tải xong và DB vẫn còn bài. */
    fun loadMore() {
        val loaded = entries.value.size
        if (loaded >= limit.value && loaded < totalCount.value) {
            limit.update { it + PAGE_SIZE }
        }
    }

    var editor by mutableStateOf<EditorState?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var showTrash by mutableStateOf(false)
        private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    /** Ảnh mới chọn trong phiên soạn hiện tại (để dọn rác nếu huỷ / đổi ảnh). */
    private val sessionImages = mutableSetOf<String>()

    private fun toast(msg: String) { _messages.tryEmit(msg) }

    // ---------- Soạn bài ----------
    fun openNew(initialText: String = "") {
        sessionImages.clear()
        editor = EditorState(text = initialText)
    }

    fun openEdit(e: DiaryEntry) {
        sessionImages.clear()
        editor = EditorState(
            id = e.id, text = e.content, createdAt = e.createdAt,
            bgColor = e.bgColor, bgImage = e.bgImage, originalImage = e.bgImage
        )
    }

    fun onText(t: String) { editor = editor?.copy(text = t) }

    fun appendText(t: String) {
        val cur = editor ?: return
        editor = cur.copy(text = if (cur.text.isBlank()) t else cur.text.trimEnd() + " " + t)
    }

    fun onColor(color: Int) {
        val cur = editor ?: return
        dropSessionImage(cur.bgImage)
        editor = cur.copy(bgColor = color, bgImage = null)
    }

    fun removeImage() {
        val cur = editor ?: return
        dropSessionImage(cur.bgImage)
        editor = cur.copy(bgImage = null)
    }

    fun pickImage(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { ImageStore.saveFromUri(ctx, uri) } }
            result.onSuccess { name ->
                val cur = editor
                if (cur == null) {
                    ImageStore.delete(ctx, name)
                } else {
                    dropSessionImage(cur.bgImage)
                    sessionImages += name
                    editor = cur.copy(bgImage = name)
                }
            }.onFailure { toast("Không mở được ảnh: ${it.message}") }
        }
    }

    private fun dropSessionImage(name: String?) {
        if (name != null && sessionImages.remove(name)) ImageStore.delete(ctx, name)
    }

    fun closeEditor() {
        sessionImages.forEach { ImageStore.delete(ctx, it) }
        sessionImages.clear()
        editor = null
    }

    /**
     * Bấm Back / nút quay lại: tự động lưu nếu có thay đổi.
     * - Nội dung trống: không lưu, giữ nguyên bài cũ (hoặc bỏ bài mới).
     * - Bài cũ không đổi gì: chỉ đóng, không cập nhật thời gian sửa.
     */
    fun closeAndAutoSave() {
        val s = editor ?: return
        if (s.text.isBlank()) { closeEditor(); return }
        val existing = s.id?.let { id -> entries.value.firstOrNull { it.id == id } }
        val unchanged = existing != null &&
            existing.content == s.text.trim() &&
            existing.bgColor == s.bgColor &&
            existing.bgImage == s.bgImage
        if (unchanged) { closeEditor(); return }
        saveEditor()
        Toast.makeText(ctx, "Đã tự động lưu", Toast.LENGTH_SHORT).show()
    }

    fun saveEditor() {
        val s = editor ?: return
        if (s.text.isBlank()) { toast("Hãy nhập nội dung trước khi lưu"); return }
        val keep = s.bgImage
        sessionImages.filter { it != keep }.forEach { ImageStore.delete(ctx, it) }
        sessionImages.clear()
        if (s.originalImage != null && s.originalImage != keep) ImageStore.delete(ctx, s.originalImage)
        editor = null
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val base = DiaryEntry(
                content = s.text.trim(), createdAt = s.createdAt, updatedAt = now,
                bgColor = s.bgColor, bgImage = keep
            )
            dao.upsert(if (s.id != null) base.copy(id = s.id) else base)
        }
    }

    /** Xoá bài đang sửa = chuyển vào thùng rác (giữ nguyên ảnh nền để còn khôi phục được). */
    fun deleteEditing() {
        val s = editor ?: return
        sessionImages.forEach { ImageStore.delete(ctx, it) } // chỉ ảnh mới chọn trong phiên này
        sessionImages.clear()
        editor = null
        if (s.id != null) {
            viewModelScope.launch(Dispatchers.IO) { dao.moveToTrash(s.id, System.currentTimeMillis()) }
            Toast.makeText(ctx, "Đã chuyển vào thùng rác (giữ $TRASH_RETENTION_DAYS ngày)", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Thùng rác ----------
    fun openTrash() {
        showTrash = true
        purgeExpired()
    }

    fun closeTrash() { showTrash = false }

    fun restore(e: DiaryEntry) {
        viewModelScope.launch(Dispatchers.IO) { dao.restore(e.id) }
        toast("Đã khôi phục bài viết")
    }

    fun deleteForever(e: DiaryEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            ImageStore.delete(ctx, e.bgImage)
            dao.deleteById(e.id)
        }
        toast("Đã xoá vĩnh viễn")
    }

    fun emptyTrash() {
        viewModelScope.launch(Dispatchers.IO) { removeForever(dao.getTrashed()) }
        toast("Đã dọn sạch thùng rác")
    }

    /** Xoá vĩnh viễn các bài nằm trong thùng rác quá 30 ngày. */
    fun purgeExpired() {
        viewModelScope.launch(Dispatchers.IO) {
            removeForever(dao.getExpired(System.currentTimeMillis() - TRASH_RETENTION_MS))
        }
    }

    private suspend fun removeForever(list: List<DiaryEntry>) {
        list.forEach { ImageStore.delete(ctx, it.bgImage) }
        list.map { it.id }.chunked(500).forEach { dao.deleteByIds(it) }
    }

    /** Viết nhanh: lưu ngay với thời gian hiện tại. */
    fun quickAdd(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            dao.upsert(DiaryEntry(content = t, createdAt = now, updatedAt = now, bgColor = DiaryColors.default))
        }
    }

    // ---------- Import / Export ----------
    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) {
                runCatching { BackupManager.export(ctx, uri, dao.getAll()) }
            }
            busy = false
            r.onSuccess { toast("Đã xuất $it bài viết") }
                .onFailure { toast("Xuất thất bại: ${it.message}") }
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) {
                runCatching { BackupManager.import(ctx, uri, dao) }
            }
            busy = false
            r.onSuccess { toast("Đã nhập $it bài viết") }
                .onFailure { toast("Nhập thất bại: ${it.message}") }
        }
    }

    init {
        purgeExpired() // dọn thùng rác mỗi lần mở app
    }

    companion object {
        const val PAGE_SIZE = 10
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24L * 60 * 60 * 1000
    }
}
