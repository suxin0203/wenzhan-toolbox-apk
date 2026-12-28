package com.wenzhan.toolbox.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Bg
import com.wenzhan.toolbox.ui.theme.Mut
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.activity.ComponentActivity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.wenzhan.toolbox.ui.glass.LiquidBottomTab
import com.wenzhan.toolbox.ui.glass.LiquidBottomTabs
import com.wenzhan.toolbox.ui.icons.RoundedBattery
import com.wenzhan.toolbox.ui.screens.BatteryControlScreen
import com.wenzhan.toolbox.ui.screens.BatteryDetailScreen
import com.wenzhan.toolbox.ui.screens.HomeScreen
import com.wenzhan.toolbox.ui.screens.LockScreen
import com.wenzhan.toolbox.ui.screens.LogsScreen
import com.wenzhan.toolbox.ui.screens.NiuVoltScreen
import com.wenzhan.toolbox.ui.screens.Base64ToolScreen
import com.wenzhan.toolbox.ui.screens.QrToolScreen
import com.wenzhan.toolbox.ui.screens.TimestampToolScreen
import com.wenzhan.toolbox.ui.screens.SettingsScreen
import com.wenzhan.toolbox.ui.screens.AboutScreen
import com.wenzhan.toolbox.ui.screens.AccountScreen
import com.wenzhan.toolbox.ui.screens.LoginScreen
import com.wenzhan.toolbox.ui.screens.WidgetScreen
import com.wenzhan.toolbox.ui.screens.ToolsScreen

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun ToolboxApp(activity: androidx.activity.ComponentActivity) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"
    // v0.7.1:蓝牙电显并入电池页(模式切换),底栏收敛为 3 菜单;电池用自绘横向圆润图标
    val tabs = listOf(
        Tab("home", "电池", RoundedBattery),
        Tab("tools", "工具", Icons.Filled.Widgets),
        Tab("settings", "我的", Icons.Filled.Settings),
    )
    val isTab = tabs.any { it.route == route }
    val tabRoutes = tabs.map { it.route }.toSet()
    // 选中 tab 必须是 snapshot State（官方模式）：snapshotFlow 才能感知，药丸动画才跟得上页面切换
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    // 导航路由变化（含系统返回键）→ 同步到药丸状态。
    // 注意：非 tab 的二级页（logs/qr/lock/niu/moreTools/batteryDetail）不能写值——
    // 若强制写 0，返回非 home 的 tab 时药丸会先闪在"电池"位再横扫归位。
    LaunchedEffect(route) {
        tabs.indexOfFirst { it.route == route }.takeIf { it >= 0 }?.let { selectedTabIndex = it }
    }

    // 液态玻璃底栏（官方 Backdrop 教程式 Box 布局）：
    // NavHost 全屏铺底并录进 backdrop，页面内容可延伸到玻璃栏底下产生折射；玻璃栏浮在底部。
    // 页面不再由 Scaffold 统一避让底栏（栏高约 80dp），各 tab 页自行加底部 contentPadding。
    Box(Modifier.fillMaxSize().background(Bg)) {
        val bgColor = Bg
        val backdrop = rememberLayerBackdrop {
            drawRect(bgColor)
            drawContent()
        }

        NavHost(
            nav,
            startDestination = "home",
            modifier = Modifier.layerBackdrop(backdrop),
            // 谷歌 Material shared-axis 风格：tab 间淡切；进子页横向滑入，返回反向滑出
            enterTransition = {
                if (targetState.destination.route in tabRoutes) fadeIn(tween(200))
                else fadeIn(tween(240)) + slideInHorizontally(tween(280)) { it / 5 }
            },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(200)) },
            popExitTransition = {
                if (initialState.destination.route in tabRoutes) fadeOut(tween(140))
                else fadeOut(tween(240)) + slideOutHorizontally(tween(280)) { it / 5 }
            },
        ) {
            composable("home") {
                HomeScreen(
                    onOpenDetail = { nav.navigate("batteryDetail") },
                    onOpenControl = { nav.navigate("batteryControl") },
                    onOpenAccount = { nav.navigate("account") },
                    onOpenLogin = { token -> nav.navigate(if (token) "login?token=1" else "login") },
                )
            }
            composable("tools") { ToolsScreen(onOpenMore = { nav.navigate("lock") }, onOpenQr = { nav.navigate("qr") }, onOpenBase64 = { nav.navigate("base64") }, onOpenTimestamp = { nav.navigate("timestamp") }, onOpenNiu = { nav.navigate("niu") }) }
            composable("settings") { SettingsScreen(activity, onOpenLogs = { nav.navigate("logs") }, onOpenWidget = { nav.navigate("widget") }, onOpenAbout = { nav.navigate("about") }) }
            composable("batteryDetail") { BatteryDetailScreen(onBack = { nav.popBackStack() }) }
            composable("batteryControl") { BatteryControlScreen(onBack = { nav.popBackStack() }) }
            composable("lock") { LockScreen(activity, onBack = { nav.popBackStack() }) }
            composable("qr") { QrToolScreen(onBack = { nav.popBackStack() }) }
            composable("base64") { Base64ToolScreen(onBack = { nav.popBackStack() }) }
            composable("timestamp") { TimestampToolScreen(onBack = { nav.popBackStack() }) }
            composable("niu") { NiuVoltScreen(onBack = { nav.popBackStack() }) }
            composable("logs") { LogsScreen(onBack = { nav.popBackStack() }) }
            composable("account") { AccountScreen(onBack = { nav.popBackStack() }, onOpenLogin = { token -> nav.navigate(if (token) "login?token=1" else "login") }) }
            composable("login?token={token}", arguments = listOf(androidx.navigation.navArgument("token") { defaultValue = "0" })) { entry ->
                LoginScreen(onBack = { nav.popBackStack() }, onLoggedIn = { nav.popBackStack() }, startToken = entry.arguments?.getString("token") == "1")
            }
            composable("widget") { WidgetScreen(onBack = { nav.popBackStack() }) }
            composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
        }

        if (isTab) {
            LiquidBottomTabs(
                selectedTabIndex = { selectedTabIndex },
                onTabSelected = { index ->
                    // 药丸内部状态收敛后回调（点击与拖拽统一走这里）→ 导航
                    nav.navigate(tabs[index].route) { launchSingleTop = true; popUpTo("home") { saveState = true } }
                },
                backdrop = backdrop,
                tabsCount = tabs.size,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // v0.7.1 二轮反馈:3 菜单后左右再收窄(20→40),胶囊更精致
                    .padding(horizontal = 40.dp, vertical = 8.dp)
            ) {
                tabs.forEachIndexed { index, tab ->
                    LiquidBottomTab(onClick = { selectedTabIndex = index }) {
                        // 不加 contentDescription：下方 Text 已是语义标签，双写会被 TalkBack 读两遍
                        // 实体图标（Filled）：线条版太细，用户要求实心样式
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = Mut,
                            modifier = Modifier.size(22.dp)
                        )
                        // lineHeight 收紧 + Trim.Both：中文字形在行框内基线偏上，行框底部 descent 空隙
                        // 会让图标+文字组视觉偏上；裁到字形实际边界后才是真居中
                        Text(
                            tab.label,
                            fontSize = 12.sp,
                            lineHeight = 12.sp,
                            style = androidx.compose.ui.text.TextStyle(
                                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                                ),
                            ),
                            color = Mut,
                            fontWeight = if (route == tab.route) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
