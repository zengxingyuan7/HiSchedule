package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 给固定高度的滚动区加「上下边缘渐隐」：文字滚到边界时淡出，而不是被矩形硬切一刀。
 *
 * 弹窗里的更新说明限高 220dp、靠 verticalScroll 翻，滚动时上下沿的整行文字会被视口
 * 直接切断，看起来像一条硬边。这里用 DstIn 渐变把上下各 [fade] 高的一段擦成透明，
 * 和 ScrollPage 顶栏模糊带同一套做法（离屏合成 + DstIn，只吃自己这一块的像素）。
 *
 * 只在「该方向还有内容」时才淡出：滚到顶时第一行完整显示，滚到底时最后一行完整显示，
 * 内容本来就没超过视口（maxValue == 0）则两侧都不淡。
 *
 * **必须写在 verticalScroll 之前**（modifier 链里靠外层）：这样蒙版作用在视口上，
 * 而不是那块比视口高得多的内容上。
 */
@Composable
fun Modifier.scrollEdgeFade(
    state: ScrollState,
    fade: Dp = 20.dp,
): Modifier {
    val fadePx = with(LocalDensity.current) { fade.toPx() }
    // derivedStateOf：滚动每帧都在变 value，但真正需要重组的只是「到没到边」这个布尔值。
    val atTop = remember(state) { derivedStateOf { state.value <= 0 } }
    val atEnd = remember(state) { derivedStateOf { state.value >= state.maxValue } }
    // targetValue 读在组合里、alpha 读在绘制里：滚动过程中不重组，只重画。
    val topAlpha = animateFloatAsState(
        targetValue = if (atTop.value) 0f else 1f,
        animationSpec = tween(160),
        label = "scrollFadeTop",
    )
    val bottomAlpha = animateFloatAsState(
        targetValue = if (atEnd.value) 0f else 1f,
        animationSpec = tween(160),
        label = "scrollFadeBottom",
    )

    return this
        // DstIn 蒙版只该吃掉这一块自己的像素，所以要单独离屏合成一层。
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (size.height <= 0f || fadePx <= 0f) return@drawWithContent
            val h = (fadePx / size.height).coerceIn(0f, 0.5f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 1f - topAlpha.value),
                    h to Color.Black,
                    (1f - h) to Color.Black,
                    1f to Color.Black.copy(alpha = 1f - bottomAlpha.value),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
}
