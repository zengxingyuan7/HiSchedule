package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 全屏二级页的顶栏：左返回、居中标题、右侧文字动作（如「保存」「管理」）。
 *
 * 标题用独立的 Box 居中，不靠 weight 挤出来——右侧动作宽度随文字变化，
 * 用 weight 会让标题偏左；也不能给动作固定宽度，「保存」两个字放不下会竖排折行。
 *
 * 返回键是一颗白色圆钮（浅灰底上一枚白圆 + 黑色尖括号），右侧动作也是同一族的胶囊：
 * 默认白底黑字（管理 / 完成 / 保存都走这一档），只有确实需要「黑块压场」时才传
 * [actionPrimary]，左右两端各一枚圆润块面，中间标题自然居中。顶栏下方不再画分割线：
 * 页面底色本身已经把顶栏和内容分开了，多一条贯穿全宽的线反而把层级压死。
 *
 * @param actionPrimary 右侧动作是否为主操作：true 用黑胶囊，false（默认）用白胶囊。
 *        目前各页都用默认值——顶栏里一块纯黑太重，压得整页都往下沉。
 * @param actionIcon 右侧圆形图标按钮（与返回圆钮同一族），传了就优先于 [actionText]。
 */
@Composable
fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    actionText: String? = null,
    actionEnabled: Boolean = true,
    actionPrimary: Boolean = false,
    onAction: () -> Unit = {},
    actionIcon: ImageVector? = null,
    actionIconDescription: String = "",
    onActionIcon: () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            // 返回键：白色圆钮 + 黑色尖括号。具体样式收在 [RoundBackButton]，
            // 导入页那种自定义顶栏用的是同一颗，两处不会再长得不一样。
            RoundBackButton(
                onBack = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
            if (actionIcon != null) {
                // 图标动作和左上角返回同一颗白圆钮：一排按钮不分大小，标题仍按整行居中。
                RoundIconButton(
                    onClick = onActionIcon,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp),
                ) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = actionIconDescription,
                        modifier = Modifier.size(RoundButtonIconSize),
                    )
                }
            } else if (actionText != null) {
                // 右侧动作直接复用 [PillButton]：和底部「创建新学期」、对话框按钮同一颗胶囊，
                // 高度都走 PillStyle.Height，界面上不会出现两种高矮的主按钮。
                PillButton(
                    text = actionText,
                    container = when {
                        actionPrimary && actionEnabled -> InteractionInk
                        actionPrimary -> InteractionPale
                        else -> Color.White
                    },
                    content = when {
                        !actionEnabled -> TextSecondary
                        actionPrimary -> Color.White
                        else -> InteractionInk
                    },
                    border = null,
                    onClick = onAction,
                    enabled = actionEnabled,
                    // 白胶囊靠一点投影从浅灰底上浮起来，黑胶囊本身就是实心块，不需要。
                    shadowElevation = if (actionPrimary) 0.dp else 2.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp),
                )
            }
        }
    }
}
