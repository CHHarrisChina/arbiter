plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

android {
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    namespace = "com.Harris.DSH.Arbiter"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    signingConfigs {
        create("release") {
            val ksFile = file(System.getenv("ARBITER_KEYSTORE_PATH") ?: "arbiter.keystore")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("ARBITER_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("ARBITER_KEY_ALIAS") ?: "arbiter"
                keyPassword = System.getenv("ARBITER_KEY_PASSWORD") ?: System.getenv("ARBITER_STORE_PASSWORD") ?: ""
            }
        }
    }

    defaultConfig {
        applicationId = "com.Harris.DSH.Arbiter"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
    }
}

dependencies {
    // Compose Multiplatform（替代 AndroidX BOM）
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(compose.runtime)

    // Miuix（MIUI 风格 + 液态玻璃）
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-glass:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-squircle:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-glass-icons:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc01")

    // Kyant0 Liquid Glass（液态玻璃主题，纯 Compose 折射，无 native 层）
    implementation("io.github.kyant0:backdrop:2.0.1")

    // 终端：ConnectBot termlib（Apache 2.0，libvterm via JNI，Compose 组件）
    implementation("org.connectbot:termlib:0.3.15")

    // Stellar（独立 API，自带 PTY，uid 区分 Root/ADB）
    implementation("com.github.roro2239:Stellar-API:1.0.3")

    // Shevery 官方 Privilege API（含 Shizuku 兼容层，替代原版 Shizuku 依赖）
    // 注意：不能同时依赖 dev.rikka.shizuku:provider，两者的 namespace 都是 rikka.shizuku.provider
    implementation("com.hamondev.shevery.api:api:14.6.4")
    implementation("com.hamondev.shevery.api:provider:14.6.4")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.13.1")

    // 单元测试
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
