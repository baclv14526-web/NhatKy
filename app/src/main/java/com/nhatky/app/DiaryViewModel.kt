package com.nhatky.app

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nhatky.app.data.AppDatabase
import com.nhatky.app.data.BackupManager
import com.nhatky.app.data.BiometricAuth
import com.nhatky.app.data.Crypto
import com.nhatky.app.data.DiaryColors
import com.nhatky.app.data.DiaryEntry
import com.nhatky.app.data.Hashtags
import com.nhatky.app.data.Media
import com.nhatky.app.data.MediaLimitException
import com.nhatky.app.data.SortMode
import com.nhatky.app.data.TagCount
import com.nhatky.app.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

data class EditorState(
    val id: String? = null,
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val bgColor: Int = DiaryColors.default,
    val bgImage: String? = null,
    val originalImage: String? = null,
    /** Ảnh/video đính kèm hiện tại và lúc mở bài (để biết tệp nào cần dọn). */
    val media: List<String> = emptyList(),
    val originalMedia: List<String> = emptyList(),
    val editCount: Int = 0,
    val pinned: Boolean = false,
    /** Bảo mật: khi lưu, nội dung được mã hoá bằng [password]. */
    val locked: Boolean = false,
    val password: String? = null,
    /** Trạng thái lúc mở bài (nội dung đã giải mã), dùng để biết có thay đổi hay không. */
    val originalText: String = "",
    val originalLocked: Boolean = false,
    val originalPassword: String? = null
)

/** Bộ lọc + sắp xếp hiện tại. [version] tăng mỗi lần người dùng đổi lọc/sắp xếp. */
data class ListQuery(
    val tag: String? = null,
    val sort: SortMode = SortMode.NEWEST,
    val seed: Long = 1L,
    val version: Int = 0
)

/** Một trang dữ liệu kèm version của truy vấn đã sinh ra nó (để UI biết lúc nào cuộn lên đầu). */
data class PageState(val version: Int = 0, val items: List<DiaryEntry> = emptyList())

class DiaryViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    private val dao = AppDatabase.get(ctx).dao()

    // ---------- Phân trang ----------
    /** Số bài đang được phép đọc từ DB. Mỗi lần "load more" tăng thêm PAGE_SIZE. */
    private val limit = MutableStateFlow(PAGE_SIZE)

    /** Chỉ các bài đã tải (10, 20, 30, ...). Vẫn tự cập nhật khi thêm / sửa / xoá. */
    private val query = MutableStateFlow(ListQuery())
    val listQuery: StateFlow<ListQuery> = query

    @OptIn(ExperimentalCoroutinesApi::class)
    val page: StateFlow<PageState> = combine(query, limit) { q, lim -> q to lim }
        .flatMapLatest { (q, lim) ->
            dao.observePage(q.tag, q.sort.code, q.seed, lim).map { PageState(q.version, it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PageState())

    /** Tổng số bài khớp bộ lọc hiện tại (để biết còn bài để tải hay không). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val totalCount: StateFlow<Int> = query
        .map { it.tag }
        .distinctUntilChanged()
        .flatMapLatest { dao.observeCount(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Tổng số bài viết: tính cả bài bảo mật, KHÔNG tính bài trong thùng rác,
     * và không phụ thuộc bộ lọc hashtag.
     */
    val allCount: StateFlow<Int> = dao.observeCount(null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Danh sách hashtag đang dùng kèm số bài (nhiều bài nhất lên đầu). */
    val tagStats: StateFlow<List<TagCount>> = dao.observeTagColumns()
        .map { rows ->
            rows.flatMap { Hashtags.decode(it) }
                .groupingBy { it }.eachCount()
                .map { TagCount(it.key, it.value) }
                .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tag })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setFilter(tag: String?) {
        limit.value = PAGE_SIZE
        query.update { it.copy(tag = tag, version = it.version + 1) }
    }

    /** Chọn lại "Ngẫu nhiên" khi đang ở chế độ ngẫu nhiên sẽ xáo trộn lại. */
    fun setSort(mode: SortMode) {
        limit.value = PAGE_SIZE
        query.update {
            it.copy(
                sort = mode,
                seed = if (mode == SortMode.RANDOM) Random.nextLong(1_000_003L, 2_147_483_646L) else it.seed,
                version = it.version + 1
            )
        }
    }

    // ---------- Chế độ xem bài viết ----------
    private val viewingIdFlow = MutableStateFlow<String?>(null)
    val viewingId: StateFlow<String?> = viewingIdFlow

    /** Bài đang xem; tự cập nhật khi sửa / ghim (đọc thẳng từ DB theo id). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val viewing: StateFlow<DiaryEntry?> = viewingIdFlow
        .flatMapLatest { id -> if (id == null) flowOf(null) else dao.observeById(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Chạm bài trên timeline. Bài bảo mật chưa mở khoá thì quét vân tay (nếu đã bật) hoặc hỏi mật khẩu. */
    fun openView(e: DiaryEntry) {
        when {
            !e.locked || sessionPasswords.containsKey(e.id) -> viewingIdFlow.value = e.id
            BiometricAuth.isAvailable(ctx) && BiometricAuth.isEnabledFor(ctx, e.id) -> biometricTarget = e
            else -> {
                unlockError = false
                unlockTarget = e
            }
        }
    }

    /** Nhập mật khẩu ở hộp thoại. [enrollBiometric]: sau khi mở được thì bật vân tay cho bài này. */
    fun submitUnlock(password: String, enrollBiometric: Boolean = false) {
        val e = unlockTarget ?: return
        unlockWith(e, password, enrollBiometric, fromBiometric = false)
    }

    private fun unlockWith(e: DiaryEntry, password: String, enroll: Boolean, fromBiometric: Boolean) {
        viewModelScope.launch {
            unlockBusy = true
            val plain = withContext(Dispatchers.IO) { Crypto.decrypt(e.content, password) }
            unlockBusy = false
            if (plain == null) {
                if (fromBiometric) {
                    // Mật khẩu cất cho vân tay đã cũ (bài bị đổi mật khẩu): bỏ đi và hỏi lại
                    BiometricAuth.remove(ctx, e.id)
                    Toast.makeText(ctx, "Vân tay không còn hợp lệ cho bài này, hãy nhập mật khẩu", Toast.LENGTH_LONG).show()
                    unlockError = false
                    unlockTarget = e
                } else {
                    unlockError = true
                }
            } else {
                sessionPasswords[e.id] = password
                decrypted[e.id] = plain
                unlockTarget = null
                unlockError = false
                biometricTarget = null
                viewingIdFlow.value = e.id
                if (enroll) enrollRequest = e.id to password
            }
        }
    }

    /** Quét vân tay thành công: [password] là mật khẩu cất trong Keystore. */
    fun biometricUnlocked(password: String) {
        val e = biometricTarget ?: return
        biometricTarget = null
        unlockWith(e, password, enroll = false, fromBiometric = true)
    }

    /** Huỷ quét vân tay / lỗi: chuyển sang hỏi mật khẩu. */
    fun biometricFallback() {
        val e = biometricTarget ?: return
        biometricTarget = null
        unlockError = false
        unlockTarget = e
    }

    fun enrollFinished(ok: Boolean) {
        enrollRequest = null
        Toast.makeText(
            ctx,
            if (ok) "Đã bật mở khóa bằng vân tay cho bài này" else "Chưa bật được vân tay",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun cancelUnlock() {
        unlockTarget = null
        unlockError = false
    }

    /** App ra nền: ghi lại thời điểm. Quay lại sau hơn [LOCK_TIMEOUT_MS] thì khoá lại mọi bài bảo mật. */
    fun onAppBackground() { backgroundAt = System.currentTimeMillis() }

    fun onAppForeground() {
        val t = backgroundAt
        backgroundAt = 0L
        if (t != 0L && System.currentTimeMillis() - t > LOCK_TIMEOUT_MS) lockAll()
    }

    /** Xoá mật khẩu + nội dung giải mã khỏi RAM; đóng màn xem của bài bảo mật. */
    fun lockAll() {
        if (editor?.locked == true) closeAndAutoSave() // lưu (đã mã hoá) trước khi khoá
        lockGeneration++
        sessionPasswords.clear()
        decrypted.clear()
        unlockTarget = null
        if (viewing.value?.locked == true) viewingIdFlow.value = null
    }

    fun closeView() { viewingIdFlow.value = null }

    /** Các bài trong thùng rác (mới xoá nằm trên). */
    val trash: StateFlow<List<DiaryEntry>> = dao.observeTrash()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trashCount: StateFlow<Int> = dao.observeTrashCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Đang tải thêm một trang (UI hiện vòng quay ở cuối danh sách). */
    var loadingMore by mutableStateOf(false)
        private set

    /**
     * Tải thêm 1 trang. Chỉ chạy khi trang trước đã tải xong và DB vẫn còn bài.
     * Quy trình: bật vòng quay -> chờ một chút để người dùng kịp thấy -> đọc thêm từ DB
     * -> chờ dữ liệu mới về -> tắt vòng quay (lúc này bài mới mới hiện ra).
     */
    fun loadMore() {
        if (loadingMore) return
        val loaded = page.value.items.size
        if (loaded >= limit.value && loaded < totalCount.value) {
            loadingMore = true
            viewModelScope.launch {
                delay(LOAD_MORE_SPINNER_MS)
                limit.update { it + PAGE_SIZE }
                withTimeoutOrNull(5_000) {
                    page.first { it.items.size >= limit.value || it.items.size >= totalCount.value }
                }
                loadingMore = false
            }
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

    /** Tệp ảnh/video mới thêm trong phiên soạn hiện tại. */
    private val sessionMedia = mutableSetOf<String>()

    // ---------- Bài viết bảo mật ----------
    /** Mật khẩu đã nhập đúng trong phiên (id bài -> mật khẩu). Chỉ nằm trong RAM, xoá khi khoá lại. */
    private val sessionPasswords = mutableMapOf<String, String>()

    /** Nội dung đã giải mã để hiện ở màn xem (id bài -> nội dung). Chỉ nằm trong RAM. */
    val decrypted = mutableStateMapOf<String, String>()

    /** Bài đang chờ nhập mật khẩu (hiện hộp thoại). */
    var unlockTarget by mutableStateOf<DiaryEntry?>(null)
        private set
    var unlockError by mutableStateOf(false)
        private set
    var unlockBusy by mutableStateOf(false)
        private set

    /** Bài đang chờ quét vân tay (DiaryApp sẽ hiện BiometricPrompt). */
    var biometricTarget by mutableStateOf<DiaryEntry?>(null)
        private set

    /** (id bài, mật khẩu) đang chờ quét vân tay để bật tính năng. */
    var enrollRequest by mutableStateOf<Pair<String, String>?>(null)
        private set

    private var backgroundAt = 0L
    private var lockGeneration = 0

    private fun toast(msg: String) { _messages.tryEmit(msg) }

    // ---------- Soạn bài ----------
    fun openNew(initialText: String = "") {
        sessionImages.clear()
        sessionMedia.clear()
        editor = EditorState(text = initialText)
    }

    fun openEdit(e: DiaryEntry) {
        val plain = if (e.locked) decrypted[e.id] else e.content
        val pw = if (e.locked) sessionPasswords[e.id] else null
        if (plain == null || (e.locked && pw == null)) {
            toast("Hãy mở khóa bài viết trước khi sửa")
            return
        }
        sessionImages.clear()
        sessionMedia.clear()
        editor = EditorState(
            id = e.id, text = plain, createdAt = e.createdAt,
            bgColor = e.bgColor, bgImage = e.bgImage, originalImage = e.bgImage,
            editCount = e.editCount, pinned = e.pinnedAt != null,
            media = Media.decode(e.media), originalMedia = Media.decode(e.media),
            locked = e.locked, password = pw,
            originalText = plain, originalLocked = e.locked, originalPassword = pw
        )
    }

    /**
     * Thêm ảnh/video (nhiều tệp) vào bài đang soạn.
     * Giới hạn mỗi bài: 50 ảnh, 10 video, mỗi video tối đa 300 MB; tệp vượt giới hạn bị bỏ qua
     * và app báo một thông báo tổng hợp ở cuối.
     */
    fun addMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            var skippedPhotos = 0
            var skippedVideos = 0
            var tooBig = 0
            var failed = 0
            for (uri in uris) {
                val isVideo = Media.isVideoUri(ctx, uri)
                val before = editor ?: break
                if (!Media.canAdd(before.media, isVideo)) {
                    if (isVideo) skippedVideos++ else skippedPhotos++
                    continue
                }
                val r = withContext(Dispatchers.IO) { runCatching { Media.saveFromUri(ctx, uri) } }
                val name = r.getOrNull()
                if (name == null) {
                    if (r.exceptionOrNull() is MediaLimitException) tooBig++ else failed++
                    continue
                }
                val cur = editor
                if (cur == null) {
                    Media.delete(ctx, listOf(name))
                    break
                }
                if (!Media.canAdd(cur.media, isVideo)) { // phòng khi có nhiều lần thêm chạy song song
                    Media.delete(ctx, listOf(name))
                    if (isVideo) skippedVideos++ else skippedPhotos++
                    continue
                }
                sessionMedia += name
                editor = cur.copy(media = cur.media + name)
            }
            busy = false
            val notes = buildList {
                if (skippedPhotos > 0) add("Bỏ qua $skippedPhotos ảnh (tối đa ${Media.MAX_PHOTOS} ảnh/bài)")
                if (skippedVideos > 0) add("Bỏ qua $skippedVideos video (tối đa ${Media.MAX_VIDEOS} video/bài)")
                if (tooBig > 0) add("Bỏ qua $tooBig video quá ${Media.MAX_VIDEO_MB} MB")
                if (failed > 0) add("Không thêm được $failed tệp")
            }
            if (notes.isNotEmpty()) toast(notes.joinToString("\n"))
        }
    }

    fun removeMedia(name: String) {
        val cur = editor ?: return
        if (sessionMedia.remove(name)) Media.delete(ctx, listOf(name)) // tệp cũ chỉ bị xoá khi lưu
        editor = cur.copy(media = cur.media - name)
    }

    /** Bật bảo mật (hoặc đổi mật khẩu) cho bài đang soạn. */
    fun setPassword(password: String) {
        val cur = editor ?: return
        editor = cur.copy(locked = true, password = password)
    }

    /** Tắt bảo mật: khi lưu, nội dung được lưu dạng thường. */
    fun disableLock() {
        val cur = editor ?: return
        editor = cur.copy(locked = false, password = null)
    }

    fun togglePinEditing() {
        val cur = editor ?: return
        editor = cur.copy(pinned = !cur.pinned)
    }

    /** Chạm chip tâm trạng: thêm / bỏ #hashtag trong nội dung. */
    fun toggleTag(tag: String) {
        val cur = editor ?: return
        val has = Hashtags.extract(cur.text).contains(tag)
        editor = cur.copy(text = if (has) Hashtags.remove(cur.text, tag) else Hashtags.append(cur.text, tag))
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
        Media.delete(ctx, sessionMedia.toList())
        sessionMedia.clear()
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
        val existing = s.id?.let { id -> page.value.items.firstOrNull { it.id == id } }
        val unchanged = existing != null &&
            s.text.trim() == s.originalText.trim() &&
            existing.bgColor == s.bgColor &&
            existing.bgImage == s.bgImage &&
            (existing.pinnedAt != null) == s.pinned &&
            existing.media == Media.encode(s.media) &&
            s.locked == s.originalLocked && s.password == s.originalPassword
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
        val keepMedia = s.media.toSet()
        Media.delete(ctx, sessionMedia.filter { it !in keepMedia })
        Media.delete(ctx, s.originalMedia.filter { it !in keepMedia })
        sessionMedia.clear()
        if (s.originalImage != null && s.originalImage != keep) ImageStore.delete(ctx, s.originalImage)
        editor = null
        val gen = lockGeneration
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
val old = s.id?.let { dao.getById(it) }
            val content = s.text.trim()
            val pw = s.password
            if (s.locked && pw == null) return@launch
            val contentChanged = old == null || content != s.originalText.trim() ||
                old.bgColor != s.bgColor || old.bgImage != keep ||
                old.media != Media.encode(s.media)
            val pinChanged = old != null && (old.pinnedAt != null) != s.pinned
            val lockChanged = old != null && (old.locked != s.locked || s.password != s.originalPassword)
            if (old != null && !contentChanged && !pinChanged && !lockChanged) return@launch
            // Bài bảo mật: mã hoá lại khi nội dung / mật khẩu đổi; không đổi thì giữ nguyên bản mã cũ
            val stored = when {
                !s.locked -> content
                old == null || contentChanged || lockChanged -> Crypto.encrypt(content, pw ?: "")
                else -> old?.content ?: content
            }
            val entry = DiaryEntry(
                content = stored,
                createdAt = s.createdAt,
                updatedAt = if (contentChanged || old == null) now else old.updatedAt,
                bgColor = s.bgColor,
                bgImage = keep,
                tags = if (s.locked) null else Hashtags.encode(Hashtags.extract(content)), // bài bảo mật không lộ hashtag
                editCount = if (old != null && contentChanged) old.editCount + 1 else (old?.editCount ?: 0),
                pinnedAt = if (s.pinned) (old?.pinnedAt ?: now) else null,
                media = Media.encode(s.media),
                locked = s.locked
            )
            val saved = if (old != null) entry.copy(id = old.id) else entry
            dao.upsert(saved)
            if (lockChanged) BiometricAuth.remove(ctx, saved.id) // mật khẩu đã đổi hoặc tắt bảo mật
            // Cập nhật bản giải mã / mật khẩu trong phiên (trừ khi app vừa bị khoá lại)
            withContext(Dispatchers.Main) {
                if (gen == lockGeneration) {
                    if (s.locked) {
                        sessionPasswords[saved.id] = pw ?: ""
                        decrypted[saved.id] = content
                    } else {
                        sessionPasswords.remove(saved.id)
                        decrypted.remove(saved.id)
                    }
                }
            }
        }
    }

    /** Xoá bài đang sửa = chuyển vào thùng rác (giữ nguyên ảnh nền để còn khôi phục được). */
    fun deleteEditing() {
        val s = editor ?: return
        sessionImages.forEach { ImageStore.delete(ctx, it) } // chỉ ảnh mới chọn trong phiên này
        sessionImages.clear()
        Media.delete(ctx, sessionMedia.toList())
        sessionMedia.clear()
        editor = null
        viewingIdFlow.value = null // bài đã vào thùng rác: đóng luôn màn xem
        s.id?.let { sessionPasswords.remove(it); decrypted.remove(it) }
        if (s.id != null) {
            viewModelScope.launch(Dispatchers.IO) { dao.moveToTrash(s.id, System.currentTimeMillis()) }
            Toast.makeText(ctx, "Đã chuyển vào thùng rác (giữ $TRASH_RETENTION_DAYS ngày)", Toast.LENGTH_SHORT).show()
        }
    }

    /** Ghim / bỏ ghim ngay từ timeline. Bài ghim nằm đầu danh sách. */
    fun togglePin(e: DiaryEntry) {
        val pin = e.pinnedAt == null
        viewModelScope.launch(Dispatchers.IO) {
            dao.setPinnedAt(e.id, if (pin) System.currentTimeMillis() else null)
        }
        Toast.makeText(ctx, if (pin) "Đã ghim lên đầu trang" else "Đã bỏ ghim", Toast.LENGTH_SHORT).show()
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
            Media.delete(ctx, Media.decode(e.media))
            BiometricAuth.remove(ctx, e.id)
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
        list.forEach {
            ImageStore.delete(ctx, it.bgImage)
            Media.delete(ctx, Media.decode(it.media))
            BiometricAuth.remove(ctx, it.id)
        }
        list.map { it.id }.chunked(500).forEach { dao.deleteByIds(it) }
    }

    /** Viết nhanh: lưu ngay với thời gian hiện tại. */
    fun quickAdd(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            dao.upsert(
                DiaryEntry(
                    content = t, createdAt = now, updatedAt = now, bgColor = DiaryColors.default,
                    tags = Hashtags.encode(Hashtags.extract(t))
                )
            )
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

        /** Thời gian tối thiểu hiện vòng quay khi tải thêm (ms), để người dùng nhận ra app đang tải. */
        const val LOAD_MORE_SPINNER_MS = 450L

        /** Ra khỏi app quá lâu như vậy thì khoá lại các bài bảo mật đã mở. */
        const val LOCK_TIMEOUT_MS = 60_000L
        const val TRASH_RETENTION_DAYS = 30
        const val TRASH_RETENTION_MS = TRASH_RETENTION_DAYS * 24L * 60 * 60 * 1000
    }
}
