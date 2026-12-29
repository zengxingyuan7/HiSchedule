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
        version = release(37) {
            minorApiLevel = 1
        }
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
        // versionCode 只增不减：新包必须能覆盖旧包，回退版本号会导致用户无法安装。
        versionCode = 47
        // 1.7.2 正式版：考试 / 成绩 / 空教室对照教务接口修复、登录页「校园通行证」改版与
        // 设备指纹持久化、开源许可页改版、更新下载支持后台进行；数据库 v16 → v18 自动迁移，
        // 与 1.7.1 同签名，覆盖安装不丢数据。
        versionName = "1.7.2"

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
        /**
         * Baseline Profile 采集用的构建类型：和 release 完全一致（含 R8），只多一个
         * 「可被 shell 剖析」——profile 必须采自真实会发出去的产物，否则被裁掉的类
         * 出现在 profile 里、真要用的类又没采到。由 `:baselineprofile` 模块驱动。
         */
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            isDebuggable = false
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
            // 使用标准 R8（isMinifyEnabled），遵守 proguard-rules.pro 与库自带的 consumer rules。
            // 不用 AGP 实验性 optimization.packageScope：它绕过 proguard 规则与 consumer rules，
            // 依赖反射的库（如 DataStore / Protobuf）会因字段被重命名而在运行时找不到字段。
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
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.jsoup)
    // 桌面小组件：Glance（Compose 风格的 AppWidget 壳，跑在桌面进程里，只能用它自己的
    // 那套基础组件——没有 backdrop、没有阴影，见 ui/widget/ 的说明）。
    implementation(libs.androidx.glance.appwidget)
    // 本地移植的 kyant0/backdrop（见 backdrop/ 模块），不再依赖 Maven 上的 2.0.1。
    implementation(project(":backdrop"))
    implementation(libs.kyant.shapes)
    // 把 baseline-prof.txt 安装到系统（ART）里；没有它，profile 不会自动生效。
    implementation(libs.androidx.profileinstaller)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation(libs.junit)
    // android.jar 里的 org.json 是 Stub，JVM 单测里会直接抛异常；引入真实实现供测试用。
    testImplementation("org.json:json:20261213")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

/**
 * 发版后执行 `./gradlew archiveMapping`：把 R8 的 mapping.txt 按版本号存一份到
 * `release-backup/mapping/`（该目录在 .gitignore 里，不进仓库）。
 *
 * 为什么单独做成任务：mapping.txt 是在 `assembleRelease` 里顺手生成的，但它在
 * `build/` 下面——`clean`、换分支、换机器都会把它抹掉。线上崩溃栈一旦没有对应的
 * mapping，就只能看一串 a.b.c，永久无法还原。所以每发一版都要把它挪到 build 目录之外。
 */
tasks.register<Copy>("archiveMapping") {
    val mapping = layout.buildDirectory.file("outputs/mapping/release/mapping.txt")
    val version = android.defaultConfig.versionName.orEmpty()
    from(mapping)
    into(rootProject.layout.projectDirectory.dir("release-backup/mapping"))
    rename { "mapping-v$version.txt" }
    onlyIf { mapping.get().asFile.isFile }
}
