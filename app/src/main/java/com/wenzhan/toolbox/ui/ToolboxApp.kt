package com.wenzhan.toolbox.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Battery5Bar
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
        Tab("home", "电池", Icons.Outlined.Battery5Bar),
        Tab("tools", "工具", Icons.Outlined.Build),
        Tab("settings", "设置", Icons.Outlined.Settings),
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
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { nav.navigate(tab.route) { launchSingleTop = true; popUpTo("home") { saveState = true } } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            androidx.compose.material3.Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (selected) Acc else Dim,
                                modifier = Modifier.size(22.dp)
                            )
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
        NavHost(
            nav,
            startDestination = "home",
            modifier = Modifier.padding(pad),
            // 轻量过渡：短淡入 + 轻微上滑，避免默认 700ms 渐显的拖沓感
            enterTransition = {
                fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 20 }
            },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = {
                fadeOut(tween(140)) + slideOutVertically(tween(220)) { it / 20 }
            },
        ) {
            composable("home") { HomeScreen(onOpenDetail = { nav.navigate("batteryDetail") }, onOpenSettings = { nav.navigate("settings") }) }
            composable("tools") { ToolsScreen(onOpenLock = { nav.navigate("lock") }, onOpenQr = { nav.navigate("qr") }, onOpenNiu = { nav.navigate("niu") }) }
            composable("settings") { SettingsScreen(activity, onOpenLogs = { nav.navigate("logs") }) }
            composable("batteryDetail") { BatteryDetailScreen(onBack = { nav.popBackStack() }) }
            composable("lock") { LockScreen(activity, onBack = { nav.popBackStack() }) }
            composable("qr") { QrToolScreen(onBack = { nav.popBackStack() }) }
            composable("niu") { NiuVoltScreen(onBack = { nav.popBackStack() }) }
            composable("logs") { LogsScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
