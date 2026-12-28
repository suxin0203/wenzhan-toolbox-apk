package com.wenzhan.toolbox.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.wenzhan.toolbox.core.battery.BatteryFormat
import com.wenzhan.toolbox.core.battery.BatteryRepository
import com.wenzhan.toolbox.data.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 悬浮胶囊（方案 B / 二期提前实现）：WindowManager 悬浮窗，可拖动，三档大小（小/标准/大）。
 * 需要 SYSTEM_ALERT_WINDOW 权限（设置页引导授权）。
 */
class CapsuleOverlayService : Service() {

    private var wm: WindowManager? = null
    private var view: View? = null
    private var viewContext: Context = this
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppStore.init(applicationContext)
        setupWindow()
        scope.launch {
            BatteryRepository.state.collect { updateText(it) }
        }
        _running.value = true
    }

    /**
     * 选择悬浮窗目标显示器并创建对应 WindowManager。
     * MuMu 等模拟器会把可见画面放在非默认的 EXTERNAL 显示器上（如 displayId=2），
     * 直接用 Service Context 会把悬浮窗加到默认显示器导致不可见（BUG清单 #9）。
     * 规则：排除默认显示器后，选第一个处于 ON 状态的显示器；找不到再用默认。
     */
    private fun setupWindow() {
        val dm = getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val displays = dm.getDisplays()
        val target = displays.filter { it.displayId != android.view.Display.DEFAULT_DISPLAY }
            .firstOrNull { it.state == android.view.Display.STATE_ON }
            ?: displays.firstOrNull()
        viewContext = if (android.os.Build.VERSION.SDK_INT >= 30 && target != null) {
            createWindowContext(target, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else this
        wm = viewContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        view = buildView()
        wm?.addView(view, layoutFor(AppStore.capsuleSize))
        updateText(BatteryRepository.state.value)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 档位变化时由设置页重启服务应用新档位；重建后必须立刻推送当前数据，
        // 否则胶囊显示空占位（横杠）直到下一次状态变化（BUG：切档变横杠）
        view?.let { v ->
            wm?.removeView(v)
            setupWindow()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        view?.let { wm?.removeView(it) }
        view = null
        scope.cancel()
        _running.value = false
        super.onDestroy()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildView(): View {
        val size = AppStore.capsuleSize
        val padH: Int; val padV: Int; val pctSize: Float; val tempSize: Float
        when (size) {
            "s" -> { padH = 10; padV = 5; pctSize = 12f; tempSize = 9f }
            "l" -> { padH = 20; padV = 12; pctSize = 18f; tempSize = 13f }
            else -> { padH = 14; padV = 8; pctSize = 15f; tempSize = 11f }
        }
        val root = LinearLayout(viewContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
            background = roundedBg(Color.parseColor("#E605070B"), dp(20))
        }
        val pct = TextView(viewContext).apply {
            setTextColor(Color.parseColor("#35D9B8"))
            textSize = pctSize.toFloat()
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            text = "--%"
        }
        val temp = TextView(viewContext).apply {
            setTextColor(Color.parseColor("#8B94A6"))
            textSize = tempSize.toFloat()
            text = ""
            setPadding(dp(6), 0, 0, 0)
        }
        root.addView(pct)
        root.addView(temp)

        // 拖动
        var downX = 0f; var downY = 0f
        var startX = 0; var startY = 0
        val params = root.layoutParams as? WindowManager.LayoutParams
        root.setOnTouchListener { _, ev ->
            val lp = root.layoutParams as WindowManager.LayoutParams
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = lp.x; startY = lp.y
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (ev.rawX - downX).toInt()
                    lp.y = startY + (ev.rawY - downY).toInt()
                    wm?.updateViewLayout(root, lp)
                    true
                }
                else -> false
            }
        }

        root.tag = Pair(pct, temp)
        return root
    }

    private fun updateText(state: BatteryRepository.UiState) {
        val (pct, temp) = (view?.tag as? Pair<TextView, TextView>) ?: return
        when {
            state.expired -> {
                pct.setTextColor(Color.parseColor("#F0726D")); pct.text = "失效"; temp.text = ""
            }
            state.snapshot != null -> {
                val s = state.snapshot
                val currentA = BatteryFormat.currentANum(s.current)
                val charging = !currentA.isNaN() && currentA > 0
                val color = when {
                    s.volume < 20 -> "#F0726D"
                    s.volume <= 30 -> "#F0B04D"
                    else -> "#35D9B8"
                }
                pct.setTextColor(Color.parseColor(color))
                pct.text = (if (charging) "⚡" else "") + "${s.volume}%"
                val tempStr = BatteryFormat.tempC(s.temp)
                temp.text = "${tempStr}°C"
                // 温度分色与首页/详情/小组件一致：<12 低温蓝 · 12–44 适宜绿 · 45–59 偏高黄 · ≥60 过高红
                temp.setTextColor(Color.parseColor(when (BatteryFormat.tempLevel(tempStr.toDoubleOrNull())) {
                    BatteryFormat.TempLevel.COLD -> "#5AB0FF"
                    BatteryFormat.TempLevel.OK -> "#35D9B8"
                    BatteryFormat.TempLevel.WARN -> "#F0B04D"
                    BatteryFormat.TempLevel.BAD -> "#F0726D"
                    BatteryFormat.TempLevel.UNKNOWN -> "#8B94A6"
                }))
            }
            else -> { pct.text = "--%"; temp.text = "" }
        }
    }

    private fun layoutFor(size: String): WindowManager.LayoutParams {
        val h = when (size) {
            "s" -> 34
            "l" -> 60
            else -> 44
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            dp(h),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(24); y = dp(80)
        }
    }

    private fun roundedBg(color: Int, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun dp(v: Int): Int = (v * viewContext.resources.displayMetrics.density).toInt()

    companion object {
        private val _running = kotlinx.coroutines.flow.MutableStateFlow(false)
        val running: kotlinx.coroutines.flow.StateFlow<Boolean> = _running

        fun canDraw(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

        fun start(ctx: Context) {
            if (!canDraw(ctx)) return
            ctx.startService(Intent(ctx, CapsuleOverlayService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, CapsuleOverlayService::class.java))
        }
    }
}
