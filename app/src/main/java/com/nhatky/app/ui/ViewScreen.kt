package com.nhatky.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhatky.app.DiaryViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Chế độ xem (chỉ đọc). Muốn sửa phải bấm nút "Sửa bài viết". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewScreen(vm: DiaryViewModel) {
    val entry by vm.viewing.collectAsStateWithLifecycle()
    val fmt = remember { SimpleDateFormat("EEEE, dd/MM/yyyy HH:mm", Locale("vi", "VN")) }
    val updatedFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")) }
    val e = entry

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bài viết") },
                navigationIcon = {
                    IconButton(onClick = vm::closeView) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    if (e != null) {
                        IconButton(onClick = { vm.togglePin(e) }) {
                            Icon(
                                Icons.Default.PushPin,
                                if (e.pinnedAt != null) "Bỏ ghim" else "Ghim lên đầu trang",
                                tint = if (e.pinnedAt != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (e != null) {
                ExtendedFloatingActionButton(
                    onClick = { vm.openEdit(e) },
                    icon = { Icon(Icons.Default.Edit, null) },
                    text = { Text("Sửa bài viết") }
                )
            }
        }
    ) { padding ->
        if (e == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    fmt.format(Date(e.createdAt)).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium
                )
                if (e.pinnedAt != null || e.editCount > 0) {
                    Text(
                        buildString {
                            if (e.pinnedAt != null) append("📌 Đã ghim")
                            if (e.editCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("Sửa lần cuối: ").append(updatedFmt.format(Date(e.updatedAt)))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                EntryCard(e, Modifier.fillMaxWidth().heightIn(min = 200.dp))
                Spacer(Modifier.height(72.dp)) // chừa chỗ cho nút nổi
            }
        }
    }
}
