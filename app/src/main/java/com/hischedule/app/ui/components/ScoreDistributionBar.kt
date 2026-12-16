package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 分布条里的一段：显示名、数量、条颜色。
 *
 * [valueColor] 只控制下方数量的文字颜色；不传时数量用主文字色，
 * 条本身仍用 [color]。需要强调「及格边缘 / 不及格」时才给数量单独传暖色或危险色。
 */
data class ScoreDistributionSegment(
    val label: String,
    val count: Int,
    val color: Color,
    val valueColor: Color? = null,
)

/**
 * 分段数量分布：上面一条连续横条按数量分宽度，下面是一排「区间 + 数量」。
 *
 * 什么时候用：一组**有序**区间，每段只有一个计数，想让用户一眼看出整体结构
 * （成绩页的累计分数分布）。段数固定、顺序固定，标签短。
 * 什么时候别用：时间趋势、连续曲线、需要比较多个系列——这些不是分布条能回答的问题；
 * 只有一段时也不要套，直接写一个数字更清楚。
 *
 * 颜色由调用方从 `ui/theme` 的语义色传入，组件不自己发明色值。
 * 数量为 0 的段不出横条，但标签和「0」仍保留，避免读者以为这一档不存在。
 *
 * @param segments 顺序就是显示顺序；数量为 0 的段也建议保留。
 */
@Composable
fun ScoreDistributionBar(
    segments: List<ScoreDistributionSegment>,
    modifier: Modifier = Modifier,
) {
    val visibleSegments = segments.filter { it.count > 0 }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppSpacing.Sm)
                .clip(AppRadius.Capsule),
        ) {
            visibleSegments.forEach { segment ->
                Box(
                    modifier = Modifier
                        .weight(segment.count.toFloat())
                        .fillMaxHeight()
                        .background(segment.color),
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.Md))
        Row(modifier = Modifier.fillMaxWidth()) {
            segments.forEach { segment ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = segment.label,
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.height(AppSpacing.Xs))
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
    }
}
