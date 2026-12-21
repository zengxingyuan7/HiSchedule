package com.hischedule.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 分布图里的一档：显示名、数量、柱颜色。
 *
 * [valueColor] 只控制上方数量的文字颜色；不传时数量用主文字色，
 * 柱本身仍用 [color]。需要强调「及格边缘 / 不及格」时才给数量单独传暖色或危险色。
 */
data class ScoreDistributionSegment(
    val label: String,
    val count: Int,
    val color: Color,
    val valueColor: Color? = null,
)

/** 柱区固定高度：柱高按「本档数量 / 最大档数量」在这个高度里取值，各行柱顶齐平。 */
private val BarAreaHeight = 44.dp

/** 柱宽：固定宽、在每档等分的列里水平居中，档多时比撑满列宽更透气。 */
private val BarWidth = 26.dp

/** 非零的最小柱高：1–2 门的小档也要露出一截圆头，不能细成一条线。 */
private val MinBarHeight = 6.dp

/** 只圆柱顶，柱底落平在共同基线上。 */
private val BarShape = RoundedCornerShape(topStart = AppRadius.Tag, topEnd = AppRadius.Tag)

/** 区间标签的行高：不显式指定会继承 Material 默认 24sp 行高，视觉上把标签推离柱子。 */
private val AxisLabelLineHeight = 16.sp

/** 单根柱子从 0 长到目标高度的时长。 */
private const val BarGrowMs = 360

/** 逐档错峰：后一档比前一档晚 28ms 起跳，五档合起来约 470ms，像一个波从高分段扫过去。 */
private const val BarStaggerMs = 28L

/**
 * 分段数量分布：一组**有序**区间，每档一根竖柱，柱高 = 本档数量 / 最大档数量。
 *
 * 什么时候用：一组有序区间、每段只有一个计数，想让用户一眼看出整体结构
 * （成绩页的累计分数分布）。段数固定、顺序固定，标签短。
 * 什么时候别用：时间趋势、连续曲线、需要比较多个系列——这些不是分布图能回答的问题；
 * 只有一段时也不要套，直接写一个数字更清楚。
 *
 * 每档自上而下是「数量 → 柱（空档保留浅色轨道）→ 区间名」，三者同一列居中对齐：
 * 数量在上方同一行、柱共享同一底线，扫一眼就能逐列对照。
 * 颜色由调用方从 `ui/theme` 的语义色传入，组件不自己发明色值。
 * 数量为 0 的档不画柱，但轨道、标签和「0」仍保留，避免读者以为这一档不存在。
 *
 * @param segments 顺序就是显示顺序；数量为 0 的段也建议保留。
 * @param active 这一页是否正显示在屏幕上：只有 true 时才播柱子的「从 0 长到目标高度」动画；
 *        相邻页在 HorizontalPager 里也会被提前组合，不传 true 会看不到生长过程。切走再回来会重播。
 */
@Composable
fun ScoreDistributionBar(
    segments: List<ScoreDistributionSegment>,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val maxCount = segments.maxOfOrNull { it.count } ?: 0
    // 每档柱子一条 0→1 的进度（错峰 + 补间），只影响柱高；标签、轨道、数量不参与动画。
    // 以各档数量作为重启依据：刷新成绩数量变了才重新长，同一份数据重组不会重播。
    val counts = remember(segments) { segments.map { it.count } }
    val grow = remember(counts) { List(counts.size) { Animatable(0f) } }
    LaunchedEffect(active, counts) {
        if (!active) {
            grow.forEach { it.snapTo(0f) }
            return@LaunchedEffect
        }
        grow.forEachIndexed { index, value ->
            if (counts[index] <= 0) {
                value.snapTo(0f)
            } else {
                launch {
                    if (index > 0) delay(index * BarStaggerMs)
                    value.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(BarGrowMs, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier) {
    // 每列宽度决定区间标签是否需要在连接号后折行；字号始终是 AppType.Footnote × 系统字号，
    // 不为了塞进一列而缩小（2.0 字号下仍是真的 2 倍大）。
    val labelStyle = TextStyle(fontSize = AppType.Footnote, lineHeight = AxisLabelLineHeight)
    val measurer = rememberTextMeasurer()
    val labelPaddingPx = with(LocalDensity.current) { 2.dp.roundToPx() }
    val columnWidthPx = with(LocalDensity.current) {
        (maxWidth / segments.size.coerceAtLeast(1)).roundToPx()
    } - labelPaddingPx
    val twoLineLabels = remember(segments, columnWidthPx, labelStyle) {
        segments.any { segment ->
            measurer.measure(
                text = segment.label,
                style = labelStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width > columnWidthPx
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 数量行：先给结论，柱只是它的长度注脚。
        Row(modifier = Modifier.fillMaxWidth()) {
            segments.forEach { segment ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = segment.count.toString(),
                        fontSize = AppType.RowTitle,
                        fontWeight = if (segment.count > 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (segment.count > 0) {
                            segment.valueColor ?: TextPrimary
                        } else {
                            TextSecondary
                        },
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.Xs))
        // 柱区：每列铺一层浅色轨道（空档也看得见位置），有数的柱从底线向上长。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarAreaHeight),
            verticalAlignment = Alignment.Bottom,
        ) {
            segments.forEachIndexed { index, segment ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .width(BarWidth)
                            .fillMaxHeight()
                            .clip(BarShape)
                            .background(InteractionPale),
                    )
                    if (segment.count > 0 && maxCount > 0) {
                        val fraction = segment.count.toFloat() / maxCount
                        val target = (BarAreaHeight * fraction).coerceAtLeast(MinBarHeight)
                        val progress = grow.getOrNull(index)?.value ?: 1f
                        Box(
                            modifier = Modifier
                                .width(BarWidth)
                                .height(target * progress)
                                .clip(BarShape)
                                .background(segment.color),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.Xs))
        // 区间行：和上方柱居中对应，不再让标签落在与色块无关的等分格子里。
        // 字号严格跟随系统字号（不缩字号）：2.0 下每列只有约 59dp，「90–100」单行放不下时
        // 在连接号后折成「90– / 100」两行，五档区间都完整可读且大小一致。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            segments.forEach { segment ->
                Text(
                    text = if (twoLineLabels) segment.label.replace("–", "–\n") else segment.label,
                    fontSize = AppType.Footnote,
                    lineHeight = AxisLabelLineHeight,
                    color = TextSecondary,
                    maxLines = if (twoLineLabels) 2 else 1,
                    softWrap = twoLineLabels,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 1.dp),
                )
            }
        }
    }
    }
}
