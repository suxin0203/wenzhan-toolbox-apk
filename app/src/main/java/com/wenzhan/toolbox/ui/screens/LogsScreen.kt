package com.wenzhan.toolbox.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wenzhan.toolbox.logs.RequestLog
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Mut

@Composable
fun LogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(RequestLog.all().asReversed()) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.openOutputStream(u)?.use { os ->
                    os.write(RequestLog.exportText().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("请求日志", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
            Spacer(Modifier.weight(1f))
            Text(
                "导出",
                color = Acc,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .clickable { exportLauncher.launch("wenzhan-request-logs.txt") }
            )
            Text(
                "清空",
                color = Mut,
                fontSize = 13.sp,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .clickable { RequestLog.clear(); entries = emptyList() }
            )
        }
        if (entries.isEmpty()) {
            Text("暂无日志", color = Mut, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        }
        LazyColumn {
            items(entries) { line ->
                Text(
                    line,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = Color(0xFFB8C1D0),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                )
            }
        }
    }
}
