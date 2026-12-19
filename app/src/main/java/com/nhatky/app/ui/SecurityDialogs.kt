package com.nhatky.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Hộp thoại nhập mật khẩu để mở một bài viết bảo mật.
 * [offerBiometric]: máy có vân tay -> cho tick "Dùng vân tay" để lần sau mở nhanh.
 */
@Composable
fun PasswordPromptDialog(
    error: Boolean,
    busy: Boolean,
    offerBiometric: Boolean,
    onSubmit: (password: String, enrollBiometric: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var pw by remember { mutableStateOf("") }
    var useBio by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text("Bài viết bảo mật") },
        text = {
            Column {
                Text("Nhập mật khẩu để đọc bài viết này.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Mật khẩu") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = error,
                    supportingText = { if (error) Text("Sai mật khẩu, hãy thử lại") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (offerBiometric) {
                    Row(
                        Modifier.fillMaxWidth().clickable { useBio = !useBio },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = useBio, onCheckedChange = { useBio = it })
                        Text("Dùng vân tay để mở bài này lần sau")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(pw, offerBiometric && useBio) },
                enabled = pw.isNotEmpty() && !busy
            ) { Text(if (busy) "Đang mở…" else "Mở khóa") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Huỷ") } }
    )
}

/** Hộp thoại đặt (hoặc đổi) mật khẩu cho bài đang soạn. */
@Composable
fun SetPasswordDialog(onConfirm: (String) -> Unit, onCancel: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val tooShort = pw.isNotEmpty() && pw.length < MIN_PASSWORD
    val mismatch = pw2.isNotEmpty() && pw != pw2
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Đặt mật khẩu cho bài viết") },
        text = {
            Column {
                Text(
                    "Mật khẩu dùng để mã hoá nội dung bài. Nếu quên mật khẩu, bạn sẽ KHÔNG thể đọc lại bài viết này.",
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Mật khẩu (tối thiểu $MIN_PASSWORD ký tự)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = tooShort,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pw2,
                    onValueChange = { pw2 = it },
                    label = { Text("Nhập lại mật khẩu") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = mismatch,
                    supportingText = { if (mismatch) Text("Hai mật khẩu chưa khớp") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pw) },
                enabled = pw.length >= MIN_PASSWORD && pw == pw2
            ) { Text("Đặt mật khẩu") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Huỷ") } }
    )
}

private const val MIN_PASSWORD = 4
