package com.hischedule.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 课表类空态注解：一枚随包自带的 Noto 彩色表情 + 一句 13sp 中等字重主句（可带一行可选副句）。
 *
 * 统一用包内 Noto 原版表情，不再自绘也不用系统 emoji：各品牌手机长相一致，深浅模式通用。
 * 今日页的庆祝礼花与课表页的沙滩伞走同一套资源，都是轻松的小表情，不参与文字灰度。
 *
 * **什么时候用**：页面主体没有课或还没课表的时候。只换文案 / 表情，不换长相——这些话在页面里是同一类注解。
 *
 * **什么时候别用**：加载中 / 失败用 [com.hischedule.app.ui.design.HintSlot]；这里是「确实没有课」，
 * 不是「还在等」。也别给它加卡片、按钮或图标以外的装饰，空态越轻越好。
 *
 * 位置由调用方决定：周课表贴在表头下方，今日页跟在标题后面，二者都不在视口正中。
 */
@Composable
fun EmptyScheduleHint(
    text: String,
    @DrawableRes emojiRes: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 彩色表情比正文更轻、更小，只在需要一点轻松表情的时刻使用；不参与灰度着色。
        Image(
            painter = painterResource(emojiRes),
            contentDescription = null,
            modifier = Modifier.size(ScheduleHintEmojiSize),
        )
        // 表情画框四角带透明留白，间隔留 8dp 才不显挤。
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

// 彩色表情尺寸：32dp 的轻量点缀，只在空态这类需要收尾表情的时刻使用。
// 包内 Noto 素材四周自带少量透明留白，32dp 画框里实际墨迹约 29dp，与系统表情观感相近。
private val ScheduleHintEmojiSize = 32.dp

// 主句行高：显式指定，避免继承 Material 默认 24sp 行高把两行文字推远、字号节奏也失真。
private val ScheduleHintTitleLineHeight = 20.sp

// 副句行高：12sp 注释字，紧跟主句下方，留一行呼吸但不散开。
private val ScheduleHintSubtitleLineHeight = 17.sp
