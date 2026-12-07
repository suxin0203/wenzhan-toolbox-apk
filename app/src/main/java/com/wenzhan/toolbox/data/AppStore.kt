package com.wenzhan.toolbox.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log

/**
 * 轻量键值存储。管理员密码经 AndroidKeyStore AES-GCM 加密后落盘（设备端可用）。
 */
object AppStore {

    private lateinit var sp: SharedPreferences

    /** 应用级 Context，供无 Context 的单例（服务开关等）使用。 */
    @Volatile
    var appContext: Context? = null
        private set

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.getSharedPreferences("wenzhan", Context.MODE_PRIVATE)
        appContext = context.applicationContext
    }

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v).apply()

    var batterySn: String
        // 默认留空：APK 可能分发，内不预置任何真实编号（空值时首页不请求并提示去设置填写）
        get() = sp.getString("batterySn", "") ?: ""
        set(v) = sp.edit().putString("batterySn", v).apply()

    /** 自动刷新间隔秒数，默认 60（与小程序一致）。 */
    var intervalSec: Int
        get() = sp.getInt("intervalSec", 60)
        set(v) = sp.edit().putInt("intervalSec", v).apply()

    var lockName: String
        get() = sp.getString("lockName", "home") ?: ""
        set(v) = sp.edit().putString("lockName", v).apply()

    var nextIndex: Int
        get() = sp.getInt("lockNextIndex", 0)
        set(v) = sp.edit().putInt("lockNextIndex", ((v % 100) + 100) % 100).apply()

    /** 管理员密码，优先 AndroidKeyStore 加密存储；Keystore 不可用时降级混淆存储并打日志。 */
    var managerPassword: String
        get() {
            val stored = sp.getString("managerPwd", "") ?: ""
            if (stored.isEmpty()) return ""
            return try {
                if (stored.startsWith("X1:")) {
                    val data = Base64.decode(stored.substring(3), Base64.NO_WRAP)
                    String(data.map { ((it - 0x5A) and 0xFF).toByte() }.toByteArray(), Charsets.UTF_8)
                } else {
                    KeystoreBox.decrypt(stored)
                }
            } catch (t: Throwable) {
                Log.e("AppStore", "decrypt manager pwd failed", t)
                ""
            }
        }
        set(v) {
            val stored = try {
                KeystoreBox.encrypt(v)
            } catch (t: Throwable) {
                Log.w("AppStore", "Keystore 不可用，降级混淆存储", t)
                "X1:" + Base64.encodeToString(
                    v.toByteArray(Charsets.UTF_8).map { ((it + 0x5A) and 0xFF).toByte() }.toByteArray(),
                    Base64.NO_WRAP
                )
            }
            sp.edit().putString("managerPwd", stored).apply()
        }

    /** 悬浮胶囊大小：s / m / l */
    /** 登录手机号（短信登录自动存；token 登录可选填），设置页脱敏展示用 */
    var loginMobile: String
        get() = sp.getString("loginMobile", "") ?: ""
        set(v) = sp.edit().putString("loginMobile", v).apply()

    /** 主题模式：system=跟随系统 light=浅色 dark=深色 */
    var themeMode: String
        get() = sp.getString("themeMode", "system") ?: "system"
        set(v) { sp.edit().putString("themeMode", v).commit() }

    /** 蓝牙电显：已绑定电池编号列表（JSON 数组 of 大写字符串） */
    var bleBatteryCodes: String
        get() = sp.getString("bleBatteryCodes", "[]") ?: "[]"
        set(v) = sp.edit().putString("bleBatteryCodes", v).apply()

    // ---- 蓝牙电量小组件最近一次扫描结果(跨进程恢复显示) ----
    var bleWidgetSoc: Int
        get() = sp.getInt("bleWidgetSoc", -1)
        set(v) = sp.edit().putInt("bleWidgetSoc", v).apply()

    var bleWidgetCode: String
        get() = sp.getString("bleWidgetCode", "") ?: ""
        set(v) = sp.edit().putString("bleWidgetCode", v).apply()

    var bleWidgetTime: Long
        get() = sp.getLong("bleWidgetTime", 0L)
        set(v) = sp.edit().putLong("bleWidgetTime", v).apply()

    // ---- 蓝牙电量组件自动刷新间隔秒(0=关闭,默认关闭;由 BleWidgetService 消费) ----
    // v0.7.1 治理:历史版本默认 5 导致前台服务通知常驻,改为默认关闭。
    // 一次性迁移:升级后首次读取把旧版遗留值(含用户未主动设置过的默认 5)重置为 0,想开再手动开。
    var bleWidgetIntervalSec: Int
        get() {
            if (!sp.getBoolean("bleWidgetIntervalResetV1", false)) {
                sp.edit().putBoolean("bleWidgetIntervalResetV1", true)
                    .putInt("bleWidgetIntervalSec", 0).apply()
                return 0
            }
            return sp.getInt("bleWidgetIntervalSec", 0)
        }
        set(v) = sp.edit().putInt("bleWidgetIntervalSec", v).apply()

    // ---- 电池页显示模式:smart=智霸联网查询(默认) ble=蓝牙电显(v0.7.1 两页合并) ----
    var batteryPageMode: String
        get() = sp.getString("batteryPageMode", "smart") ?: "smart"
        set(v) = sp.edit().putString("batteryPageMode", v).apply()

    var capsuleSize: String
        get() = sp.getString("capsuleSize", "m") ?: "m"
        set(v) = sp.edit().putString("capsuleSize", v).apply()


    /** 远程配置缓存：最后一次拉取成功的原始 JSON（拉取失败时兜底） */
    var remoteConfigJson: String?
        get() = sp.getString("remoteConfigJson", null)
        set(v) = sp.edit().putString("remoteConfigJson", v).apply()

    /**
     * 待处理的强制更新(update 对象 JSON):一旦拉到 forceUpdate 且需升级就持久化,
     * 断网/清缓存也无法绕过;本地升级追上远程版本后自动清除。
     */
    var forcedUpdateJson: String?
        get() = sp.getString("forcedUpdateJson", null)
        set(v) = sp.edit().putString("forcedUpdateJson", v).apply()

    /** 远程配置地址：空 = 默认 mock 地址 */
    var configUrl: String
        get() = sp.getString("configUrl", "") ?: ""
        set(v) = sp.edit().putString("configUrl", v).apply()

    /** 首页公告弹窗已读 id（popup.once 用） */
    var lastPopupId: String
        get() = sp.getString("lastPopupId", "") ?: ""
        set(v) = sp.edit().putString("lastPopupId", v).apply()

    /** 生成历史，JSON 数组字符串：[{pwd,count,time,used}] */
    var lockHistory: String
        get() = sp.getString("lockHistory", "[]") ?: "[]"
        set(v) = sp.edit().putString("lockHistory", v).apply()
}

/** AndroidKeyStore AES-GCM 封装（仅设备端可用）。 */
object KeystoreBox {

    private const val ALIAS = "wenzhan_master"

    private fun secretKey(): javax.crypto.SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? javax.crypto.SecretKey)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey(), javax.crypto.spec.GCMParameterSpec(128, iv))
        val out = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + out, Base64.NO_WRAP)
    }

    fun decrypt(data: String): String {
        val raw = Base64.decode(data, Base64.NO_WRAP)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.DECRYPT_MODE,
            secretKey(),
            javax.crypto.spec.GCMParameterSpec(128, raw.copyOfRange(0, 12))
        )
        return String(cipher.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
    }
}
