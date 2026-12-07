package com.hischedule.app.glass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** 按住水滴时的图标缩放（随按压进度插值）；所有格子同步，不随水滴位置变化。 */
internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

/** 按压进度（0~1）：图标在按下去时要提亮，压住强调色水滴时才看得清。 */
internal val LocalLiquidBottomTabPressProgress =
    staticCompositionLocalOf { { 0f } }

/**
 * 本格子被水滴覆盖的比例（0~1）。内容层做局部反馈（如只染被压住的图标）时从这里取，
 * 而不是读全局按压进度——否则按住任意位置所有图标一起变色。
 */
internal val LocalLiquidBottomTabCoverage =
    staticCompositionLocalOf { { 0f } }

/**
 * 是否响应点击。滑块的折射需要一个「透明的图标副本」作为采样源（见 tabsBackdrop），
 * 那份副本复用同一份 content，但绝不能带上 clickable —— 否则点一次会导航两次。
 */
internal val LocalLiquidBottomTabInteractive =
    staticCompositionLocalOf { true }

/**
 * tab 容器：负责缩放、点击和「记录自己在 root 里的坐标」。
 *
 * 图标是否被水滴染黑交给内容自己决定（见 [WaterDropTint]），
 * 因为只有内容知道图标的实际绘制区域。
 */
@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val pressedScale = LocalLiquidBottomTabScale.current
    val interactive = LocalLiquidBottomTabInteractive.current
    val waterDropProvider = LocalLiquidBottomTabWaterDrop.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 本格与水滴的横向重叠率（0~1）。derivedStateOf 里读水滴 lambda（内部是动画状态），
    // 动画推进时自动重算；缩放与颜色等局部反馈统一用这一个值。
    val coverage = remember {
        derivedStateOf {
            val drop = waterDropProvider().bounds
            val c = coords
            if (drop == Rect.Zero || c == null || c.size.width == 0) {
                0f
            } else {
                val o = c.positionInRoot()
                val overlap = (minOf(drop.right, o.x + c.size.width) -
                    maxOf(drop.left, o.x)).coerceAtLeast(0f)
                (overlap / c.size.width).coerceIn(0f, 1f)
            }
        }
    }

    CompositionLocalProvider(LocalLiquidBottomTabCoverage provides { coverage.value }) {
        Column(
            modifier
                // 缩放放 draw 阶段：graphicsLayer 里读动画状态在这套 Compose/backdrop 组合下不一定
                // 触发图层更新，而 draw 阶段读取一定能重绘。
                .onGloballyPositioned { coords = it }
                .drawWithContent {
                    // 图标只跟「按压进度」缩放，**不乘覆盖率**。
                    // 之前是 lerp(1f, pressedScale(), coverage)：覆盖率随水滴位置逐帧变化，
                    // 水滴一移动，每格图标就被拽着 1 → 1.18 → 1 来回鼓，看起来像一直在变大小
                    // （用户反馈）。覆盖率只用来决定「染黑多少」，不该再参与尺寸。
                    val s = pressedScale()
                    if (s != 1f) {
                        scale(s, s) { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                }
                // 透明采样层复用 content 时必须摘掉点击，避免导航触发两次。
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = onClick
                        )
                    } else {
                        Modifier
                    }
                )
                .fillMaxHeight()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

/**
 * 把一块内容按「与水滴的交集」分成两种情况画：
 * 落在水滴内的用 [inDrop]，其余用 [outside]。
 *
 * 画两遍 + 水滴路径裁切，而不是给内容加颜色滤镜 —— 滤镜只能整体改色，
 * 做不出「左半边黑、右半边灰」这种局部效果。
 */
@Composable
fun WaterDropTint(
    outside: @Composable BoxScope.() -> Unit,
    inDrop: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val waterDropProvider = LocalLiquidBottomTabWaterDrop.current
    Box(modifier) {
        // 底层：常态
        outside()
        // 上层：只保留落在水滴里的部分
        var selfOrigin by remember { mutableStateOf(Offset.Zero) }
        Box(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { selfOrigin = it.positionInRoot() }
                .drawWithContent {
                    val waterDrop = waterDropProvider()
                    val drop = waterDrop.bounds
                    if (drop == Rect.Zero) return@drawWithContent
                    // 水滴与组件都换算到 root 坐标，相减即得本地矩形。
                    val origin = selfOrigin
                    val local = Rect(
                        left = drop.left - origin.x,
                        top = drop.top - origin.y,
                        right = drop.right - origin.x,
                        bottom = drop.bottom - origin.y,
                    )
                    // 完全在水滴外面：这一层什么都不画。
                    if (local.right <= 0f || local.left >= size.width ||
                        local.bottom <= 0f || local.top >= size.height
                    ) {
                        return@drawWithContent
                    }
                    val path = Path().apply {
                        addRoundRect(RoundRect(local, CornerRadius(waterDrop.cornerRadius)))
                    }
                    clipPath(path) { this@drawWithContent.drawContent() }
                },
            content = inDrop,
        )
    }
}
