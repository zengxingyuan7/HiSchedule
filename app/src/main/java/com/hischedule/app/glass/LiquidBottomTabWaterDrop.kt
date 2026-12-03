package com.hischedule.app.glass

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

/**
 * 当前水滴（滑块）在 root 坐标系里的位置与形状。
 *
 * 图标据此判断「自己被水滴盖住了多少」：水滴滑到一个图标上时，
 * 只有落在水滴范围内的那部分变黑，露在外面的部分仍是原来的灰。
 */
data class LiquidBottomTabWaterDrop(
    /** 水滴矩形（root 坐标）。 */
    val bounds: Rect,
    /** 圆角半径：水滴是胶囊，两端按这个半径画圆。 */
    val cornerRadius: Float,
)

/**
 * 用 lambda 而不是直接给值：水滴位置每帧随动画变化，
 * 通过 lambda 在绘制阶段读取，动画推进时才会持续重绘。
 */
internal val LocalLiquidBottomTabWaterDrop =
    staticCompositionLocalOf<() -> LiquidBottomTabWaterDrop> {
        { LiquidBottomTabWaterDrop(Rect.Zero, 0f) }
    }
