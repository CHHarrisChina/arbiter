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
        // 与 compileSdk 对齐；MT 等工具显示的「支持最高安卓 X」看的就是这个值。
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.1"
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
    // Compose Multiplatform锛堟浛浠?AndroidX BOM锛?
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.ui)
    implementation(compose.runtime)

    // Miuix锛圡IUI 椋庢牸 + 娑叉€佺幓鐠冿級
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-glass:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-squircle:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-glass-icons:0.9.5-rc01")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.5-rc01")

    // Kyant0 Liquid Glass锛堟恫鎬佺幓鐠冧富棰橈紝绾?Compose 鎶樺皠锛屾棤 native 灞傦級
    implementation("io.github.kyant0:backdrop:2.0.1")

    // 缁堢锛欳onnectBot termlib锛圓pache 2.0锛宭ibvterm via JNI锛孋ompose 缁勪欢锛?
    implementation("org.connectbot:termlib:0.3.15")

    // Stellar锛堢嫭绔?API锛岃嚜甯?PTY锛寀id 鍖哄垎 Root/ADB锛?
    implementation("com.github.roro2239:Stellar-API:1.0.3")

    // Shevery 瀹樻柟 Privilege API锛堝惈 Shizuku 鍏煎灞傦紝鏇夸唬鍘熺増 Shizuku 渚濊禆锛?
    // 娉ㄦ剰锛氫笉鑳藉悓鏃朵緷璧?dev.rikka.shizuku:provider锛屼袱鑰?namespace 閮芥槸 rikka.shizuku.provider
    implementation("com.hamondev.shevery.api:api:14.6.4")
    implementation("com.hamondev.shevery.api:provider:14.6.4")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.13.1")

    // 鍗曞厓娴嬭瘯
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
