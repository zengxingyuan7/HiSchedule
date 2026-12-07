plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Release 签名：keystore.properties（gitignored）里放 keystore 路径与密码，
// 没有该文件时（CI / 别人 clone）release 构建退回未签名，不影响 debug。
val keystoreProps: Map<String, String> = rootProject.file("keystore.properties")
    .takeIf { it.exists() }
    ?.readLines()
    ?.mapNotNull { line ->
        val idx = line.indexOf('=')
        if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
    }
    ?.toMap()
    ?: emptyMap()

android {
    namespace = "com.hischedule.app"
    compileSdk {
        version = release(37)
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getValue("storeFile"))
                storePassword = keystoreProps.getValue("storePassword")
                keyAlias = keystoreProps.getValue("keyAlias")
                keyPassword = keystoreProps.getValue("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.hischedule.app"
        minSdk = 31
        targetSdk = 37
        // versionCode 只增不减：每装一次新的都要能盖住旧的，退回一个小号会让用户装不上。
        // 阶段约定：alpha = 内测（功能还在改），beta = 公测（功能冻结、开始收反馈），
        // 正式发版去掉后缀并接着往下排（1.0.0 → 1.0.1 …），versionCode 永远只加 1。
        versionCode = 13
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // debug 也用正式签名：手机上装的多半是 release 包，默认的调试签名与之冲突，
            // 覆盖安装会 INSTALL_FAILED_UPDATE_INCOMPATIBLE，只能卸载重装（课表数据全丢）。
            // 统一签名后 `adb install -r` 可直接覆盖，验证改动不必反复导课表。
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
            // 不用 AGP 的 optimization.packageScope 实验性全程序优化：
            // - beta02 带 kotlin.**  → 启动 IllegalAccessError（kotlin.sequences.d 可见性）
            // - beta03 带 kotlinx/**/androidx.** → 识别导课读写 DataStore 时
            //   "Field value_ for ... not found"（R8 把 PreferencesProto$Value.value_
            //   重命名成 f，protobuf 靠反射按原字段名访问，找不到）。
            // 该 DSL 不读 proguard-rules.pro、绕过库自带 consumer rules，反射冲突防不住。
            // 改用标准 R8（isMinifyEnabled），它会遵守 DataStore 的 consumer keep 规则。
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.jsoup)
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation(libs.junit)
    // android.jar 里的 org.json 是 Stub，JVM 单测里会直接抛异常；引入真实实现供测试用。
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
