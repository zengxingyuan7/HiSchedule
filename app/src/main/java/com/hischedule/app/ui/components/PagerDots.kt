package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionInk

/** 未选中点是正圆、选中点拉成短胶囊：宽度差本身就是「当前在这页」的指示。 */
private val DotSize = 6.dp
private val ActiveDotWidth = 18.dp

/** 未选中点的灰：用主墨色压淡，保证是纯中性灰（Outline 偏蓝，在白底上会发冷）。 */
private const val InactiveDotAlpha = 0.22f

/**
 * 分页导航点：一排圆点，当前页拉长成胶囊，切换时宽度平滑过渡。
 *
 * 什么时候用：一组同级的页很窄（2–5 页），需要给下方的分页内容一个位置暗示
 * （成绩页「汇总 / 成绩分布」同卡左右滑，点在卡片下方居中）。
 * 什么时候别用：页数多（超过 5 个点会变成一条虚线，改用文字标签或轨道）；
 * 顶部/底部已有明确的文字标签且用户不需要位置暗示时也别加（那只是多一行噪音）。
 *
 * 只是状态指示，不负责点击切页：切页入口留在页面自己的标签或手势上，
 * 这样点不会做成 6dp 的极小触控目标。只有一页时不渲染。
 *
 * 颜色走语义色：未选中是主墨色压淡的纯中性灰（不用偏蓝的 Outline）；选中默认用
 * 品牌互动色 [Accent]，个别页面可通过 [activeColor] 覆盖为墨色（成绩页按用户要求换黑）。
 * @param currentPage 当前页下标，越界时按最近的一端钳住。
 * @param activeColor 选中点颜色，默认 [Accent]；只给需要墨色的调用点覆盖，不改全局默认值
 */
@Composable
fun PagerDots(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
    activeColor: Color = Accent,
) {
    if (pageCount <= 1) return
    val selectedPage = currentPage.coerceIn(0, pageCount - 1)
    val inactiveColor = InteractionInk.copy(alpha = InactiveDotAlpha)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val selected = index == selectedPage
            val width by animateDpAsState(
                targetValue = if (selected) ActiveDotWidth else DotSize,
                animationSpec = tween(MotionScale.of(AppMotion.Fade)),
                label = "pagerDotWidth",
            )
            Box(
                modifier = Modifier
                    .width(width)
                    .height(DotSize)
                    .clip(AppRadius.Capsule)
                    .background(if (selected) activeColor else inactiveColor),
            )
        }
    }
}
