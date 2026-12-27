package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.AppBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.variableBlur
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * 滚动边缘模糊半径：苹果 soft 样式是「微妙的模糊」，峰值取 6dp 即可把字迹化开，
 * 再大就会变成一块磨砂玻璃盖在顶栏上、边界感明显（2026-12-27 由 9dp 下调）。
 */
private val ScrollEdgeBlurRadius = 6.dp

/**
 * 滚动边缘模糊带：内容滑进顶栏 / 状态栏时，把那一带糊掉、并往上向底色淡出。
 *
 * 口径对齐 iOS 26 的 soft scroll edge effect（「subtle blur and fade applied to content
 * under toolbars」）：
 * - API 33+：**单通道可变半径**渐进模糊（`variableBlur`：上段满半径，收尾段半径 smoothstep→0），
 *   渐变的是「糊的程度」而不是「糊图透明度」，尾巴里不会出现清晰/模糊两份字叠加的闪动；
 *   过渡段要放在顶栏带内、且带尾就是 0（调用方别在带外拖一条短尾巴，否则会在正文行里切出硬感）；
 * - API 31–32 或 RuntimeShader 不可用：退回单层均匀模糊 + smoothstep 蒙版（把糊图按 alpha
 *   交叉回清晰内容），即 Haze 默认档同款近似，视觉连续但尾巴里是交叉淡化；
 * - [maxRadius] 为 0 或总高为 0 时不绘制。
 *
 * 采样源是页面内容录制的 [LayerBackdrop]（模糊带画在录制层外面，不会采到自己）。
 * 底色保护（[tintHeight] / [tintPeak]）叠在最上面，只在指定高度内（通常为状态栏）淡到 0。
 *
 * @param solidHeight 全糊区下沿（相对带顶）；以上保持满半径
 * @param totalHeight 整条带高（含收尾渐变段）；收尾段内半径 smoothstep 收到 0
 * @param visibleThresholdPx 滚动超过多少 px 才出现（课表页用标题行重叠阈值，其余页传 0）
 * @param fadeInMillis 出现/消失的透明度补间时长
 * @param hideDelayMillis 回顶后延迟多久再开始淡出（等惯性停稳；0 表示立即）
 * @param tintColor 底色保护色（通常与页面底色同源）
 * @param tintHeight 底色保护覆盖的高度（0 表示不铺）
 * @param tintPeak 底色保护在顶端的峰值不透明度
 */
@Composable
fun ScrollEdgeBlur(
    backdrop: Backdrop,
    scrollState: ScrollState,
    solidHeight: Dp,
    totalHeight: Dp,
    modifier: Modifier = Modifier,
    maxRadius: Dp = ScrollEdgeBlurRadius,
    visibleThresholdPx: Int = 0,
    fadeInMillis: Int = 140,
    hideDelayMillis: Int = 0,
    tintColor: Color = AppBackground,
    tintHeight: Dp = 0.dp,
    tintPeak: Float = 0.94f,
) {
    if (maxRadius <= 0.dp || totalHeight <= 0.dp) return

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(scrollState, visibleThresholdPx, hideDelayMillis) {
        snapshotFlow { scrollState.value > visibleThresholdPx }
            .collectLatest { scrolled ->
                if (scrolled) {
                    shown = true
                } else {
                    if (hideDelayMillis > 0) delay(hideDelayMillis.toLong())
                    shown = false
                }
            }
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = fadeInMillis),
        label = "scrollEdgeBlurAlpha",
    )
    if (alpha <= 0.001f) return

    val solidFraction = (solidHeight / totalHeight).coerceIn(0f, 1f)
    val maskStops = remember(solidFraction) { blurMaskStops(solidFraction) }
    val fadeEndFraction = if (tintHeight > 0.dp) {
        (tintHeight / totalHeight).coerceIn(0.05f, 1f)
    } else {
        0f
    }
    val fadeStops = remember(tintColor, fadeEndFraction, tintPeak) {
        if (fadeEndFraction > 0f) blurFadeStops(tintColor, fadeEndFraction, tintPeak) else null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .graphicsLayer { this.alpha = alpha },
    ) {
        if (isRuntimeShaderSupported()) {
            // Apple 同款：单张图一次模糊，半径沿 y 连续衰减；不需要 DstIn 蒙版 / 离屏交叉。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = {
                            variableBlur(
                                maxRadius = maxRadius.toPx(),
                                solidHeight = solidHeight.toPx(),
                                endHeight = totalHeight.toPx(),
                            )
                        },
                        // 不要高光 / 投影：这一条只是把下面的内容糊开，不该看起来像一块玻璃。
                        highlight = null,
                        shadow = null,
                    )
                    .drawWithContent {
                        drawContent()
                        if (fadeStops != null) {
                            drawRect(brush = Brush.verticalGradient(colorStops = fadeStops))
                        }
                    },
            )
        } else {
            // 低版本退化：统一半径模糊 + smoothstep 蒙版交叉淡化（单层，不叠多档）。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        // DstIn 蒙版只该吃掉这一条自己的像素，所以要单独离屏合成一层。
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = { blur(maxRadius.toPx()) },
                        highlight = null,
                        shadow = null,
                    )
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(colorStops = maskStops),
                            blendMode = BlendMode.DstIn,
                        )
                        if (fadeStops != null) {
                            drawRect(brush = Brush.verticalGradient(colorStops = fadeStops))
                        }
                    },
            )
        }
    }
}

/**
 * 退化档的模糊蒙版：`solidFraction` 以上保持全糊，往下按 smoothstep 收到 0。
 * 末端斜率归零，不留硬边（可变半径档不需要它）。
 */
private fun blurMaskStops(solidFraction: Float): Array<Pair<Float, Color>> {
    val steps = 16
    val start = solidFraction.coerceIn(0f, 1f)
    return Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val alpha = if (t <= start || start >= 1f) {
            1f
        } else {
            val u = ((t - start) / (1f - start)).coerceIn(0f, 1f)
            1f - u * u * (3f - 2f * u)
        }
        t to Color.Black.copy(alpha = alpha)
    }
}

/** 底色保护里顶端保持峰值的比例：上段先压到最实，往下才开始淡出。 */
private const val FadeHoldFraction = 0.32f

/**
 * 顶部向页面底色淡出的渐变：只在模糊带最上面的 [fadeEndFraction] 段内完成。
 * 顶端实、往下按 smoothstep 收到 0，之后保持 0——标题行里的内容只被糊开、不被底色盖掉。
 */
private fun blurFadeStops(
    fadeColor: Color,
    fadeEndFraction: Float,
    peak: Float,
): Array<Pair<Float, Color>> {
    val steps = 32
    val end = fadeEndFraction.coerceIn(0.05f, 1f)
    return Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val alpha = if (t >= end) {
            0f
        } else {
            val inFade = t / end
            val u = ((inFade - FadeHoldFraction) / (1f - FadeHoldFraction)).coerceIn(0f, 1f)
            peak * (1f - u * u * (3f - 2f * u))
        }
        t to fadeColor.copy(alpha = alpha)
    }
}
