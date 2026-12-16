package com.nhatky.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nhatky.app.DiaryViewModel

/**
 * Luồng màn hình: Timeline → (chạm bài) Xem → (nút Sửa) Soạn.
 * Back ở Soạn sẽ tự lưu rồi quay lại màn Xem; Back ở Xem quay lại Timeline.
 */
@Composable
fun DiaryApp(vm: DiaryViewModel = viewModel()) {
    val editor = vm.editor
    val viewingId by vm.viewingId.collectAsStateWithLifecycle()

    BackHandler(enabled = editor != null) { vm.closeAndAutoSave() }
    BackHandler(enabled = editor == null && viewingId != null) { vm.closeView() }
    BackHandler(enabled = editor == null && viewingId == null && vm.showTrash) { vm.closeTrash() }

    when {
        editor != null -> EditorScreen(vm, editor)
        viewingId != null -> ViewScreen(vm)
        vm.showTrash -> TrashScreen(vm)
        else -> TimelineScreen(vm)
    }
}
