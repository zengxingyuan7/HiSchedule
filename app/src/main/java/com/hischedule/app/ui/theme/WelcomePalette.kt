package com.hischedule.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 首启欢迎页专属配色（2026-12-17 v2 海报式；同日晚收束为「系统灰底 + 单团 Accent 柔光」）。
 *
 * 为什么单独一份、而不塞进 [AppColors]：欢迎页的卡面、格底与柔光仍只服务于这一屏；
 * 放在 `ui/theme` 是为了让页面本身依然不写原始色值（守 `uiGuard`）。
 *
 * 配色对齐 App 现有三层：底 = 系统分组灰（浅 `#F2F2F7` / 深 `#000`），卡 = 白 / `#1C1C1E`，
 * 格底 = `SurfaceContainer`，柔光与划痕只取唯一强调色 `Accent`（systemBlue）的极淡一档；
 * 不再有暖纸底与天空蓝 / 杏橙 / 薄荷三团彩光——彩色只留在浮卡里的课程色上。
 */
data class WelcomeColors(
    val base: Color,
    val glow: Color,
    val cardFill: Color,
    val cardStroke: Color,
    val wellFill: Color,
    val swash: Color,
)

val LightWelcomeColors = WelcomeColors(
    base = Color(0xFFF2F2F7),
    glow = Color(0xFF007AFF).copy(alpha = 0.13f),
    cardFill = Color(0xFFFFFFFF),
    cardStroke = Color(0xFFE5E5EA),
    wellFill = Color(0xFFE5E5EA),
    swash = Color(0xFF007AFF).copy(alpha = 0.16f),
)

val DarkWelcomeColors = WelcomeColors(
    base = Color(0xFF000000),
    // 2026-12-23 暗色重做：柔光取 2025-06 参考档 systemBlue #0091FF（与 Accent 同源）。
    glow = Color(0xFF0091FF).copy(alpha = 0.20f),
    cardFill = Color(0xFF1C1C1E),
    cardStroke = Color(0x1FFFFFFF),
    wellFill = Color(0xFF2C2C2E),
    swash = Color(0xFF0091FF).copy(alpha = 0.24f),
)

/** 必须用 compositionLocalOf（追踪读取），切深浅时欢迎页才会跟着翻转。 */
val LocalWelcomeColors = compositionLocalOf { LightWelcomeColors }
