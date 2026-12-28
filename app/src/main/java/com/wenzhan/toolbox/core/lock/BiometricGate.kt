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

    /** 指纹/人脸（弱生物识别）或锁屏密码，任一可用即可。minSdk 31 支持组合认证。 */
    private const val AUTHENTICATORS =
        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canAuth(context: Context): Boolean {
        return try {
            val bm = context.getSystemService(Context.BIOMETRIC_SERVICE) as android.hardware.biometrics.BiometricManager
            bm.canAuthenticate(AUTHENTICATORS) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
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
        onResult: (success: Boolean, message: String?) -> Unit,
    ): CancellationSignal? {
        val signal = CancellationSignal()
        try {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
            prompt.authenticate(signal, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onResult(true, null)
                }

                override fun onAuthenticationError(code: Int, errString: CharSequence) {
                    // 取消/点「使用密码」切换：静默；其它错误把系统原因带回界面提示，避免点了没反应
                    // 平台 BiometricPrompt 未公开错误码常量：10=用户取消，13=点「使用密码」切换，5=被系统取消
                    val cancelled = code == 10 || code == 13 || code == 5
                    onResult(false, if (cancelled) null else (errString?.toString()?.takeIf { it.isNotBlank() } ?: "验证失败，请重试"))
                }

                override fun onAuthenticationFailed() {
                    // 单次指纹不匹配：系统提示会自动重试，这里不结束流程
                }
            })
            return signal
        } catch (t: Throwable) {
            onResult(false, "验证不可用：${t.message ?: t.javaClass.simpleName}")
            return null
        }
    }
}
