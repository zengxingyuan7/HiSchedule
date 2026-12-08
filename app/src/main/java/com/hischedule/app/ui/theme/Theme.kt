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
import androidx.compose.runtime.key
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
        surfaceTint = colors.ink,

        surfaceContainerLowest = colors.surfaceLowest,
        surfaceContainerLow = colors.surfaceLow,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerHigh = colors.surfaceHigh,
        surfaceContainerHighest = colors.surfaceHighest,

        outline = colors.outline,
        outlineVariant = colors.divider,

        error = Color(0xFFF2B8B5),
        onError = Color(0xFF410E0B),
        errorContainer = Color(0xFF4A1D1A),
        onErrorContainer = Color(0xFFFFDAD4),

        inverseSurface = Color(0xFFECEEF1),
        inverseOnSurface = Color(0xFF111317),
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

        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),

        inverseSurface = Color(0xFF2B3036),
        inverseOnSurface = Color(0xFFF2F4F7),
        inversePrimary = Color(0xFF9FA4AC),
        scrim = colors.scrim,
    )
}

private val LightColorScheme = colorScheme(LightAppColors, dark = false)
private val DarkColorScheme = colorScheme(DarkAppColors, dark = true)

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

/** 只用系统暗色开关，不提供应用内设置；状态栏图标跟随明暗反转。 */
@Composable
fun HiScheduleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) DarkAppColors else LightAppColors
    SystemBarsEffect(dark)
    CompositionLocalProvider(LocalAppColors provides colors) {
        // key(dark) 让深浅切换时整棵子树重建一次：常驻 tab（我的、周课表）不随导航栈
        // 销毁，只靠 CompositionLocal 通知会被 layerBackdrop / parked 的缓存挡住刷新。
        key(dark) {
            MaterialTheme(
                colorScheme = if (dark) DarkColorScheme else LightColorScheme,
                typography = Typography,
                shapes = AppShapes,
                content = content,
            )
        }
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
