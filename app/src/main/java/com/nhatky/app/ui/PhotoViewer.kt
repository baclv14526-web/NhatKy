package com.nhatky.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.launch

// ======================================================================
//  Lưới ảnh kiểu Facebook (màn xem bài viết)
//   1 ảnh : một ảnh lớn
//   2 ảnh : 2 ô vuông cạnh nhau
//   3 ảnh : 1 ảnh ngang lớn + 2 ô vuông bên dưới
//   4 ảnh : lưới 2x2
//   5+ ảnh: hàng 2 ô + hàng 3 ô, ô cuối hiện "+N" nếu còn ảnh
// ======================================================================
@Composable
fun PhotoGrid(files: List<File>, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    val gap = 4.dp
    val n = files.size
    if (n == 0) return

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        when {
            n == 1 -> AsyncImage(
                model = files[0],
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clickable { onOpen(0) }
            )

            n == 2 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in 0..1) PhotoCell(files[i], Modifier.weight(1f).aspectRatio(1f)) { onOpen(i) }
            }

            n == 3 -> {
                PhotoCell(files[0], Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { onOpen(0) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in 1..2) PhotoCell(files[i], Modifier.weight(1f).aspectRatio(1f)) { onOpen(i) }
                }
            }

            n == 4 -> {
                for (r in 0..1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0..1) {
                            val i = r * 2 + c
                            PhotoCell(files[i], Modifier.weight(1f).aspectRatio(1f)) { onOpen(i) }
                        }
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in 0..1) PhotoCell(files[i], Modifier.weight(1f).aspectRatio(1f)) { onOpen(i) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in 2..4) {
                        val extra = if (i == 4) n - 5 else 0
                        PhotoCell(files[i], Modifier.weight(1f).aspectRatio(1f), extra) { onOpen(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoCell(file: File, modifier: Modifier, overlayCount: Int = 0, onClick: () -> Unit) {
    Box(modifier.clickable(onClick = onClick)) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (overlayCount > 0) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "+$overlayCount",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ======================================================================
//  Trình xem ảnh toàn màn hình: vuốt trái/phải hoặc bấm ‹ › để chuyển ảnh,
//  chụm 2 ngón / chạm đúp để phóng to - thu nhỏ, kéo để di chuyển khi đã phóng to.
//  Chỉ duyệt các ảnh trong CÙNG một bài viết.
// ======================================================================
@Composable
fun PhotoViewer(files: List<File>, startIndex: Int, onClose: () -> Unit) {
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, files.lastIndex.coerceAtLeast(0)),
        pageCount = { files.size }
    )
    var zoomed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) { zoomed = false }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !zoomed, // đang phóng to thì kéo = di chuyển ảnh, không lật trang
                modifier = Modifier.fillMaxSize()
            ) { page ->
                ZoomableImage(
                    file = files[page],
                    isCurrent = pagerState.currentPage == page,
                    onZoomChange = { zoomed = it }
                )
            }

            // Thanh trên: đóng + số thứ tự
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) { Icon(Icons.Default.Close, "Đóng", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Text(
                    "${pagerState.currentPage + 1} / ${files.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(48.dp)) // cân đối với nút đóng
            }

            // Nút ảnh trước / sau
            if (pagerState.currentPage > 0) {
                IconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Ảnh trước", tint = Color.White) }
            }
            if (pagerState.currentPage < files.lastIndex) {
                IconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Ảnh sau", tint = Color.White) }
            }
        }
    }
}

@Composable
private fun ZoomableImage(file: File, isCurrent: Boolean, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val notifyZoom by rememberUpdatedState(onZoomChange)

    // Rời khỏi trang này thì trả về kích thước gốc
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            // Chạm đúp: phóng to 2.5x tại điểm chạm / thu về 1x
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { tap ->
                    if (scale > 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                        offset = clamp(
                            Offset((box.width / 2f - tap.x) * 1.5f, (box.height / 2f - tap.y) * 1.5f),
                            scale
                        )
                    }
                    notifyZoom(scale > 1f)
                })
            }
            // Chụm 2 ngón để zoom; kéo 1 ngón để di chuyển (chỉ khi đã phóng to,
            // còn ở 1x thì nhường cho thao tác vuốt lật ảnh)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multiTouch = event.changes.size > 1
                        if (multiTouch || scale > 1f) {
                            val newScale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val pan = event.calculatePan()
                            scale = newScale
                            offset = if (newScale <= 1f) Offset.Zero else clamp(offset + pan, newScale)
                            notifyZoom(newScale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}
