package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 课表类空态注解：一枚 `AppIcons` 线稿 + 一句 17sp 墨色主句（可带一行 12sp 灰色副句）。
 *
 * 2026-12-22 去掉 Noto 彩色表情：今日页与周课表统一走线稿。苹果口径
 * `design-principles.md › Delight`「Don't mistake delight for decoration」——
 * 彩色沙滩伞 / 礼花是装饰，不是空态该有的愉悦。两页都传 `AppIcons.Calendar`
 * （Lucide calendar，中间没有点），同一类注解用同一张脸。
 * `contentDescription = null`（装饰，不参与读屏）。
 *
 * **什么时候用**：页面主体没有课或还没课表的时候，只换文案不换长相。
 *
 * **什么时候别用**：加载中 / 失败用 [com.hischedule.app.ui.design.HintSlot]；
 * 这里是「确实没有」，不是「还在等」。也别给它加卡片、按钮或图标以外的装饰。
 *
 * 位置由调用方决定：周课表贴在表头下方。今日页空态卡另有自己的线稿版
 * `TodayScreen.EmptyStateHint`（带动作行），不走本组件。
 */
@Composable
fun EmptyScheduleHint(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(ScheduleHintIconSize),
        )
        // 线稿画框没有彩色表情那圈透明留白，8dp 恰好把图标和主句读成一组。
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = text,
            fontSize = AppType.Body,
            lineHeight = ScheduleHintTitleLineHeight,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(AppSpacing.Xs))
            Text(
                text = subtitle,
                fontSize = AppType.Footnote,
                lineHeight = ScheduleHintSubtitleLineHeight,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// 线稿 24dp：与今日页空态卡的 EmptyStateHint 同一档，和 17sp 主句同重。
// 彩色表情的 32dp 画框里有约 3dp 透明留白，换成线稿后要收一档才不显大。
private val ScheduleHintIconSize = 24.dp

// 主句行高：显式指定，避免继承 Material 默认 24sp 行高把两行文字推远、字号节奏也失真。
private val ScheduleHintTitleLineHeight = 20.sp

// 副句行高：12sp 注释字，紧跟主句下方，留一行呼吸但不散开。
private val ScheduleHintSubtitleLineHeight = 17.sp
