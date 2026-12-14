package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TopScrim
import kotlin.math.cos

/**
 * 页面顶栏压的那层灰幕：内容往上滑到自己下面时淡入，把滑过去的那一截压暗。
 *
 * 什么时候用：**固定顶栏 + 标题要反白的页面**（标题压在滚动的白卡 / 白课表上，
 * 黑字会糊，只能翻成白字；没有这层灰，白字压在纯白卡片上等于消失）。
 * 什么时候别用：标题不反白的页面（如带 [PageTopBar] 的二级页）——那里顶栏只做模糊、
 * 文字保持原色，多一层灰只是让顶栏发脏。
 *
 * 与课表页 `WeekScreen.TopScrim` 是同一套曲线和同一个浓度：两页的手感必须一致，
 * 所以这里取的是同一组色标（那段代码还在课表页里留着一份，改动时要两边一起看）。
 *
 * @param height 灰幕总高：状态栏 + 标题行 + 下方 [ScrimTail] 渐隐段。短了会在下沿留一条硬边。
 * @param threshold 滚动超过多少像素开始出现。默认为「标题行被内容顶到」的那一档。
 */
@Composable
fun PageTopScrim(
    scrollState: ScrollState,
    height: Dp,
    modifier: Modifier = Modifier,
    threshold: Dp = ScrimThreshold,
) {
    val visible = rememberScrolledPast(scrollState, threshold)
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        // 出现得慢一点：忽然冒出一片灰很突兀，慢慢浮上来才像「玻璃在身边变磨砂」。
        animationSpec = tween(durationMillis = 240),
        label = "pageTopScrimAlpha",
    )
    if (alpha <= 0.001f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .background(Brush.verticalGradient(*ScrimStops)),
    )
}

/**
 * 压在灰幕上的标题色：没滚时是正常的墨色，内容滑到标题下面后翻成白。
 *
 * 深色页不翻：那边底色本来就暗，标题本来就是浅色，再翻一次就成了「白底白字」的反面。
 * 读 [LocalDarkTheme] 而不是 `isSystemInDarkTheme()`——后者的 LocalConfiguration
 * 在本 App 里不随系统 uiMode 更新（见 MainActivity.systemDark）。
 */
@Composable
fun rememberTopBarInk(
    scrollState: ScrollState,
    threshold: Dp = ScrimThreshold,
): Color {
    val over = rememberScrolledPast(scrollState, threshold)
    val dark = LocalDarkTheme.current
    val color by animateColorAsState(
        targetValue = if (over && !dark) OnInteractionInk else InteractionInk,
        animationSpec = tween(durationMillis = 120),
        label = "pageTopBarInk",
    )
    return color
}

/** 标题滑进内容的那一档：标题在标题行里垂直居中，内容顶到它下沿就已经开始互相压了。 */
private val ScrimThreshold = 16.dp

/** 灰幕在标题行下面继续淡出的一段：和课表页 `TopScrimTail` 同值。 */
val ScrimTail = 64.dp

/**
 * 灰幕色标：按余弦曲线细分成 25 段，顶端满浓度、中段仍留得住灰、末端自然收 0。
 *
 * 末端不能用直线：直线收尾会留下一个「斜率突然变平」的拐角，那一下就是灰幕下沿
 * 能看见的那道边。
 */
private val ScrimStops: Array<Pair<Float, Color>>
    @Composable get() {
        val color = TopScrim
        val steps = 24
        return Array(steps + 1) { i ->
            val t = i / steps.toFloat()
            val a = ScrimPeakAlpha * (1f + cos(Math.PI * t).toFloat()) / 2f
            t to color.copy(alpha = a)
        }
    }

/** 顶端浓度：0.38 能压住白卡，又不会把浅色页面糊成一块深灰。 */
private const val ScrimPeakAlpha = 0.38f

/** 滚动是否已越过阈值。`derivedStateOf` 只在跨过阈值时通知，不在每一帧都重组顶栏。 */
@Composable
private fun rememberScrolledPast(scrollState: ScrollState, threshold: Dp): Boolean {
    val thresholdPx = with(LocalDensity.current) { threshold.toPx() }
    val over by remember(scrollState, thresholdPx) {
        derivedStateOf { scrollState.value > thresholdPx }
    }
    return over
}
