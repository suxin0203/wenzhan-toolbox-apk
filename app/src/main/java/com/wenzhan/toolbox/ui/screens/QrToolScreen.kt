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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as UiColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.wenzhan.toolbox.core.qr.QrTool
import com.wenzhan.toolbox.ui.theme.Acc
import com.wenzhan.toolbox.ui.theme.Txt
import com.wenzhan.toolbox.ui.theme.Bad
import com.wenzhan.toolbox.ui.theme.CardBg
import com.wenzhan.toolbox.ui.theme.CardBg2
import com.wenzhan.toolbox.ui.theme.Mut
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
        uri?.let {
            val bmp = context.contentResolver.openInputStream(it)?.use { ins ->
                BitmapFactory.decodeStream(ins)
            }
            val text = bmp?.let { QrTool.decodeBitmap(it) }
            if (text != null) {
                scanResult = text
                message = ""
            } else {
                message = "未在图片中识别到二维码"
            }
        }
    }

    fun copyText(value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("qr", value))
        message = "已复制"
    }

    fun generate() {
        if (input.isBlank()) { qrError = "请输入内容"; return }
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
            if (bmp == null) qrError = "内容过长，生成失败"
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
                kotlinx.coroutines.withContext(Dispatchers.Main) { message = "已保存到相册 Pictures/文栈工具箱" }
            } catch (t: Throwable) {
                kotlinx.coroutines.withContext(Dispatchers.Main) { message = "保存失败：${t.message}" }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Txt)
            }
            Text("二维码工具", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Txt)
        }
        Spacer(Modifier.height(10.dp))

        // 生成
        Text("生成二维码", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("输入文本 / 网址 / 密码") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { generate() }, modifier = Modifier.weight(1f)) { Text("生成二维码") }
                    OutlinedButton(
                        onClick = { qr?.let { saveToGallery(it) } },
                        enabled = qr != null,
                        modifier = Modifier.weight(1f)
                    ) { Text("保存到相册") }
                }
                if (qrError.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(qrError, color = Bad, fontSize = 11.5.sp)
                }
                qr?.let { bmp ->
                    Spacer(Modifier.height(12.dp))
                    OutlinedCard(colors = CardDefaults.cardColors(containerColor = UiColor.White), shape = RoundedCornerShape(16.dp)) {
                        Image(
                            bmp.asImageBitmap(),
                            contentDescription = "二维码",
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        // 扫码 / 图片识别
        Text("识别二维码", color = Mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scanLauncher.launch(
                            ScanOptions().apply {
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt("对准二维码")
                                setBeepEnabled(false)
                                setOrientationLocked(true)
                                setCaptureActivity(com.wenzhan.toolbox.core.qr.PortraitCaptureActivity::class.java)
                            }
                        )
                    }, modifier = Modifier.weight(1f)) { Text("扫码识别") }
                    OutlinedButton(
                        onClick = {
                            pickImage.launch("image/*")
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("图片识别") }
                }
                scanResult?.let { result ->
                    Spacer(Modifier.height(10.dp))
                    OutlinedCard(colors = CardDefaults.outlinedCardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("识别结果", color = Mut, fontSize = 11.sp)
                                Text("复制", color = Acc, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { copyText(result) })
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(result, fontSize = 13.sp, color = Txt, lineHeight = 19.sp)
                        }
                    }
                }
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = Acc, fontSize = 11.5.sp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
