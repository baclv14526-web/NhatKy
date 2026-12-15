package com.nhatky.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nhatky.app.DiaryViewModel
import com.nhatky.app.data.BackupManager
import com.nhatky.app.data.DiaryColors
import com.nhatky.app.data.DiaryEntry
import com.nhatky.app.data.ImageStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(vm: DiaryViewModel) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val total by vm.totalCount.collectAsStateWithLifecycle()
    val trashCount by vm.trashCount.collectAsStateWithLifecycle()
    val hasMore = entries.size < total
    val listState = rememberLazyListState()

    // Cuộn tới gần cuối danh sách (còn <= 3 mục) thì tải thêm trang tiếp theo
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, entries.size) { if (nearEnd) vm.loadMore() }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var menu by remember { mutableStateOf(false) }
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
    val grouped = remember(entries) { entries.groupBy { dayFmt.format(Date(it.createdAt)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nhật ký") },
                actions = {
                    if (vm.busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).height(24.dp).width(24.dp), strokeWidth = 2.dp)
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
        if (entries.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Chưa có bài viết nào.\nGõ hoặc bấm mic bên dưới để viết nhanh.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                grouped.forEach { (day, list) ->
                    item(key = "h-$day") {
                        Text(
                            day.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                        )
                    }
                    items(list, key = { it.id }) { e ->
                        TimelineRow(e, timeFmt.format(Date(e.createdAt))) { vm.openEdit(e) }
                    }
                }
                if (hasMore) {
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

@Composable
private fun TimelineRow(entry: DiaryEntry, time: String, onClick: () -> Unit) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val dotColor = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Text(
            time,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp).padding(top = 2.dp)
        )
        Canvas(Modifier.width(24.dp).fillMaxHeight()) {
            val cx = size.width / 2
            drawLine(lineColor, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2.dp.toPx())
            drawCircle(dotColor, radius = 6.dp.toPx(), center = Offset(cx, 10.dp.toPx()))
        }
        EntryCard(entry, Modifier.weight(1f).padding(bottom = 14.dp), onClick = onClick)
    }
}

@Composable
fun EntryCard(
    entry: DiaryEntry,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onClick: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val image = entry.bgImage
    val bg = Color(entry.bgColor)
    val fg = if (image != null) Color.White else DiaryColors.textOn(bg)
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
        Text(
            entry.content,
            color = fg,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(16.dp).heightIn(min = 40.dp)
        )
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
