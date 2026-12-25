package com.nhatky.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nhatky.app.DiaryViewModel
import com.nhatky.app.EditorState
import com.nhatky.app.data.DiaryColors
import com.nhatky.app.data.Hashtags
import com.nhatky.app.data.Media
import com.nhatky.app.data.ImageStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Số tâm trạng hiện sẵn khi để thu gọn. */
private const val COLLAPSED_MOODS = 12

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: DiaryViewModel, s: EditorState) {
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var confirmDelete by remember { mutableStateOf(false) }
    var showSetPw by remember { mutableStateOf(false) }
    val startVoice = rememberVoiceInput { vm.appendText(it) }
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(vm::pickImage) }
    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris -> vm.addMedia(uris) }
    val mediaLoader = rememberMediaLoader()

    val fmt = remember { SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", Locale("vi", "VN")) }
    val image = s.bgImage
    val bg = Color(s.bgColor)
    val fg = if (image != null) Color.White else DiaryColors.textOn(bg)
    val tagColor = DiaryColors.hashtagOn(fg)
    val usedTags = remember(s.text) { Hashtags.extract(s.text) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (s.id == null) "Viết nhật ký" else "Sửa nhật ký") },
                navigationIcon = {
                    IconButton(onClick = vm::closeAndAutoSave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = vm::togglePinEditing) {
                        Icon(
                            Icons.Default.PushPin,
                            if (s.pinned) "Bỏ ghim" else "Ghim lên đầu trang",
                            tint = if (s.pinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (s.id != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Xoá") }
                    }
                    IconButton(onClick = vm::saveEditor) { Icon(Icons.Default.Check, "Lưu") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                fmt.format(Date(s.createdAt)).replaceFirstChar { it.uppercase() } +
                    " · " + wordCount(s.text) + " chữ" +
                    (if (s.editCount > 0) " · đã sửa ${s.editCount} lần" else ""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Khung soạn thảo hiển thị đúng nền sẽ lưu (WYSIWYG)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)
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
                TextField(
                    value = s.text,
                    onValueChange = vm::onText,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
                    placeholder = { Text("Hôm nay có gì đáng nhớ?", color = fg.copy(alpha = 0.6f)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = fg),
                    visualTransformation = HashtagTransformation(tagColor),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = fg
                    )
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = startVoice) {
                    Icon(Icons.Default.Mic, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Nói")
                }
                OutlinedButton(onClick = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Icon(Icons.Default.Image, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ảnh nền")
                }
                if (image != null) TextButton(onClick = vm::removeImage) { Text("Bỏ ảnh") }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bảo mật bằng mật khẩu", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Nội dung được mã hoá; timeline chỉ hiện ổ khóa. Quên mật khẩu sẽ không đọc lại được.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = s.locked,
                    onCheckedChange = { on -> if (on) showSetPw = true else vm.disableLock() }
                )
            }
            if (s.locked) {
                TextButton(onClick = { showSetPw = true }) { Text("Đổi mật khẩu") }
            }

            Text("Ảnh / Video đính kèm", style = MaterialTheme.typography.titleSmall)
            val photoCount = s.media.count { !Media.isVideo(it) }
            val videoCount = s.media.count { Media.isVideo(it) }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = {
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }, enabled = photoCount < Media.MAX_PHOTOS || videoCount < Media.MAX_VIDEOS) {
                    Icon(Icons.Default.AddPhotoAlternate, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm")
                }
                s.media.forEach { name ->
                    MediaThumb(
                        file = Media.file(ctx, name),
                        isVideo = Media.isVideo(name),
                        loader = mediaLoader,
                        onRemove = { vm.removeMedia(name) }
                    )
                }
            }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "Ảnh $photoCount/${Media.MAX_PHOTOS} · Video $videoCount/${Media.MAX_VIDEOS} " +
                    "(mỗi video tối đa ${Media.MAX_VIDEO_MB} MB)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Ảnh/video chỉ hiện khi xem chi tiết hoặc sửa bài, không hiện trên timeline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Tâm trạng", style = MaterialTheme.typography.titleSmall)
            var moodsExpanded by remember { mutableStateOf(false) }
            // Thu gọn: 12 mục đầu + các mục đang được chọn (để luôn thấy mình đã chọn gì)
            val visibleMoods = if (moodsExpanded) Hashtags.moods else
                Hashtags.moods.take(COLLAPSED_MOODS) +
                    Hashtags.moods.drop(COLLAPSED_MOODS).filter { it.tag in usedTags }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleMoods.forEach { m ->
                    FilterChip(
                        selected = m.tag in usedTags,
                        onClick = { vm.toggleTag(m.tag) },
                        label = { Text(m.emoji + " " + m.label) }
                    )
                }
            }
            TextButton(onClick = { moodsExpanded = !moodsExpanded }) {
                Text(if (moodsExpanded) "Thu gọn" else "Xem tất cả ${Hashtags.moods.size} tâm trạng")
            }
            Text(
                "Chạm để thêm #hashtag, hoặc tự gõ #hashtag bất kỳ vào nội dung.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Màu nền", style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DiaryColors.palette.forEach { c ->
                    val selected = image == null && s.bgColor == c
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                if (selected) 3.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                            .clickable { vm.onColor(c) }
                    )
                }
            }
        }
    }

    if (showSetPw) {
        SetPasswordDialog(
            onConfirm = { vm.setPassword(it); showSetPw = false },
            onCancel = { showSetPw = false }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Chuyển vào thùng rác?") },
            text = { Text("Bạn có thể khôi phục bài viết trong thùng rác trong vòng 30 ngày.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteEditing() }) { Text("Chuyển") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Huỷ") } }
        )
    }
}
