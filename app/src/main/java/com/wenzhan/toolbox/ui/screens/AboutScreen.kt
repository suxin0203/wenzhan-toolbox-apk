package com.wenzhan.toolbox.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.BuildConfig
import com.wenzhan.toolbox.R
import com.wenzhan.toolbox.ui.components.Mono
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzDivider
import com.wenzhan.toolbox.ui.components.WzKV
import com.wenzhan.toolbox.ui.components.WzPill
import com.wenzhan.toolbox.ui.components.WzTone
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.AccSoft
import com.wenzhan.toolbox.ui.theme.Bg
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt

/** 拉起微信：优先 Launcher Intent（Android 11+ 依赖清单 <queries> 声明），失败再试隐式/深链兜底。 */
private fun openWeChat(context: android.content.Context) {
    val pm = context.packageManager
    val launch = pm.getLaunchIntentForPackage("com.tencent.mm")
    if (launch == null) {
        Toast.makeText(context, "未安装微信", Toast.LENGTH_SHORT).show()
        return
    }
    val candidates = listOf(
        launch,
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.tencent.mm"),
        Intent(Intent.ACTION_VIEW, Uri.parse("weixin://")).setPackage("com.tencent.mm"),
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    Toast.makeText(context, "打开微信失败", Toast.LENGTH_SHORT).show()
}

/** 关于（原型 scr-about）：版本、作者、GitHub、公众号二维码。 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "关于", onBack = onBack,
            actions = { WzPill("v${BuildConfig.VERSION_NAME}", tone = WzTone.Mute) },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            // 品牌卡
            WzCard(padding = 20.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(56.dp).background(AccSoft, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Bolt, null, tint = Acc, modifier = Modifier.size(30.dp)) }
                    Spacer(Modifier.height(10.dp))
                    Text("文栈工具箱", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
                    Text(
                        "v${BuildConfig.VERSION_NAME} · 两轮电动车工具箱",
                        fontSize = 11.5.sp, color = Mut, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // 信息卡
            WzCard(tight = true) {
                WzKV("作者", "suxin0203")
                WzDivider()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/suxin0203")))
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("GitHub", fontSize = 12.5.sp, color = Mut, modifier = Modifier.weight(1f))
                    Text("github.com/suxin0203", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Acc, fontFamily = Mono)
                }
                WzDivider()
                WzKV("开源许可", "Apache-2.0")
            }
            Spacer(Modifier.height(10.dp))
            // 公众号二维码
            WzCard(tight = true) {
                Row(
                    Modifier.fillMaxWidth().clickable { openWeChat(context) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("公众号二维码", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Txt)
                        Text("点击打开微信", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 2.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Image(
                        painterResource(R.drawable.about_wechat_qr),
                        contentDescription = "公众号二维码（点击打开微信）",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(CardBg),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            WzCard(flat = true, tight = true) {
                Text(
                    "仅供学习研究，操作风险自担。",
                    fontSize = 11.5.sp, lineHeight = 18.sp, color = Mut,
                )
            }
        }
    }
}
