package com.wenzhan.toolbox.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.wenzhan.toolbox.core.qr.QrTool
import com.wenzhan.toolbox.ui.components.WzAppBar
import com.wenzhan.toolbox.ui.components.WzBtn
import com.wenzhan.toolbox.ui.components.WzBtnKind
import com.wenzhan.toolbox.ui.components.WzCard
import com.wenzhan.toolbox.ui.components.WzField
import com.wenzhan.toolbox.ui.components.WzLabel
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.Dim
import com.wenzhan.toolbox.ui.theme.Mut
import com.wenzhan.toolbox.ui.theme.Txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QrToolScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var qrError by remember { mutableStateOf("") }
    var scanResult by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }

    // 相机扫码（journeyapps embedded，成熟方案）
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let {
            scanResult = it
            message = ""
        }
    }

    // 相册选图识别（Photo Picker，无需权限）
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { u ->
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = context.contentResolver.openInputStream(u)?.use { ins ->
                            BitmapFactory.decodeStream(ins)
                        }
                        bmp?.let { QrTool.decodeBitmap(it) }
                    }.getOrNull()
                }
                if (text != null) {
                    scanResult = text
                    message = ""
                } else {
                    message = "未在图片中识别到二维码"
                }
            }
        }
    }

    fun copyText(value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("qr", value))
        message = "已复制"
    }

    fun generate() {
        if (input.isBlank()) { qrError = "请输入内容"; qr = null; return }
        qrError = ""
        scope.launch {
            val bmp = withContext(Dispatchers.Default) {
                try {
                    val size = 760
                    val matrix = QrTool.encodeMatrix(input.trim(), size)
                    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
                        for (y in 0 until size) for (x in 0 until size) {
                            bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                        }
                    }
                } catch (t: Throwable) { null }
            }
            if (bmp == null) { qrError = "内容过长，生成失败"; qr = null }
            else { qr = bmp; message = "" }
        }
    }

    fun saveToGallery(bmp: Bitmap) {
        scope.launch(Dispatchers.IO) {
            try {
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "qr_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/文栈工具箱")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("创建失败")
                context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                withContext(Dispatchers.Main) { message = "已保存到相册 Pictures/文栈工具箱" }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { message = "保存失败：${t.message}" }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WzAppBar(
            title = "二维码工具", subtitle = "文本生成 · 扫码识别 · 图片解析", onBack = onBack,
            actions = { WzBtn("保存", onClick = { qr?.let { saveToGallery(it) } }, small = true, kind = WzBtnKind.Line, enabled = qr != null) },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 24.dp)) {
            // ===== 文本内容 =====
            WzCard {
                WzLabel("文本内容")
                WzField(
                    value = input,
                    onValueChange = { input = it; qrError = ""; qr = null },
                    placeholder = "输入文本 / 网址 / 密码",
                    singleLine = false, minHeight = 64.dp,
                )
                Spacer(Modifier.height(10.dp))
                WzBtn("生成二维码", onClick = { generate() }, block = true)
                if (qrError.isNotEmpty()) {
                    Text(qrError, color = Bad, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            // ===== 二维码预览 =====
            WzCard(padding = 14.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val bmp = qr
                    if (bmp != null) {
                        Box(
                            Modifier.size(196.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White).padding(8.dp),
                        ) {
                            Image(bmp.asImageBitmap(), contentDescription = "二维码", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        Text("白底二维码 · 长按可保存", fontSize = 11.5.sp, color = Mut, modifier = Modifier.padding(top = 8.dp))
                    } else {
                        Box(
                            Modifier.size(196.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color(0xFFF4F6F9)),
                            contentAlignment = Alignment.Center,
                        ) { Text("输入内容后点「生成二维码」", fontSize = 11.5.sp, color = Dim) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // ===== 识别入口 =====
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WzBtn("扫码识别", onClick = {
                    scanLauncher.launch(
                        ScanOptions().apply {
                            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            setPrompt("对准二维码")
                            setBeepEnabled(false)
                            setOrientationLocked(true)
                            setCaptureActivity(com.wenzhan.toolbox.core.qr.PortraitCaptureActivity::class.java)
                        }
                    )
                }, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
                WzBtn("图片识别", onClick = { pickImage.launch("image/*") }, modifier = Modifier.weight(1f), kind = WzBtnKind.Line)
            }
            Spacer(Modifier.height(10.dp))
            // ===== 识别结果 =====
            WzCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("识别结果", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Mut, modifier = Modifier.weight(1f))
                    if (scanResult != null) {
                        WzBtn("复制", onClick = { copyText(scanResult.orEmpty()) }, small = true, kind = WzBtnKind.Line)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    scanResult ?: "识别结果会显示在这里",
                    fontSize = 13.sp, lineHeight = 19.sp, color = if (scanResult != null) Txt else Dim,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (message.isNotEmpty()) {
                    Text(message, fontSize = 12.sp, color = Acc, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}
