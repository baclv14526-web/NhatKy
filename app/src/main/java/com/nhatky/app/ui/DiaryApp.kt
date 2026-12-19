package com.nhatky.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nhatky.app.DiaryViewModel
import com.nhatky.app.data.BiometricAuth
import com.nhatky.app.data.findFragmentActivity

/**
 * Luồng màn hình: Timeline → (chạm bài) Xem → (nút Sửa) Soạn.
 * Back ở Soạn sẽ tự lưu rồi quay lại màn Xem; Back ở Xem quay lại Timeline.
 * Bài bảo mật: chạm bài sẽ quét vân tay (nếu đã bật) hoặc hỏi mật khẩu trước khi vào màn Xem.
 */
@Composable
fun DiaryApp(vm: DiaryViewModel = viewModel()) {
    val ctx = LocalContext.current
    val activity = ctx.findFragmentActivity()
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

    // Quét vân tay để mở bài bảo mật (đã bật vân tay cho bài đó)
    vm.biometricTarget?.let { target ->
        LaunchedEffect(target.id) {
            if (activity == null) {
                vm.biometricFallback()
            } else {
                BiometricAuth.unlock(
                    activity, target.id,
                    onPassword = vm::biometricUnlocked,
                    onFallback = vm::biometricFallback
                )
            }
        }
    }

    // Quét vân tay 1 lần để bật tính năng cho bài vừa mở bằng mật khẩu
    vm.enrollRequest?.let { (entryId, password) ->
        LaunchedEffect(entryId) {
            if (activity == null) {
                vm.enrollFinished(false)
            } else {
                BiometricAuth.enroll(activity, entryId, password, vm::enrollFinished)
            }
        }
    }

    // Hộp thoại nhập mật khẩu
    vm.unlockTarget?.let { target ->
        val canBiometric = remember(target.id) { BiometricAuth.isAvailable(ctx) }
        PasswordPromptDialog(
            error = vm.unlockError,
            busy = vm.unlockBusy,
            offerBiometric = canBiometric,
            onSubmit = vm::submitUnlock,
            onCancel = vm::cancelUnlock
        )
    }
}
