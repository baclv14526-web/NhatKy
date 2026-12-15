package com.nhatky.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nhatky.app.DiaryViewModel

@Composable
fun DiaryApp(vm: DiaryViewModel = viewModel()) {
    val editor = vm.editor
    BackHandler(enabled = editor != null) { vm.closeAndAutoSave() }
    BackHandler(enabled = editor == null && vm.showTrash) { vm.closeTrash() }
    when {
        editor != null -> EditorScreen(vm, editor)
        vm.showTrash -> TrashScreen(vm)
        else -> TimelineScreen(vm)
    }
}
