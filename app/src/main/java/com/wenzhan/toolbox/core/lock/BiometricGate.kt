package com.wenzhan.toolbox.core.lock

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import java.util.concurrent.Executor

/**
 * 生物识别门禁：使用平台 API（android.hardware.biometrics.BiometricPrompt），
 * 不依赖 FragmentActivity —— 避免 FragmentActivity 的 16 位 requestCode 校验
 * 与 Compose ActivityResult 机制冲突（BUG：导出日志闪退）。
 *
 * 任何异常/不可用都回调 onUnavailable，由调用方决定降级策略。
 */
object BiometricGate {

    fun canAuth(context: Context): Boolean {
        return try {
            val bm = context.getSystemService(Context.BIOMETRIC_SERVICE) as android.hardware.biometrics.BiometricManager
            bm.canAuthenticate(
                android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
        } catch (t: Throwable) {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    fun authenticate(
        context: Context,
        executor: Executor,
        title: String,
        subtitle: String,
        onResult: (success: Boolean) -> Unit,
    ): CancellationSignal? {
        val signal = CancellationSignal()
        try {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
                .build()
            prompt.authenticate(signal, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onResult(true)
                }

                override fun onAuthenticationError(code: Int, errString: CharSequence) {
                    // 用户主动取消不算失败也不放行；其它错误（传感器异常等）放行，避免卡死
                    onResult(false)
                }
            })
            return signal
        } catch (t: Throwable) {
            onResult(false)
            return null
        }
    }
}
