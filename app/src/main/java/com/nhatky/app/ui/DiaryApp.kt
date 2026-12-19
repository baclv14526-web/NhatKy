package com.nhatky.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nhatky.app.DiaryViewModel

/**
 * Luồng màn hình: Timeline → (chạm bài) Xem → (nút Sửa) Soạn.
 * Back ở Soạn sẽ tự lưu rồi quay lại màn Xem; Back ở Xem quay lại Timeline.
 * Bài bảo mật: chạm bài sẽ hỏi mật khẩu trước khi vào màn Xem.
 */
@Composable
fun DiaryApp(vm: DiaryViewModel = viewModel()) {
    val editor = vm.editor
    val viewingId by vm.viewingId.collectAsStateWithLifecycle()

    // Ra khỏi app quá lâu rồi quay lại thì khoá lại mọi bài bảo mật
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onAppBackground() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForeground() }

    BackHandler(enabled = editor != null) { vm.closeAndAutoSave() }
    BackHandler(enabled = editor == null && viewingId != null) { vm.closeView() }
    BackHandler(enabled = editor == null && viewingId == null && vm.showTrash) { vm.closeTrash() }

    when {
        editor != null -> EditorScreen(vm, editor)
        viewingId != null -> ViewScreen(vm)
        vm.showTrash -> TrashScreen(vm)
        else -> TimelineScreen(vm)
    }

    vm.unlockTarget?.let {
        PasswordPromptDialog(
            error = vm.unlockError,
            busy = vm.unlockBusy,
            onSubmit = vm::submitUnlock,
            onCancel = vm::cancelUnlock
        )
    }
}
