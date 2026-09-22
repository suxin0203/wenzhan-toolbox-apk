package com.wenzhan.toolbox

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import com.wenzhan.toolbox.core.niu.NiuBleLog
import com.wenzhan.toolbox.data.AppStore
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.ToolboxApp
import com.wenzhan.toolbox.ui.theme.ToolboxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppStore.init(applicationContext)
        RequestLog.init(applicationContext)
        NiuBleLog.init(java.io.File(applicationContext.filesDir, "logs"))
        if (Build.VERSION.SDK_INT >= 33) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            ToolboxTheme {
                ToolboxApp(activity = this)
            }
        }
    }
}
