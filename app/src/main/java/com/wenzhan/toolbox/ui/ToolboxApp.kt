package com.wenzhan.toolbox.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Dim
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.activity.ComponentActivity
import com.wenzhan.toolbox.ui.screens.BatteryDetailScreen
import com.wenzhan.toolbox.ui.screens.BleBatteryScreen
import com.wenzhan.toolbox.ui.screens.ToolsMoreScreen
import com.wenzhan.toolbox.ui.screens.HomeScreen
import com.wenzhan.toolbox.ui.screens.LockScreen
import com.wenzhan.toolbox.ui.screens.LogsScreen
import com.wenzhan.toolbox.ui.screens.NiuVoltScreen
import com.wenzhan.toolbox.ui.screens.QrToolScreen
import com.wenzhan.toolbox.ui.screens.SettingsScreen
import com.wenzhan.toolbox.ui.screens.ToolsScreen

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun ToolboxApp(activity: androidx.activity.ComponentActivity) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"
    val tabs = listOf(
        Tab("home", "电池", Icons.Outlined.BatteryStd),
        Tab("bleBattery", "蓝牙电显", Icons.Outlined.Bluetooth),
        Tab("tools", "工具", Icons.Outlined.Widgets),
        Tab("settings", "设置", Icons.Outlined.Tune),
    )
    val isTab = tabs.any { it.route == route }

    Scaffold(
        bottomBar = {
            if (isTab) {
                // 微信式极简底栏：图标+名称，切换只变颜色深浅
                Row(
                    Modifier.fillMaxWidth().height(64.dp).background(CardBg),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    tabs.forEach { tab ->
                        val selected = route == tab.route
                        // 谷歌风格：选中图标 spring 弹跳缩放
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.15f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                            label = "tabScale",
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { nav.navigate(tab.route) { launchSingleTop = true; popUpTo("home") { saveState = true } } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .background(if (selected) Acc.copy(alpha = 0.14f) else Color.Transparent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Icon(
                                    tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) Acc else Dim,
                                    modifier = Modifier.size(22.dp).scale(iconScale)
                                )
                            }
                            Text(
                                tab.label,
                                fontSize = 10.5.sp,
                                color = if (selected) Acc else Dim,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    ) { pad ->
        val tabRoutes = tabs.map { it.route }.toSet()
        NavHost(
            nav,
            startDestination = "home",
            modifier = Modifier.padding(pad),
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
            composable("home") { HomeScreen(onOpenDetail = { nav.navigate("batteryDetail") }) }
            composable("tools") { ToolsScreen(onOpenMore = { nav.navigate("moreTools") }, onOpenQr = { nav.navigate("qr") }, onOpenNiu = { nav.navigate("niu") }) }
            composable("settings") { SettingsScreen(activity, onOpenLogs = { nav.navigate("logs") }) }
            composable("batteryDetail") { BatteryDetailScreen(onBack = { nav.popBackStack() }) }
            composable("lock") { LockScreen(activity, onBack = { nav.popBackStack() }) }
            composable("qr") { QrToolScreen(onBack = { nav.popBackStack() }) }
            composable("niu") { NiuVoltScreen(onBack = { nav.popBackStack() }) }
            composable("bleBattery") { BleBatteryScreen() }
            composable("moreTools") { ToolsMoreScreen(onBack = { nav.popBackStack() }, onOpenLock = { nav.navigate("lock") }) }
            composable("logs") { LogsScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
