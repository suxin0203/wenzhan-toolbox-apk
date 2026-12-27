<div align="center">

# ⚡ 文栈工具箱

**电动车服务工具箱 · 智霸锂电查询 / 蓝牙电显 / 小牛调压 / 门锁密码 / 二维码工具**

一套 Kotlin + Jetpack Compose 打造的全能电动车伴侣 App

[![Version](https://img.shields.io/badge/version-0.8.3-14b8a6?style=flat-square)](../../releases)
[![Platform](https://img.shields.io/badge/platform-Android%2012%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](../../releases)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](#)
[![Download](https://img.shields.io/badge/APK-Releases-14b8a6?style=flat-square&logo=github&logoColor=white)](../../releases)

</div>

---

## 📖 简介

**文栈工具箱**是一款面向两轮电动车用户的工具型 Android 应用，围绕「电池」「车辆」「日常工具」三个场景持续迭代：

- 🔋 **智霸锂电**——联网查询电池实时状态（电量 / 电压 / 温度 / 定位 / 单体电压）
- 📡 **蓝牙电显**——免联网、免连接，直接解析周边电池广播获取电量，支持多电池绑定
- 🛵 **小牛调压**——蓝牙连接车辆，485 配置协议电压档位切换（48V / 60V / 72V）
- 🔐 **门锁临时密码**、**二维码工具** 等实用小工具

界面基于 Jetpack Compose + Material 3 全新构建，配有**液态玻璃质感底栏**、自绘电池图标与电量圆环动画，深色 / 浅色 / 跟随系统三套主题。

## ✨ 功能特性

### 🔋 电池

| 功能 | 说明 |
| --- | --- |
| **智霸锂电查询** | 短信验证码登录 + 绑定电池编号，实时查询电量、电压、温度、定位轨迹、单体电压等完整信息 |
| **蓝牙电显** | 纯本地解析周边电池广播（`编号+SOC` 协议），支持智霸 / 小哈系命名格式，多电池绑定与实时电量列表 |
| **未知电池兼容** | 自动识别"仅编号广播"的换电 / 租电款电池并可绑定追踪在线状态；品牌规则表化，便于扩展适配 |
| **深度探测（GATT）** | 内置只读协议调查工具：连接未知电池、枚举数据格、发送只读查询帧并全量记录，用于协议分析 |
| **电池控制（云端）** | MOS 放电开关（二次确认）、充电限流（5/10/15/20A + 自定义）、鸣笛寻电池、出厂规格图查看——私售/租电通吃 |
| **电量圆环** | 首页大数字电量 + 阈值变色圆环（低电量红色警示，屏宽自适应） |

### 🛵 车辆

| 功能 | 说明 |
| --- | --- |
| **小牛调压** | 蓝牙连接小牛车辆，步骤式向导完成 48V / 60V / 72V 电压配置切换（485 配置协议） |
| **方案制交互** | 推荐 / 备选双方案引导，降低误操作风险 |

### 🧰 工具与服务

| 功能 | 说明 |
| --- | --- |
| **门锁临时密码** | 动态临时密码生成（内测中） |
| **二维码工具** | 文本生成二维码、扫码识别、图片解析 |
| **Base64 工具** | 文本编码 / 解码（UTF-8），一键复制 |
| **时间戳工具** | 时间戳 ↔ 日期互转（10/13 位自动识别），实时当前值 |
| **蓝牙电量小组件** | 桌面电池电量卡片，后台定时刷新（默认关闭，按需开启） |
| **悬浮胶囊** | 悬浮窗实时显示电量，可拖动、三档大小 |
| **诊断日志** | 蓝牙全量广播留存 + 一键导出 / 分享，方便远程排查 |

## 📱 界面预览

| 智霸锂电 | 蓝牙电显 | 工具箱 | 设置 |
|:---:|:---:|:---:|:---:|
| ![智霸锂电](docs/screenshots/smart.png) | ![蓝牙电显](docs/screenshots/ble.png) | ![工具箱](docs/screenshots/tools.png) | ![设置](docs/screenshots/settings.png) |

## 📥 下载安装

前往 [**Releases**](../../releases) 页面下载最新 APK（如 `文栈工具箱-v0.7.1.apk`），直接安装即可。

> - 系统要求：**Android 12（API 31）及以上**
> - 安装包约 3MB，R8 精简 + 签名校验
> - 蓝牙功能需要「附近的设备」权限；联网查询需要短信验证码登录
> - **应用内升级**：安装本版本后，新版本发布可直接在「设置 → 检查版本更新」检测并下载安装（GitHub Releases 同源，支持断点续传与镜像加速），无需再访问网页
> - **v0.8.2 布局重构（方案 B）**：底栏改名 电池 / 工具 / 我的；首页顶部「智霸电池 / 蓝牙电池」来源切换，右上角进入「智霸账户」，底部固定「小牛调压 / 桌面小组件」入口；新增 桌面小组件 说明页；长说明统一收进「?」问号（点开才显示）
> - **v0.8.3 方案 B 完整落地**：电池详情 概览/控制 分段；蓝牙拆出「高级与诊断」；小牛调压 4 步向导 + 独立「工程」；日志 请求/蓝牙/小牛 三合一

## 🛠️ 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 | Kotlin 2.4 |
| UI | Jetpack Compose + Material 3（BOM 2026.12） |
| 视效 | AndroidLiquidGlass（液态玻璃底栏）、自绘 Vector 图标、圆环动画 |
| 蓝牙 | 原生 BLE 扫描 / GATT，自定义协议解析与只读探测 |
| 存储 | DataStore（轻量状态持久化） |
| 异步 | Kotlin Coroutines + StateFlow |
| 构建 | Gradle 9.9 · AGP 9.5 · JDK 21 · R8 |

## 🏗️ 项目结构

```
app/src/main/java/com/wenzhan/toolbox/
├── MainActivity.kt          # 入口
├── core/
│   ├── battery/             # 智霸联网电池：仓库层 / 状态流
│   ├── blebattery/          # 蓝牙电显：扫描器 / 协议解析 / 品牌规则表 / GATT 只读探测
│   ├── niu/                 # 小牛：BLE 客户端与调压协议
│   ├── lock/                # 门锁临时密码算法
│   ├── qr/                  # 二维码工具
│   └── remote/              # 远程配置（公告 / 升级提示）
├── data/                    # AppStore 本地持久化
├── service/                 # 常驻通知监控 / 悬浮胶囊服务
├── widget/                  # 桌面蓝牙电量小组件
├── logs/                    # 请求日志
└── ui/
    ├── screens/             # 各功能页面（Compose）
    ├── glass/               # 液态玻璃底栏
    ├── icons/               # 自绘图标
    └── theme/               # 主题与色板
```

## 🔨 从源码构建

```bash
# 环境要求：JDK 21 + Android SDK 37
git clone <本仓库地址>
cd WenzhanToolbox
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

> 🔑 **接口密钥**：出于合规考虑，「智霸锂电」的接口签名密钥不随源码分发。构建前请在项目根目录 `local.properties`（或环境变量）中配置 `wz.memberSecret` 与 `wz.memberAppKey` 两项，即可启用联网查询；未配置时其余功能不受影响。

> 版本号规则：`versionCode` 取构建当天日期自动生成，`versionName` 随功能版本演进。

## ⚠️ 免责声明

1. 本项目为**个人学习与兴趣项目**，与「智霸」「小牛」等品牌官方无关，接口均为民间研究实现，随时可能失效。
2. **小牛调压**功能会向车辆写入电压配置参数，请务必在**自有车辆**上操作，并了解相关风险；因不当使用造成的一切后果由使用者自行承担。
3. 蓝牙相关功能仅读取设备广播与公开数据，不包含任何解锁、控制类指令；请在**自有或已授权设备**上使用。
4. 请勿将本项目用于任何商业用途。

## 📄 许可证

个人项目，仅供学习交流使用，暂未采用开源许可证。如需引用代码或界面设计，请先联系作者。

---

<div align="center">

**如果这个项目对你有帮助，欢迎点个 ⭐ Star**

</div>
