package com.hischedule.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 随滚动淡出的大标题容器：页面向下看、内容往上翻时，标题一边自然上移，
 * 一边慢慢缩小、变淡、向左上角偏移，最后消失（今日页的日期大标题用它）。
 *
 * 我的页原来的「我的」三字已删（2026-12-18，页顶换成居中账号区 `AccountHero` 形态），
 * 那里不再需要这个容器；组件保留给今日页。
 *
 * 它不钉在顶栏、也不改变布局：标题仍占着原来那块高度，只是视觉上随滚动进度
 * 做一层「缩 / 淡 / 左上漂」的变换。滚动回顶部时进度回到 0，标题原样回来。
 *
 * 进度直接由 [ScrollState.value] 映射，没有 animate*：手指跟到哪、标题就变到哪，
 * 松手惯性滚动也连续，不会出现「先滚一段、再补一段动画」的拖尾。
 *
 * 读取放在 `graphicsLayer` 块里，滚动时只重绘、不重组，不牵连整页。
 *
 * @param scrollState 当前页面的滚动状态。
 * @param distance 从完整显示到完全消失经过的滚动距离。默认 96dp：标题从状态栏下方
 *        到完全滑出上沿大约就是这个距离；给短了会出现「字还在屏幕上就淡没了」。
 * @param minScale 消失前的最小缩放比例（在完全透明那一刻达到）。默认 0.72。
 * @param driftX 消失时额外向左移动的距离。默认 28dp：够看出往左漂，又不至于抢在自然上滑前面冲出去。
 * @param driftY 消失时额外向上移动的距离。默认 20dp（在自然上移之外再加一点）。
 */
@Composable
fun FadeAwayTitle(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    distance: Dp = 96.dp,
    minScale: Float = 0.72f,
    driftX: Dp = 28.dp,
    driftY: Dp = 20.dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val distancePx = with(density) { distance.toPx() }
    val driftXPx = with(density) { driftX.toPx() }
    val driftYPx = with(density) { driftY.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            val progress = (scrollState.value / distancePx).coerceIn(0f, 1f)
            alpha = 1f - progress
            val scale = 1f - (1f - minScale) * progress
            scaleX = scale
            scaleY = scale
            // 从左上方起缩：视觉上是「往左上角收」，而不是原地中心缩。
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = -driftXPx * progress
            translationY = -driftYPx * progress
        },
    ) {
        content()
    }
}
