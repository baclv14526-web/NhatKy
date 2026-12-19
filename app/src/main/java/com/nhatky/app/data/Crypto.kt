package com.nhatky.app.data

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Mã hoá nội dung bài viết bảo mật.
 *  - Khoá AES-256 sinh từ mật khẩu bằng PBKDF2-HMAC-SHA256 (muối ngẫu nhiên riêng cho từng lần lưu).
 *  - AES-GCM: vừa mã hoá vừa kiểm tra toàn vẹn, nên sai mật khẩu sẽ bị phát hiện ngay.
 *  - Định dạng lưu: "v1:<salt>:<iv>:<dữ liệu>" (base64). Mật khẩu KHÔNG được lưu ở đâu cả.
 */
object Crypto {
    private const val ITERATIONS = 120_000
    private const val PREFIX = "v1"
    private val random = SecureRandom()

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(plain: String, password: String): String {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return "$PREFIX:${b64(salt)}:${b64(iv)}:${b64(data)}"
    }

    /** Trả về null nếu sai mật khẩu hoặc dữ liệu hỏng. Hàm này chạy chậm (~0.1-0.3s): gọi ngoài luồng chính. */
    fun decrypt(blob: String, password: String): String? {
        return try {
            val parts = blob.split(':')
            if (parts.size != 4 || parts[0] != PREFIX) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                deriveKey(password, unb64(parts[1])),
                GCMParameterSpec(128, unb64(parts[2]))
            )
            String(cipher.doFinal(unb64(parts[3])), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
