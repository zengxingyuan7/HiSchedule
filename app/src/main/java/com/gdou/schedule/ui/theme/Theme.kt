package com.gdou.schedule.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 仅浅色模式：中性白 surface + 黑色 primary，所有交互/按钮走黑白灰，
 * 其余色彩角色按 M3 规范补齐，让 Card / ListItem / TopAppBar / Dialog 开箱即用。
 */
private val LightColorScheme = lightColorScheme(
    primary = InteractionInk,
    onPrimary = Color.White,
    primaryContainer = InteractionPale,
    onPrimaryContainer = InteractionInk,

    secondary = InteractionMuted,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECEEF0),
    onSecondaryContainer = InteractionInk,

    tertiary = InteractionMuted,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECEEF0),
    onTertiaryContainer = InteractionInk,

    background = AppBackground,
    onBackground = TextPrimary,
    surface = AppSurface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceLow,
    onSurfaceVariant = TextSecondary,
    surfaceTint = InteractionInk,

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,

    outline = Outline,
    outlineVariant = Divider,

    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),

    inverseSurface = Color(0xFF2B3036),
    inverseOnSurface = Color(0xFFF2F4F7),
    inversePrimary = Color(0xFF9FA4AC),
    scrim = Color.Black,
)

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

@Composable
fun GdouScheduleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
