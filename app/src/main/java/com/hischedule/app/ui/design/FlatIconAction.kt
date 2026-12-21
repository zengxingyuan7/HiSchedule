package com.hischedule.app.ui.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 页面正文里的扁平图标入口：图标在上、文字在下，没有胶囊壳。
 * 整格可点，按下铺一层浅灰，和全 App 的可点行走同一套 [pressHighlight] 反馈。
 *
 * 为什么是竖排：这一行里并列三个入口，而三个名字的字数不一样（考试 / 成绩 / 空教室）。
 * 横排时每格宽度相同、内容居中，图标的位置就被文字长度推着走，三个图标对不齐；
 * 竖排之后三个图标落在同一根水平线上，文字长度只影响自己脚下那几毫米，
 * 一眼扫过去是「三个并列的去处」，而不是「三段长短不一的文字」。
 *
 * 什么时候用：从这一页跳去另一页的功能入口，要融进页面的阅读流里
 * （页面正文里并列的几个入口就是这一档）；不是浮在内容之上的控件。
 *
 * 什么时候别用：
 * - 功能层（顶栏 / dock / 浮在滚动内容上）→ `LiquidActionButton` / `RoundIconButton`，
 *   那里底下有真实内容可以折射，玻璃才成立；
 * - 页面正文里的主要动作 → [SoftPillButton]（白底胶囊或纯灰字）；
 * - 玻璃容器内部 → `TextActionButton`（玻璃里不叠玻璃）。
 *
 * 图标来自全 App 唯一的 `AppIcons`；文字不另写 contentDescription，
 * 图标本身对读屏忽略，避免和文字念两遍。
 *
 * 图标是一枚裸描边图标（主文字色），不套底框、不按入口分色相。
 */
@Composable
fun FlatIconAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            // 图标 + 文字：大字号下按内容长高，不裁字；1.0 字号仍由 64dp 兜底。
            .heightIn(min = FlatActionHeight)
            // 竖排的点击区是一块 100dp 见方的格子，不再是细长的胶囊：圆角收到媒体块那一档
            // （14dp），按下的灰底看着像「这格被按下」，而不是一条药丸铺在三个入口下面。
            .clip(RoundedCornerShape(AppRadius.Media))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = onClick,
            )
            // 左右留一点缝：三格紧挨着，按下时灰块连成一片会看不出点的是哪一个。
            .padding(horizontal = AppSpacing.Sm, vertical = AppSpacing.Xs),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(FlatActionIconSize),
        )
        // 4dp 是图标与文字的「最小呼吸」那一档：文字行高本身还带一点上留白，
        // 实际看起来是 6~7dp，再拉开图标和文字就分成两件事了。
        Spacer(Modifier.height(AppSpacing.Xs))
        Text(
            text = text,
            // 竖排时文字退两档（12sp）：这一块的视觉主角是图标，文字是它的名字，
            // 名字（考试 / 成绩 / 空教室）只要读得出，不必和正文一样重。
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
        )
    }
}

/**
 * 入口的高度：64dp，和今日页页头同一档。
 *
 * 取这个数不是为了凑整数：图标 22 + 间距 4 + 一行 12sp 文字约 17dp 的内容，
 * 居中之后上下各留 10dp 左右。44dp（原来横排的高度）装不下竖排这组内容；
 * 再高就把「入口」撑成一块卡，和下面的课程卡抢同一层。
 */
private val FlatActionHeight = 64.dp

/**
 * 图标 22dp：比设置行的 21dp 大半档，和下面课程卡里的图标同一重量。
 *
 * 竖排时图标在上，但文字只有两三个字，图标再大就把一整格压成
 * 「一枚大图标 + 底下挤着一行小字」；22dp 配 12sp 时两者重量接近，读起来是一个整体。
 * 64dp 的高度里，图标 22 + 间距 4 + 文字 17 共 43dp，上下各留 10dp 左右。
 */
private val FlatActionIconSize = 22.dp

