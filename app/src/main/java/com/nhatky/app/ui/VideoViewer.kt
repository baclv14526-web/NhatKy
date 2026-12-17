package com.nhatky.app.ui

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)

private fun speedLabel(s: Float): String = if (s % 1f == 0f) "${s.toInt()}x" else "${s}x"

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

/** Độ dài video (ms), đọc ngầm; null khi chưa đọc xong hoặc không đọc được. */
@Composable
private fun rememberVideoDuration(file: File): Long? {
    val d by produceState<Long?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(file.path)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                } finally {
                    r.release()
                }
            }.getOrNull()
        }
    }
    return d
}

/** Thẻ video kiểu Facebook: khung hình đầu + nút ▶ + thời lượng ở góc dưới phải. */
@Composable
fun VideoCard(file: File, loader: ImageLoader, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val duration = rememberVideoDuration(file)
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = file,
            contentDescription = null,
            imageLoader = loader,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Icon(
            Icons.Default.PlayArrow, "Phát", tint = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .size(56.dp)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .padding(8.dp)
        )
        if (duration != null) {
            Text(
                formatDuration(duration),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Trình phát video toàn màn hình (ExoPlayer) kiểu Facebook:
 *  - chạm để hiện/ẩn điều khiển, chạm đúp bên trái/phải = lùi/tiến 10 giây
 *  - thanh tua + thời gian, nút phát/tạm dừng, video trước/sau trong cùng bài
 *  - tốc độ phát 0.5x · 1x · 1.5x · 2x
 */
@Composable
fun VideoViewer(files: List<File>, startIndex: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val exo = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItems(
                files.map { MediaItem.fromUri(Uri.fromFile(it)) },
                startIndex.coerceIn(0, files.lastIndex.coerceAtLeast(0)),
                0L
            )
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var index by remember { mutableIntStateOf(startIndex) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) } // tăng giá trị này để làm mới bộ đếm tự ẩn
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var speedMenu by remember { mutableStateOf(false) }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                index = exo.currentMediaItemIndex
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { exo.pause() } // ra khỏi app thì tạm dừng

    LaunchedEffect(exo) {
        while (true) {
            position = exo.currentPosition
            val d = exo.duration
            duration = if (d == C.TIME_UNSET) 0L else d
            delay(200)
        }
    }
    // Đang phát thì 3 giây sau tự ẩn điều khiển; tạm dừng/kết thúc thì luôn hiện
    LaunchedEffect(controls, isPlaying, interaction, speedMenu) {
        if (controls && isPlaying && !speedMenu) {
            delay(3000)
            controls = false
        }
    }
    LaunchedEffect(isPlaying) { if (!isPlaying) controls = true }

    fun seekBy(deltaMs: Long) {
        val d = exo.duration
        val max = if (d == C.TIME_UNSET) Long.MAX_VALUE else d
        exo.seekTo((exo.currentPosition + deltaMs).coerceIn(0L, max))
        controls = true
        interaction++
    }

    fun togglePlay() {
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0L)
        if (exo.isPlaying) exo.pause() else exo.play()
        interaction++
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { c -> PlayerView(c).apply { useController = false; player = exo } },
                modifier = Modifier.fillMaxSize()
            )

            // Lớp cảm ứng: chạm = hiện/ẩn điều khiển; chạm đúp trái/phải = lùi/tiến 10 giây
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controls = !controls },
                        onDoubleTap = { o -> seekBy(if (o.x < size.width / 2f) -10_000L else 10_000L) }
                    )
                }
            )

            if (controls) {
                // ----- Thanh trên -----
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .statusBarsPadding()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Đóng", tint = Color.White) }
                    Text(
                        "Video ${index + 1} / ${files.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                // ----- Giữa: video trước | lùi 10s | phát/dừng | tiến 10s | video sau -----
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (files.size > 1) {
                        IconButton(onClick = { exo.seekToPreviousMediaItem(); interaction++ }, enabled = index > 0) {
                            Icon(Icons.Default.SkipPrevious, "Video trước", tint = Color.White.copy(alpha = if (index > 0) 1f else 0.35f))
                        }
                    }
                    IconButton(onClick = { seekBy(-10_000L) }) {
                        Icon(Icons.Default.Replay10, "Lùi 10 giây", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(
                        onClick = { togglePlay() },
                        modifier = Modifier.size(72.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (isPlaying) "Tạm dừng" else "Phát",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    IconButton(onClick = { seekBy(10_000L) }) {
                        Icon(Icons.Default.Forward10, "Tiến 10 giây", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    if (files.size > 1) {
                        IconButton(onClick = { exo.seekToNextMediaItem(); interaction++ }, enabled = index < files.lastIndex) {
                            Icon(Icons.Default.SkipNext, "Video sau", tint = Color.White.copy(alpha = if (index < files.lastIndex) 1f else 0.35f))
                        }
                    }
                }

                // ----- Thanh dưới: thời gian + tua + tốc độ -----
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    val fraction = dragFraction
                        ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                    val shownPos = if (dragFraction != null) (fraction * duration).toLong() else position
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDuration(shownPos), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = fraction,
                            onValueChange = { dragFraction = it; interaction++ },
                            onValueChangeFinished = {
                                dragFraction?.let { f -> exo.seekTo((f * duration).toLong()) }
                                dragFraction = null
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text(formatDuration(duration), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box {
                            TextButton(onClick = { speedMenu = true; interaction++ }) {
                                Icon(Icons.Default.Speed, null, tint = Color.White)
                                Spacer(Modifier.size(6.dp))
                                Text("Tốc độ ${speedLabel(speed)}", color = Color.White)
                            }
                            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                                SPEEDS.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(speedLabel(s)) },
                                        leadingIcon = { if (s == speed) Icon(Icons.Default.Check, null) },
                                        onClick = {
                                            exo.setPlaybackSpeed(s)
                                            speed = s
                                            speedMenu = false
                                            interaction++
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
