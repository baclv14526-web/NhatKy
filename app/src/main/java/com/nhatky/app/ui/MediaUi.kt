package com.nhatky.app.ui

import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.viewinterop.AndroidView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import java.io.File

/** ImageLoader biết lấy khung hình đầu của video làm ảnh xem trước. */
@Composable
fun rememberMediaLoader(): ImageLoader {
    val ctx = LocalContext.current
    return remember {
        ImageLoader.Builder(ctx).components { add(VideoFrameDecoder.Factory()) }.build()
    }
}

/** Ô vuông xem trước (ảnh hoặc khung đầu video) kèm nút ✕ để gỡ — dùng ở màn soạn. */
@Composable
fun MediaThumb(file: File, isVideo: Boolean, loader: ImageLoader, onRemove: () -> Unit) {
    Box(
        Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.08f))
    ) {
        AsyncImage(
            model = file,
            contentDescription = null,
            imageLoader = loader,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (isVideo) {
            Icon(
                Icons.Default.PlayArrow, null, tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
        ) {
            Icon(Icons.Default.Close, "Gỡ", tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/** Video phát ngay trong trang: hiện khung đầu + nút ▶, chạm để phát (có thanh điều khiển). */
@Composable
fun VideoPlayer(file: File, modifier: Modifier = Modifier) {
    val loader = rememberMediaLoader()
    var playing by remember(file) { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
        if (!playing) {
            AsyncImage(
                model = file,
                contentDescription = null,
                imageLoader = loader,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize()
            )
            IconButton(
                onClick = { playing = true },
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(Icons.Default.PlayArrow, "Phát", tint = Color.White, modifier = Modifier.size(40.dp))
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoPath(file.path)
                        setOnPreparedListener { start() }
                    }
                },
                onRelease = { it.stopPlayback() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
