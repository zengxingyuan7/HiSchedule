package com.hischedule.app.ui.design

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 卡片外面的一段灰色说明。
 *
 * 用在「这一组是干什么的 / 有什么限制」这类注解上（开源许可页的授权说明就是它）。
 * 位置永远在相关卡片之后、缩进比卡片标题再进 4dp —— 读起来是这一组的注解，
 * 而不是卡片里多出来的一行。字号 13sp / 行高 20sp 固定，不要在调用处再改。
 */
@Composable
fun PageNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = AppType.BodySmall,
        lineHeight = 20.sp,
        color = TextSecondary,
        modifier = modifier.padding(
            start = SettingsStyle.ScreenPadding + 4.dp,
            end = SettingsStyle.ScreenPadding + 4.dp,
        ),
    )
}

/**
 * 页面最后一行小字：署名 / 版权 / 「内容随包分发」这类收尾。
 *
 * 全 App 的页脚只有这一种长相：12sp 居中、次要灰、与上一块内容隔 [AppSpacing.Md]。
 * 之前关于页写 11sp、更新日志写 12sp，同一层信息两个大小。
 */
@Composable
fun PageFooterNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = AppType.Footnote,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.Md),
    )
}

/**
 * 弹窗正文里的一段说明：居中、13sp、次要灰、占满卡片宽。
 *
 * 收的是原来在每个 `AppConfirmDialog` 的 content 里手写的那段
 * `Text(style = bodySmall, color = TextSecondary, textAlign = Center, modifier = fillMaxWidth)`。
 * 各处的字号（13 / 14sp）、行高（19 / 20sp）本来就不统一；现在只有这一种。
 *
 * **多段之间不要再各加 Spacer**：几段并排时自然衔接即可，段落间距在
 * 弹窗卡片内部已经够；只有「列表条目 + 结论句」这种分组（撞课提醒）才需要断开。
 *
 * @param color 默认是「说明」的次要灰。要当**结论**读的那一句（「N 门课程会一并删除，
 *        且不可恢复」）传 [TextPrimary]，否则整张卡都灰下去，销毁性动作会显得像旁注。
 */
@Composable
fun DialogNote(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TextSecondary,
) {
    Text(
        text = text,
        fontSize = AppType.BodySmall,
        lineHeight = 20.sp,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}
