package com.hischedule.app.ui.design

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 窗口宽度分档与自适应布局常量（M4，2026-12-22）。
 *
 * HIG `layout.md › Size classes`：**按可用宽度分档，不看设备类型与方向**。
 * 分屏 / 自由窗口 / 旋转后可用宽度变了，档位自动跟着走。
 *
 * 这里不引 `material3-window-size-class`：断点只用三个数，自己算一行 `when` 就够，
 * 不为一个枚举多拉一个依赖。断点取 Android / Material 3 通行值（见 [AppLayout]）。
 */
enum class AppWidthClass {
    /** < 600dp：手机竖屏、分屏窄窗。 */
    Compact,

    /** 600–839dp：手机横屏（约 780dp）、小折叠展开、平板竖屏。 */
    Medium,

    /** ≥ 840dp：平板横屏、大折叠展开、宽屏窗口。 */
    Expanded,
}

/** 按可用宽度（dp）分档。边界：599 → Compact，600 → Medium，839 → Medium，840 → Expanded。 */
fun widthClassOf(widthDp: Float): AppWidthClass = when {
    widthDp >= 840f -> AppWidthClass.Expanded
    widthDp >= 600f -> AppWidthClass.Medium
    else -> AppWidthClass.Compact
}

/**
 * 根布局实测的可用宽度（dp）。
 *
 * 由 `AppRoot` 根的 `BoxWithConstraints` 下发（`LocalAppWindowWidth provides maxWidth`），
 * 是全 App 唯一宽度来源：不读 `LocalConfiguration.screenWidthDp`——MainActivity 用固定
 * 简体中文的 ConfigurationContext 接管了 resources，那份配置不会随旋转 / 改窗口更新。
 */
val LocalAppWindowWidth = compositionLocalOf { 360.dp }

/** 自适应布局的最大宽度 / 断点常量。所有页面从这一处取，不在页面里另写数字。 */
object AppLayout {
    /** 单栏页面（今日 / 我的 / 二级页）内容最大宽度，居中。 */
    val ContentMaxWidth: Dp = 600.dp

    /** 周课表（表头 + 网格 + 顶栏）最大宽度，居中；宽屏下只把列加宽到这一档。 */
    val WeekMaxWidth: Dp = 840.dp

    /** 宽屏下玻璃面板最大宽度，居中贴底。 */
    val SheetMaxWidth: Dp = 640.dp

    /** dock 最大总宽：等于 412dp 手机上的 252dp，宽屏不再拉长。 */
    val DockMaxWidth: Dp = 252.dp

    /** 左课表 + 右详情双栏从这一档宽度起启用（避免 840dp 竖屏平板把课表挤窄）。 */
    val TwoPaneMinWidth: Dp = 1000.dp

    /** 双栏模式下右侧详情栏宽度。 */
    val DetailPaneWidth: Dp = 340.dp

    /** 双栏模式下课表与详情栏之间的间隔。 */
    val TwoPaneGap: Dp = 16.dp

    /** 宽屏下贴底玻璃面板距屏幕上沿至少留出的呼吸。 */
    val SheetTopGap: Dp = 16.dp
}
