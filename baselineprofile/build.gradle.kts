plugins {
    // 版本在根工程统一声明（apply false），这里只启用，避免插件重复解析。
    // Kotlin 支持由 AGP 9 内置，不再单独应用 org.jetbrains.kotlin.android。
    id("com.android.test")
}

/**
 * Baseline Profile 采集模块（Macrobenchmark）。
 *
 * 它不算业务代码：只在真机 / 模拟器上跑一遍正常使用的固定路线（冷启动 → 今日页 → 成绩 / 考试 /
 * 空教室 → 课表 → 我的），把这次执行真正走到的类与方法记下来，生成 `app/src/main/baseline-prof.txt`。
 * 不录横屏旋转、深浅色切换、字号切换这类改系统设置的路径；开头自动注入种子数据。
 * 之后安装 App 时由 `androidx.profileinstaller` 把这份 profile 交给系统预编译，
 * 冷启动和首次进二级页才不会一次性花上百毫秒去现编译。
 *
 * 跑法（真机已连；一加 / ColorOS 还要在开发者选项里开「USB 调试（安全设置）」和
 * 「禁用权限监控」，否则 instrumentation 拉不起来）：
 *
 *     ./gradlew :baselineprofile:connectedBenchmarkAndroidTest
 *
 * 只跑生成器（不跑 jank 套件）：
 *
 *     ./gradlew :baselineprofile:connectedBenchmarkAndroidTest \
 *       -Pandroid.testInstrumentationRunnerArguments.class=com.hischedule.baselineprofile.BaselineProfileGenerator
 *
 * 产物在：
 *     baselineprofile/build/outputs/connected_android_test_additional_output/
 *         benchmark/connected/<设备名>/BaselineProfileGenerator_generate-startup-prof.txt
 * 把它整份拷成 `app/src/main/baseline-prof.txt`（AGP 会自动合进 APK 的
 * `assets/dexopt/baseline.prof`），再 `assembleRelease` 即可。
 *
 * 注意：
 * - macrobenchmark 必须 ≥ 1.4.x。1.3.x 在 Android 16/17 上解析不了 `am start -W` 的启动统计，
 *   报 "Unable to confirm activity launch completion"（一加 ColorOS 上实测）。
 * - **每次跑完测试都会卸载被测 App**（instrumentation 的收尾），本地课表 / 登录态 / 成绩缓存
 *   一起没。生成器开头由 benchmark 变体的 `SeedDataActivity` 整库注入种子数据，不依赖原数据。
 * - `BaselineProfileRule.collect` 会重复迭代直到 profile 稳定（最多 15 轮，每轮约 40–50 秒）。
 */

// 和 app 用同一份签名：benchmark 模块与被测 App 包名不同但签名必须一致，否则装不上。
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
    namespace = "com.hischedule.baselineprofile"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 31
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 被测工程：直接跑 app 的 benchmark variant（= release 派生、未混淆改动、可 profile）。
    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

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

    buildTypes {
        create("benchmark") {
            isDebuggable = true
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
            matchingFallbacks += listOf("release")
        }
    }
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
