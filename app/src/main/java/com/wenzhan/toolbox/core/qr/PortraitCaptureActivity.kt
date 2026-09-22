package com.wenzhan.toolbox.core.qr

import com.journeyapps.barcodescanner.CaptureActivity

/**
 * 竖屏扫码 Activity：journeyapps 库默认在自身 manifest 里锁横屏，
 * 通过 ScanOptions.setCaptureActivity 指向本类（本应用 manifest 声明为 portrait）修正。
 */
class PortraitCaptureActivity : CaptureActivity()
