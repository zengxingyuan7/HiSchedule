// 本地移植自 Kyant0/AndroidLiquidGlass (backdrop 2.0.2)。
// 上游为 KMP 模块，这里只保留 Android 目标：commonMain + androidMain 已合并到 src/main/java，
// expect/actual 声明已去掉，仅保留 Android 实现。

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.kyant.backdrop"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 31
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
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.kyant.shapes)
    implementation(libs.androidx.core.ktx)
    implementation("org.jetbrains:annotations:26.1.0")
}
