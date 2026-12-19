package com.nhatky.app.data

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Tìm FragmentActivity chứa Context hiện tại (BiometricPrompt cần nó). */
fun Context.findFragmentActivity(): FragmentActivity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Mở bài bảo mật bằng sinh trắc học (vân tay...).
 *
 * Cách làm: sau khi người dùng nhập đúng mật khẩu một bài và đồng ý bật vân tay, mật khẩu của bài đó
 * được mã hoá bằng một khoá nằm trong Android Keystore. Khoá này CHỈ dùng được ngay sau khi quét sinh
 * trắc học thành công (setUserAuthenticationRequired), và bị vô hiệu nếu có thêm vân tay mới.
 * Nhờ vậy mật khẩu không bao giờ nằm ở dạng đọc được trên máy. Quét thất bại hoặc bấm
 * "Nhập mật khẩu" thì dùng mật khẩu như bình thường.
 */
object BiometricAuth {
    private const val KEY_ALIAS = "nhatky_bio_key"
    private const val PREFS = "bio_unlock"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabledFor(context: Context, entryId: String): Boolean = prefs(context).contains(entryId)

    fun remove(context: Context, entryId: String) {
        prefs(context).edit().remove(entryId).apply()
    }

    /** Xoá khoá và mọi mật khẩu đã lưu (ví dụ khi vân tay trên máy bị thay đổi). */
    private fun resetAll(context: Context) {
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
        prefs(context).edit().clear().apply()
    }

    @Suppress("DEPRECATION")
    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            builder.setUserAuthenticationValidityDurationSeconds(-1) // yêu cầu quét cho từng lần dùng
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(builder.build()) }
            .generateKey()
    }

    private fun showPrompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        cipher: Cipher,
        onSuccess: (Cipher) -> Unit,
        onFailure: () -> Unit
    ) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val c = result.cryptoObject?.cipher
                if (c != null) onSuccess(c) else onFailure()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onFailure() // người dùng bấm "Nhập mật khẩu", huỷ, hoặc bị khoá tạm thời
            }
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Nhập mật khẩu")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    /** Bật vân tay cho một bài: quét vân tay 1 lần để cất mật khẩu (đã mã hoá bằng Keystore). */
    fun enroll(activity: FragmentActivity, entryId: String, password: String, onDone: (Boolean) -> Unit) {
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, getOrCreateKey()) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            resetAll(activity)
            onDone(false)
            return
        } catch (e: Exception) {
            onDone(false)
            return
        }
        showPrompt(
            activity, "Bật mở khóa bằng vân tay", "Quét vân tay để dùng cho bài viết này", cipher,
            onSuccess = { c ->
                val saved = try {
                    val data = c.doFinal(password.toByteArray(Charsets.UTF_8))
                    val blob = Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
                        Base64.encodeToString(data, Base64.NO_WRAP)
                    prefs(activity).edit().putString(entryId, blob).apply()
                    true
                } catch (e: Exception) {
                    false
                }
                onDone(saved)
            },
            onFailure = { onDone(false) }
        )
    }

    /**
     * Mở khoá bằng vân tay: thành công thì trả mật khẩu của bài qua [onPassword];
     * mọi trường hợp còn lại (huỷ, lỗi, vân tay đổi...) gọi [onFallback] để hỏi mật khẩu.
     */
    fun unlock(
        activity: FragmentActivity,
        entryId: String,
        onPassword: (String) -> Unit,
        onFallback: () -> Unit
    ) {
        val parts = prefs(activity).getString(entryId, null)?.split(':')
        if (parts == null || parts.size != 2) {
            onFallback()
            return
        }
        val cipher = try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            resetAll(activity) // vân tay trên máy đã thay đổi: huỷ hết, bắt nhập lại mật khẩu
            onFallback()
            return
        } catch (e: Exception) {
            onFallback()
            return
        }
        showPrompt(
            activity, "Mở bài viết bảo mật", "Quét vân tay để đọc bài viết", cipher,
            onSuccess = { c ->
                val pw = try {
                    String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
                } catch (e: Exception) {
                    null
                }
                if (pw != null) onPassword(pw) else onFallback()
            },
            onFailure = onFallback
        )
    }
}
