package com.wenzhan.toolbox

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.toArgb
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.ToolboxApp
import com.wenzhan.toolbox.ui.theme.AppTheme
import com.wenzhan.toolbox.ui.theme.Bg
import com.wenzhan.toolbox.ui.theme.ToolboxTheme
import com.wenzhan.toolbox.ui.theme.isDarkTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        // v0.8.x 应用内更新：从「安装未知应用」授权页回来后自动继续安装
        com.wenzhan.toolbox.core.update.UpdateManager.onHostResumed(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppStore.init(applicationContext)
        com.wenzhan.toolbox.core.battery.BatteryHistory.init(applicationContext)
        RequestLog.init(applicationContext)
        NiuBleLog.init(java.io.File(applicationContext.filesDir, "logs"))
        com.wenzhan.toolbox.core.blebattery.BatteryBleLog.init(java.io.File(applicationContext.filesDir, "ble_logs"))
        // v0.7.1 通知渠道迁移:顺手清掉旧渠道记录(新渠道 IMPORTANCE_MIN 由服务运行时创建)
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager)
                .deleteNotificationChannel("ble_widget_refresh")
        }
        // 蓝牙电量组件自动刷新:用户开启过间隔则随 APP 启动恢复服务
        if (AppStore.bleWidgetIntervalSec > 0) {
            com.wenzhan.toolbox.widget.BleWidgetService.start(this)
        }
        // 恢复上次选择的主题模式（默认 system 跟随系统）
        AppTheme.mode = AppStore.themeMode
        if (Build.VERSION.SDK_INT >= 33) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            ToolboxTheme {
                // 状态栏随主题联动：底色 + 图标深浅（手动选主题时 XML 的 values-night 不适用，须动态改）
                val view = LocalView.current
                val dark = isDarkTheme()
                val bgColor = Bg
                SideEffect {
                    val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
                    val insets = WindowCompat.getInsetsController(window, view)
                    insets.isAppearanceLightStatusBars = !dark
                    insets.isAppearanceLightNavigationBars = !dark
                    @Suppress("DEPRECATION")
                    runCatching {
                        // 状态栏 / 导航栏 / 窗口底色统一成页面背景色：全屏截图时四角与边缘也是同一块背景，不出现异色框
                        window.statusBarColor = bgColor.toArgb()
                        window.navigationBarColor = bgColor.toArgb()
                        window.isNavigationBarContrastEnforced = false
                    }
                }
                ToolboxApp(activity = this)
            }
        }
    }
}
