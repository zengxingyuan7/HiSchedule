package com.hischedule.app.ui

import androidx.compose.ui.unit.dp

/**
 * 底部 dock 的排版尺寸。
 *
 * AppRoot 里画 dock、周课表里让内容「刚好停在 dock 上方」，两处读的必须是同一组数，
 * 否则拉到底时最后一节的落点会差出几 dp：要么被 dock 压住一条边，要么悬在半空。
 */
internal val DOCK_HEIGHT = 56.dp
internal val DOCK_BOTTOM_MARGIN = 8.dp

/**
 * dock 隐藏时整体下移的距离，要大于它自身的高度 + 底部边距，才能完全滑出屏幕下沿。
 * 显隐只用 offset 平移（布局阶段，不建绘制层），玻璃阴影才不会首帧呈方角再闪回圆角。
 */
internal val DOCK_HIDDEN_SHIFT = DOCK_HEIGHT + DOCK_BOTTOM_MARGIN + 24.dp
