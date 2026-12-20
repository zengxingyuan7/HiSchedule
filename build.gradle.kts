// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.test) apply false
}

/**
 * UI 风格守卫：把「只用设计系统里的组件与 token」变成可执行的检查。
 *
 * 规则写在 docs/UI_STYLE.md 里，但文档拦不住赶进度的人（和 AI）——这一条能。
 * 加新界面后跑一次：`./gradlew uiGuard`（等价于 `python tools/ui_guard.py`）。
 */
tasks.register<Exec>("uiGuard") {
    group = "verification"
    description = "检查 UI 是否绕过了设计系统（原始色值 / Material 组件 / 独立 Dialog…）"
    workingDir = rootDir
    commandLine("python", "tools/ui_guard.py")
}