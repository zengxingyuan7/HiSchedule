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
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextSecondary

/** 空态线稿尺寸：和 [EmptyScheduleHint] 那枚手画日历同一档，两页并排看着一样重。 */
private val EmptyHintIconSize = 22.dp

/**
 * 通用空态：一枚 [com.hischedule.app.ui.design.AppIcons] 的线稿图标 + 一句 13sp 灰字。
 *
 * **什么时候用**：页面确实没有内容，而且有一枚**属于这个页面**的图标——考试页给
 * `AppIcons.ClipboardCheck`、成绩页给 `AppIcons.ChartColumn`。图标用页面自己的那个，
 * 别拿一枚通用图标顶上：空态本来就是这一页唯一一张脸，认错了页等于换个页面。
 *
 * **什么时候别用**：课表类空态（今天没有课、本周没有课）传 [EmptyScheduleHint]——
 * 那枚日历是手画的线稿，和课表页的日历符号是同一套笔触；加载中 / 失败用
 * [com.hischedule.app.ui.design.HintSlot] + [com.hischedule.app.ui.design.CenteredHint]，
 * 这里表达的是「确实没有」，不是「还在等」。
 */
@Composable
fun EmptyHint(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    // 颜色比正文再淡一档：空态是注解，不该和页面标题抢注意力。
    val hintColor = TextSecondary.copy(alpha = 0.55f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = hintColor,
            modifier = Modifier.size(EmptyHintIconSize),
        )
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = text,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
        )
    }
}
