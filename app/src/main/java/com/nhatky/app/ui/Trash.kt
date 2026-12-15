package com.nhatky.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nhatky.app.DiaryViewModel
import com.nhatky.app.data.DiaryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(vm: DiaryViewModel) {
    val items by vm.trash.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmForever by remember { mutableStateOf<DiaryEntry?>(null) }
    val now = remember(items) { System.currentTimeMillis() }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Thùng rác") },
                navigationIcon = {
                    IconButton(onClick = vm::closeTrash) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) { Text("Dọn sạch") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Thùng rác trống", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Text(
                        "Bài viết trong thùng rác sẽ tự động bị xoá vĩnh viễn sau ${DiaryViewModel.TRASH_RETENTION_DAYS} ngày.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(items, key = { it.id }) { e ->
                    val deletedAt = e.deletedAt ?: now
                    val remaining = deletedAt + DiaryViewModel.TRASH_RETENTION_MS - now
                    val daysLeft = ((remaining + DAY_MS - 1) / DAY_MS).coerceAtLeast(0)
                    Column {
                        Text(
                            "Viết lúc ${fmt.format(Date(e.createdAt))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        EntryCard(e, Modifier.fillMaxWidth().padding(top = 4.dp), maxLines = 4)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Còn $daysLeft ngày",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { vm.restore(e) }) {
                                Icon(Icons.Default.Restore, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Khôi phục")
                            }
                            TextButton(onClick = { confirmForever = e }) {
                                Text("Xoá vĩnh viễn", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Dọn sạch thùng rác?") },
            text = { Text("Tất cả bài viết trong thùng rác sẽ bị xoá vĩnh viễn và không thể khôi phục.") },
            confirmButton = {
                TextButton(onClick = { confirmEmpty = false; vm.emptyTrash() }) { Text("Xoá hết") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Huỷ") } }
        )
    }

    confirmForever?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmForever = null },
            title = { Text("Xoá vĩnh viễn?") },
            text = { Text("Bài viết này sẽ bị xoá hẳn và không thể khôi phục.") },
            confirmButton = {
                TextButton(onClick = { confirmForever = null; vm.deleteForever(target) }) { Text("Xoá") }
            },
            dismissButton = { TextButton(onClick = { confirmForever = null }) { Text("Huỷ") } }
        )
    }
}
