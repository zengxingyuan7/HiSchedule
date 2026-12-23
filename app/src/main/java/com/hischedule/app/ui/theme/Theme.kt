package com.hischedule.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat

private fun colorScheme(colors: AppColors, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = colors.ink,
        onPrimary = colors.onInk,
        primaryContainer = colors.pale,
        onPrimaryContainer = colors.ink,

        secondary = colors.muted,
        onSecondary = colors.onInk,
        secondaryContainer = colors.fill,
        onSecondaryContainer = colors.ink,

        tertiary = colors.muted,
        onTertiary = colors.onInk,
        tertiaryContainer = colors.fill,
        onTertiaryContainer = colors.ink,

        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceLow,
        onSurfaceVariant = colors.textSecondary,
        // 深色不让 M3 用纯白 surfaceTint 给组件「提亮」；明暗层级显式给，不吃 M3 默认的偏紫深色。
        surfaceTint = Color.Transparent,
        surfaceBright = colors.surfaceHigh,
        surfaceDim = colors.background,

        surfaceContainerLowest = colors.surfaceLowest,
        surfaceContainerLow = colors.surfaceLow,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerHigh = colors.surfaceHigh,
        surfaceContainerHighest = colors.surfaceHighest,

        outline = colors.outline,
        outlineVariant = colors.divider,

        error = colors.dangerInk,
        onError = Color.White,
        errorContainer = colors.errorContainer,
        onErrorContainer = colors.onErrorContainer,

        inverseSurface = colors.ink,
        inverseOnSurface = colors.onInk,
        inversePrimary = colors.accent,
        scrim = colors.scrim,
    )
} else {
    lightColorScheme(
        primary = colors.ink,
        onPrimary = colors.onInk,
        primaryContainer = colors.pale,
        onPrimaryContainer = colors.ink,

        secondary = colors.muted,
        onSecondary = colors.onInk,
        secondaryContainer = colors.pale,
        onSecondaryContainer = colors.ink,

        tertiary = colors.muted,
        onTertiary = colors.onInk,
        tertiaryContainer = colors.pale,
        onTertiaryContainer = colors.ink,

        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceLow,
        onSurfaceVariant = colors.textSecondary,
        surfaceTint = colors.ink,

        surfaceContainerLowest = colors.surfaceLowest,
        surfaceContainerLow = colors.surfaceLow,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerHigh = colors.surfaceHigh,
        surfaceContainerHighest = colors.surfaceHighest,

        outline = colors.outline,
        outlineVariant = colors.divider,

        error = colors.dangerInk,
        onError = Color.White,
        errorContainer = colors.errorContainer,
        onErrorContainer = colors.onErrorContainer,

        inverseSurface = colors.ink,
        inverseOnSurface = colors.onInk,
        inversePrimary = colors.accent,
        scrim = colors.scrim,
    )
}

private val LightColorScheme = colorScheme(LightAppColors, dark = false)
private val DarkColorScheme = colorScheme(DarkAppColors, dark = true)
private val DarkHighContrastColorScheme = colorScheme(DarkHighContrastAppColors, dark = true)

/**
 * 圆角梯度整体放大：M3 默认的 4dp/8dp 在小控件（下拉菜单、Snackbar、输入框、chip）上偏尖，
 * 这里最小一档也从 12dp 起，配合界面里统一的大圆角卡片、胶囊按钮，整体不出现直角。
 */
private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(30.dp),
)

/**
 * 当前是否深色。**读这个，不要再用 [isSystemInDarkTheme]**。
 *
 * 原因见 MainActivity 的 `systemDark`：本 App 在 attachBaseContext 里把 locale 固定成中文，
 * 用的是 createConfigurationContext —— 那份 Resources 是独立的，系统更新全局配置时带不上它。
 * 所以「不重建 Activity」的前提下，resources 里的 uiMode 永远停在启动那一刻，
 * LocalConfiguration（进而 isSystemInDarkTheme）不会变。深浅状态改由 Activity 从
 * onConfigurationChanged 里接过来，从这里下发。
 */
val LocalDarkTheme = compositionLocalOf { false }

/**
 * 只用系统暗色开关，不提供应用内设置；状态栏图标跟随明暗反转。
 *
 * [highContrast]：系统「高对比度文字」开关（Android 14+）。只在深色下切到
 * [DarkHighContrastAppColors]（次级文字提亮、细边加硬、玻璃更实）；浅色保持原样。
 */
@Composable
fun HiScheduleTheme(
    dark: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val highContrastDark = dark && highContrast
    val colors = when {
        highContrastDark -> DarkHighContrastAppColors
        dark -> DarkAppColors
        else -> LightAppColors
    }
    val scheme = when {
        highContrastDark -> DarkHighContrastColorScheme
        dark -> DarkColorScheme
        else -> LightColorScheme
    }
    SystemBarsEffect(dark)
    // 这里不用 key(dark) 重建整棵子树。
    //
    // 曾经有这层 key：当时的 LocalAppColors 是 staticCompositionLocalOf，静态版本不追踪
    // 读取方，常驻组合的 tab（我的 / 周课表）切深浅后停在旧色，于是拿「重建整棵树」硬刷。
    // 根因后来在 Color.kt 修掉了（改成 compositionLocalOf，读取方会被标脏），key 就只剩代价：
    //
    //   1. key() 换掉的是 composition group，旧节点的 remember 与 rememberSaveable 全部作废
    //      （保存值随注册表一起注销，savedInstanceState 救不回来）→ 停在「我的」切深浅，
    //      tab 会莫名跳回「本周」；
    //   2. `composedTabs` / `warmingTab` 是普通 remember，重置回「本周」后与恢复出来的
    //      tabIndex 错开，选中页不在组合里 → 整屏空白、只剩 dock 亮着；
    //   3. dock 的 LiquidBottomTabs 拿 lambda 的**实例**当记忆 key，整树重建会让它内部的
    //      currentIndex 与真实选中项错位，切页直接卡死；
    //   4. 教务导入页的 WebView 会重建，且 `school` 参数（普通 remember）随之清空 → 空白页。
    //
    // 现在颜色变化只走 CompositionLocal 的失效传播：读过颜色的地方重组，其余什么都不动。
    // 如果将来发现某个页面切深浅后停在旧色，那是它把颜色 remember 住了，去修那一处，
    // 不要恢复这层 key。
    CompositionLocalProvider(
        LocalAppColors provides colors,
        LocalDarkTheme provides dark,
        LocalWelcomeColors provides if (dark) DarkWelcomeColors else LightWelcomeColors,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            shapes = AppShapes,
            content = content,
        )
    }
}

@Composable
private fun SystemBarsEffect(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as Activity).window
        val controller = WindowInsetsControllerCompat(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}
