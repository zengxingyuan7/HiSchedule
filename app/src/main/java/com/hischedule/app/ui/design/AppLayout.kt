package com.hischedule.app.ui.design

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 根布局实测的可用宽度（dp）。
 *
 * 由 `AppRoot` 根的 `BoxWithConstraints` 下发，不读 `LocalConfiguration.screenWidthDp`——
 * MainActivity 用固定简体中文的 ConfigurationContext 接管了 resources，旋转 / 改窗口
 * 不重建 Activity 时那份配置不会更新。
 */
val LocalAppWindowWidth = compositionLocalOf { 360.dp }

/** 根布局实测的可用高度（dp），与 [LocalAppWindowWidth] 同源下发。 */
val LocalAppWindowHeight = compositionLocalOf { 800.dp }

/**
 * 当前是否横屏（可用宽 > 可用高）。
 *
 * 横屏时底部液态玻璃 dock 竖起到左侧、避让摄像头（挖孔在左）；竖屏保持原样。
 */
val LocalIsLandscape = compositionLocalOf { false }

/** 横屏可用性需要的尺寸常量（竖屏手机逐像素不变）。 */
object AppLayout {
    /** 宽屏下玻璃面板最大宽度，居中贴底。 */
    val SheetMaxWidth: Dp = 640.dp

    /** 面板距屏幕上沿至少留出的呼吸。 */
    val SheetTopGap: Dp = 16.dp

    /** dock 最大总宽：等于 412dp 手机上的 252dp，宽屏不再拉长。 */
    val DockMaxWidth: Dp = 252.dp

    /**
     * 窗口高度低于这一档视为「矮窗」（手机横屏约 361dp）：
     * 底部玻璃面板收紧上下留白、滚轮行高，保证标题 / 内容 / 底部按钮一屏放得下。
     */
    val CompactSheetHeight: Dp = 420.dp
}
