package com.hischedule.app.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * 按系统字号放大基准尺寸（`base × fontScale`）。
 *
 * 含文字的定高容器、定宽列、自绘几何在 2.0 字号下要按**真 2 倍**留出空间：
 * - 写死 dp 会把字裁掉；
 * - 缩小字号凑宽度又违背「真 2 倍字体」。
 *
 * 统一约定（2026-12-21 全仓审计）：
 * 1. 能 `heightIn(min)` / `widthIn(min)` 让内容自己撑开的，优先用 min 约束；
 * 2. 有兄弟节点依赖同一几何（自绘、`fillMaxHeight`、外部占位计算）的，用本函数派生；
 * 3. 1.0 字号下 `base × 1.0 == base`，视觉不变。
 */
@Composable
fun Dp.scaledByFontScale(): Dp = this * LocalDensity.current.fontScale
