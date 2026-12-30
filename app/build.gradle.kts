import java.time.LocalDate
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.wenzhan.toolbox"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.wenzhan.toolbox"
        minSdk = 31
        targetSdk = 34
        // 版本号 = 打包当天日期（如 20260926），自动生成免维护：同日重打包同号，跨天必递增。
        // 远程升级判定：mock 接口 update.versionCode 填「最新包的打包日期」，大于设备上的就弹升级。
        val d = LocalDate.now()
        versionCode = d.year * 10000 + d.monthValue * 100 + d.dayOfMonth
        versionName = "0.9.2"
        // 接口签名密钥（开源脱敏）：真实值放 local.properties(wz.memberSecret/wz.memberAppKey)
        // 或同名环境变量，不随源码分发；未配置时为空串，联网查询功能提示不可用。
        val lp = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { stream -> load(stream) }
        }
        val memberSecret = lp.getProperty("wz.memberSecret") ?: System.getenv("WZ_MEMBER_SECRET") ?: ""
        val memberAppKey = lp.getProperty("wz.memberAppKey") ?: System.getenv("WZ_MEMBER_APP_KEY") ?: ""
        buildConfigField("String", "WZ_MEMBER_SECRET", "\"$memberSecret\"")
        buildConfigField("String", "WZ_MEMBER_APP_KEY", "\"$memberAppKey\"")
    }

    buildTypes {
        release {
            // 个人自用：挂 debug 签名方便直接安装；R8 全量压缩
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // 只保留实际用到的语言资源（App 只有中文，系统库自带的几十种翻译全部裁掉）
        localeFilters += listOf("zh-rCN", "en")
    }
    packaging {
        resources.excludes += "META-INF/{AL2.0,LGPL2.1}"
        // 精简瘦身：去掉依赖库的 LICENSE / .version 等打包元数据（运行时不用）
        resources.excludes += "META-INF/*.version"
        resources.excludes += "META-INF/**/LICENSE.txt"
        resources.excludes += "META-INF/LICENSE*"
        resources.excludes += "META-INF/version-control-info.textproto"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    // 液态玻璃底栏（Backdrop，Apache-2.0）
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("io.github.kyant0:shapes:1.2.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0") { isTransitive = false }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
