package com.hischedule.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 课表类空态注解：一枚小图 + 一句 13sp 中等字重灰字。
 *
 * 默认小图是手绘细线日历（「今天没有课」「本周没有课」「这一周没有课」「还没有课表」）；
 * 传 [emoji] 可换成彩色表情大图——如今日页当天课程全上完后上方的彩色 🎉，
 * 它不参与文字灰度，只作为收尾的小庆祝。
 *
 * **什么时候用**：页面主体没有课的时候。只换文案 / 小图，不换长相——这些话在页面里是同一类注解。
 *
 * **什么时候别用**：加载中 / 失败用 [com.hischedule.app.ui.design.HintSlot]；这里是「确实没有课」，
 * 不是「还在等」。也别给它加卡片、按钮或图标以外的装饰，空态越轻越好。
 *
 * 位置由调用方决定：周课表贴在表头下方，今日页跟在标题后面，二者都不在视口正中。
 */
@Composable
fun EmptyScheduleHint(
    text: String,
    modifier: Modifier = Modifier,
    emoji: String? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 日历线稿自己画，不用 Material 的 CalendarMonth：那一枚是实心填充、24dp 起步，
        // 放在一整片留白里比字还重，和首页那个日历线稿也不是同一套笔触。
        val hintColor = TextSecondary.copy(alpha = 0.55f)
        if (emoji != null) {
            // 彩色表情比 18dp 的线稿略大一号，才撑得住下面的灰字；不参与灰度着色。
            Text(
                text = emoji,
                fontSize = ScheduleHintEmojiSize,
                lineHeight = ScheduleHintEmojiLineHeight,
            )
        } else {
            Canvas(Modifier.size(ScheduleHintSize)) {
                val stroke = ScheduleHintStroke.toPx()
                val color = hintColor
                // 框体整体下移，给上方两条装订环留位置——Canvas 会裁掉画到边界外的部分。
                val top = ScheduleHintTop.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(stroke / 2f, top),
                    size = Size(size.width - stroke, size.height - top - stroke / 2f),
                    cornerRadius = CornerRadius(ScheduleHintCorner.toPx()),
                    style = Stroke(width = stroke),
                )
                // 表头横线：把日历和「一块板」区分开的那一条。
                val headerY = top + ScheduleHintHeader.toPx()
                drawLine(
                    color = color,
                    start = Offset(stroke / 2f, headerY),
                    end = Offset(size.width - stroke / 2f, headerY),
                    strokeWidth = stroke,
                )
                // 两条装订环，从框顶往上探出一小截。
                listOf(ScheduleHintRingInset.toPx(), size.width - ScheduleHintRingInset.toPx()).forEach { x ->
                    drawLine(
                        color = color,
                        start = Offset(x, top - ScheduleHintRingOut.toPx()),
                        end = Offset(x, top + ScheduleHintRingOut.toPx()),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = text,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
        )
    }
}

// 线稿内部的几何：18dp 画布、1.2dp 笔触。这些数值只属于这枚符号，
// 换成别的尺寸就会和页面里的字重、留白对不上，所以不外露、也不进 token。
private val ScheduleHintSize = 18.dp
private val ScheduleHintStroke = 1.2.dp
private val ScheduleHintTop = 3.6.dp
private val ScheduleHintCorner = 3.5.dp
private val ScheduleHintHeader = 4.8.dp
private val ScheduleHintRingInset = 5.4.dp
private val ScheduleHintRingOut = 2.4.dp

// 彩色表情大图的尺寸：24sp 比 18dp 线稿略大，彩色本身已经够醒目，不再加粗或描边。
private val ScheduleHintEmojiSize = 24.sp
private val ScheduleHintEmojiLineHeight = 28.sp
