package com.nhatky.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nhatky.app.DiaryViewModel
import com.nhatky.app.data.BackupManager
import com.nhatky.app.data.DiaryColors
import com.nhatky.app.data.DiaryEntry
import com.nhatky.app.data.ImageStore
import com.nhatky.app.data.Media
import com.nhatky.app.data.SortMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Số chữ tối đa của phần xem trước trên timeline; muốn đọc hết thì chạm vào bài. */
private const val PREVIEW_WORDS = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(vm: DiaryViewModel) {
    val page by vm.page.collectAsStateWithLifecycle()
    val entries = page.items
    val total by vm.totalCount.collectAsStateWithLifecycle()
    val allCount by vm.allCount.collectAsStateWithLifecycle()
    val trashCount by vm.trashCount.collectAsStateWithLifecycle()
    val hasMore = entries.size < total
    val listState = rememberLazyListState()
    val tagStats by vm.tagStats.collectAsStateWithLifecycle()
    val q by vm.listQuery.collectAsStateWithLifecycle()
    val filter = q.tag
    val flat = q.sort == SortMode.RANDOM // ngẫu nhiên: không gom theo ngày để giữ đúng thứ tự xáo
    // Mỗi khi trang dữ liệu mới (do đổi lọc/sắp xếp) hiện ra thì cuộn lên đầu
    LaunchedEffect(page.version) { listState.scrollToItem(0) }

    // Cuộn tới gần cuối danh sách (còn <= 3 mục) thì tải thêm trang tiếp theo
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, entries.size, vm.loadingMore) { if (nearEnd) vm.loadMore() }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var quickText by rememberSaveable { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let(vm::exportTo) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(vm::importFrom) }
    val startVoice = rememberVoiceInput { quickText = joinText(quickText, it) }

    val dayFmt = remember { SimpleDateFormat("EEEE, dd/MM/yyyy", Locale("vi", "VN")) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val pinnedFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val flatFmt = remember { SimpleDateFormat("dd/MM/yy\nHH:mm", Locale.getDefault()) }
    val pinnedList = remember(entries) { entries.filter { it.pinnedAt != null } }
    val grouped = remember(entries) {
        entries.filter { it.pinnedAt == null }.groupBy { dayFmt.format(Date(it.createdAt)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nhật ký") },
                actions = {
                    if (vm.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).height(24.dp).width(24.dp), strokeWidth = 2.dp)
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.SwapVert, "Sắp xếp") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label) },
                                leadingIcon = { if (q.sort == m) Icon(Icons.Default.Check, null) },
                                onClick = { sortMenu = false; vm.setSort(m) }
                            )
                        }
                    }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (trashCount > 0) "Thùng rác ($trashCount)" else "Thùng rác") },
                            onClick = { menu = false; vm.openTrash() }
                        )
                        DropdownMenuItem(
                            text = { Text("Xuất file .zip (máy / Google Drive)") },
                            onClick = { menu = false; exportLauncher.launch(BackupManager.defaultFileName()) }
                        )
                        DropdownMenuItem(
                            text = { Text("Nhập file .zip (máy / Google Drive)") },
                            onClick = {
                                menu = false
                                importLauncher.launch(
                                    arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                                )
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            QuickBar(
                text = quickText,
                onText = { quickText = it },
                onMic = startVoice,
                onSend = { vm.quickAdd(quickText); quickText = "" },
                onExpand = { vm.openNew(quickText); quickText = "" }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
        if (tagStats.isNotEmpty() || filter != null) {
            TagFilterBar(tagStats, filter, vm::setFilter)
        }
        if (allCount > 0) {
            Text(
                buildString {
                    append("Tổng cộng ").append(allCount).append(" bài viết")
                    if (filter != null) append(" · ").append(total).append(" bài với #").append(filter)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (entries.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (filter != null) "Không có bài viết nào với #$filter" else "Chưa có bài viết nào.\nGõ hoặc bấm mic bên dưới để viết nhanh.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (flat) {
                    items(entries, key = { it.id }) { e ->
                        if (e.pinnedAt != null) {
                            PinnedRow(e, pinnedFmt.format(Date(e.createdAt)), onPin = { vm.togglePin(e) }) { vm.openView(e) }
                        } else {
                            TimelineRow(e, flatFmt.format(Date(e.createdAt)), onPin = { vm.togglePin(e) }, labelWidth = 64.dp) { vm.openView(e) }
                        }
                    }
                } else {
                    if (pinnedList.isNotEmpty()) {
                        item(key = "h-pinned") { DayHeader("📌 Đã ghim") }
                        items(pinnedList, key = { it.id }) { e ->
                            PinnedRow(e, pinnedFmt.format(Date(e.createdAt)), onPin = { vm.togglePin(e) }) { vm.openView(e) }
                        }
                    }
                    grouped.forEach { (day, list) ->
                        item(key = "h-$day") { DayHeader(day.replaceFirstChar { it.uppercase() }) }
                        items(list, key = { it.id }) { e ->
                            TimelineRow(e, timeFmt.format(Date(e.createdAt)), onPin = { vm.togglePin(e) }) { vm.openView(e) }
                        }
                    }
                }
                if (vm.loadingMore) { // chỉ hiện vòng quay khi đang tải thêm
                    item(key = "load-more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TimelineRow(entry: DiaryEntry, time: String, onPin: () -> Unit, labelWidth: Dp = 48.dp, onClick: () -> Unit) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val dotColor = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Text(
            time,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(labelWidth).padding(top = 2.dp)
        )
        Canvas(Modifier.width(24.dp).fillMaxHeight()) {
            val cx = size.width / 2
            drawLine(lineColor, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2.dp.toPx())
            drawCircle(dotColor, radius = 6.dp.toPx(), center = Offset(cx, 10.dp.toPx()))
        }
        EntryCard(
            entry, Modifier.weight(1f).padding(bottom = 14.dp),
            previewWords = PREVIEW_WORDS, onTogglePin = onPin, onClick = onClick
        )
    }
}

@Composable
fun EntryCard(
    entry: DiaryEntry,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    /** Nếu khác null: chỉ hiện tối đa ngần này chữ (timeline). null = hiện đầy đủ (màn xem). */
    previewWords: Int? = null,
    /** Hiện biểu tượng ảnh/video + số lượng ở cuối thẻ (timeline). Màn xem đã có thư viện ảnh nên tắt. */
    showMediaBadges: Boolean = true,
    onTogglePin: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    // Bài bảo mật: không hiện nội dung / hashtag / số chữ, chỉ hiện ổ khóa
    if (entry.locked) {
        LockedCard(entry, modifier, onTogglePin, onClick)
        return
    }
    val ctx = LocalContext.current
    val image = entry.bgImage
    val bg = Color(entry.bgColor)
    val fg = if (image != null) Color.White else DiaryColors.textOn(bg)
    val tagColor = DiaryColors.hashtagOn(fg)
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (image != null) {
            AsyncImage(
                model = ImageStore.file(ctx, image),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.38f)))
        }
        val shown = remember(entry.content, previewWords) {
            if (previewWords != null) truncateWords(entry.content, previewWords) else entry.content
        }
        val truncated = shown != entry.content
        val mediaNames = remember(entry.media) { Media.decode(entry.media) }
        val videoCount = mediaNames.count { Media.isVideo(it) }
        val photoCount = mediaNames.size - videoCount
        val footer = remember(entry.content, entry.editCount, truncated) {
            "${wordCount(entry.content)} chữ" +
                (if (entry.editCount > 0) " · đã sửa ${entry.editCount} lần" else "") +
                (if (truncated) " · xem thêm" else "")
        }
        Column(
            Modifier.padding(
                start = 16.dp, top = 16.dp,
                end = if (onTogglePin != null) 44.dp else 16.dp, bottom = 12.dp
            )
        ) {
            Text(
                remember(shown, tagColor) { buildHashtagString(shown, tagColor) },
                color = fg,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 24.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    footer,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showMediaBadges && (photoCount > 0 || videoCount > 0)) {
                    Spacer(Modifier.width(10.dp))
                    if (photoCount > 0) {
                        MediaBadge(Icons.Default.Image, "Có ảnh", photoCount, fg.copy(alpha = 0.85f))
                    }
                    if (photoCount > 0 && videoCount > 0) Spacer(Modifier.width(8.dp))
                    if (videoCount > 0) {
                        MediaBadge(Icons.Default.Videocam, "Có video", videoCount, fg.copy(alpha = 0.85f))
                    }
                }
            }
        }
        if (onTogglePin != null) {
            val pinned = entry.pinnedAt != null
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.align(Alignment.TopEnd).size(40.dp)
            ) {
                Icon(
                    Icons.Default.PushPin,
                    contentDescription = if (pinned) "Bỏ ghim" else "Ghim",
                    tint = if (pinned) fg else fg.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun QuickBar(
    text: String,
    onText: (String) -> Unit,
    onMic: () -> Unit,
    onSend: () -> Unit,
    onExpand: () -> Unit
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.navigationBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(onClick = onExpand) { Icon(Icons.Default.Palette, "Chọn màu / ảnh nền") }
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Hôm nay bạn thế nào?") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp)
            )
            IconButton(onClick = onMic) { Icon(Icons.Default.Mic, "Nói") }
            IconButton(onClick = onSend, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, "Lưu")
            }
        }
    }
}

@Composable
private fun DayHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
    )
}

/**
 * Bài đã ghim: không có đường kẻ / chấm timeline bên trái, thẻ rộng hết chiều ngang cho gọn.
 * Ngày giờ viết hiện thành một dòng nhỏ phía trên thẻ (vì bài ghim đến từ nhiều ngày khác nhau).
 */
@Composable
private fun PinnedRow(entry: DiaryEntry, label: String, onPin: () -> Unit, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        EntryCard(
            entry, Modifier.fillMaxWidth(),
            previewWords = PREVIEW_WORDS, onTogglePin = onPin, onClick = onClick
        )
    }
}

@Composable
private fun LockedCard(
    entry: DiaryEntry,
    modifier: Modifier,
    onTogglePin: (() -> Unit)?,
    onClick: (() -> Unit)?
) {
    val fg = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            Modifier.padding(
                start = 16.dp, top = 16.dp, bottom = 16.dp,
                end = if (onTogglePin != null) 44.dp else 16.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Lock, null, tint = fg)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Bài viết bảo mật", style = MaterialTheme.typography.titleSmall, color = fg)
                Text(
                    "Chạm và nhập mật khẩu để đọc",
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.8f)
                )
            }
        }
        if (onTogglePin != null) {
            val pinned = entry.pinnedAt != null
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.align(Alignment.TopEnd).size(40.dp)
            ) {
                Icon(
                    Icons.Default.PushPin,
                    contentDescription = if (pinned) "Bỏ ghim" else "Ghim",
                    tint = if (pinned) fg else fg.copy(alpha = 0.4f)
                )
            }
        }
    }
}

/** Biểu tượng nhỏ + số lượng, ví dụ 🖼 3 hoặc 🎥 1, báo bài này có ảnh / video đính kèm. */
@Composable
private fun MediaBadge(icon: ImageVector, description: String, count: Int, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text("$count", style = MaterialTheme.typography.labelSmall, color = tint)
    }
}
