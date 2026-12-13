package com.hischedule.app.ui.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

/**
 * 页面正文里的扁平图标入口：一枚线稿图标 + 一行文字，没有底色、没有胶囊壳。
 * 整格可点，按下铺一层浅灰，和全 App 的可点行走同一套 [pressHighlight] 反馈。
 *
 * 什么时候用：从这一页跳去另一页的功能入口，要融进页面的阅读流里
 * （今日页「课程上方」的「考试 / 成绩」就是这一档）；不是浮在内容之上的控件。
 *
 * 什么时候别用：
 * - 功能层（顶栏 / dock / 浮在滚动内容上）→ `LiquidActionButton` / `RoundIconButton`，
 *   那里底下有真实内容可以折射，玻璃才成立；
 * - 页面正文里的主要动作 → [SoftPillButton]（白底胶囊或纯灰字）；
 * - 玻璃容器内部 → `TextActionButton`（玻璃里不叠玻璃）。
 *
 * 图标来自全 App 唯一的 `AppIcons`；文字不另写 contentDescription，
 * 图标本身对读屏忽略，避免和文字念两遍。
 */
@Composable
fun FlatIconAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(FlatActionHeight)
            .clip(AppRadius.Capsule)
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(FlatActionIconSize),
        )
        Spacer(Modifier.width(AppSpacing.Sm))
        Text(
            text = text,
            fontSize = AppType.Body,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
        )
    }
}

/** 入口的触摸目标：44dp，和设置行同档，手指点着不吃力。 */
private val FlatActionHeight = 44.dp

/** 图标 21dp，与设置行的图标一档，和正文文字读起来是一组。 */
private val FlatActionIconSize = 21.dp
