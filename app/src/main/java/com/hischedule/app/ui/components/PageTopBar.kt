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
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 全屏二级页的顶栏：左返回、居中标题、右侧文字动作（如「保存」「管理」）。
 *
 * 标题用独立的 Box 居中，不靠 weight 挤出来——右侧动作宽度随文字变化，
 * 用 weight 会让标题偏左；也不能给动作固定宽度，「保存」两个字放不下会竖排折行。
 *
 * 返回键与右侧动作共用同一套液态玻璃材质：左边是 [RoundBackButton] 圆钮，
 * 右边「保存 / 管理 / 完成」是 [LiquidActionButton] 胶囊，配方逐项相同，
 * 同一行不会出现一边玻璃一边实色。顶栏属于导航层，符合 HIG 对玻璃层级的划分。
 * [actionPrimary] 需要「黑块压场」时给胶囊加深色表面，默认走透明玻璃。
 * 顶栏下方不再画分割线：页面底色本身已经把顶栏和内容分开了，
 * 多一条贯穿全宽的线反而把层级压死。
 *
 * 二级页别再自己写 `Column { PageTopBar(...); LazyColumn(...) }`：
 * 用 [ScrollPage] 把顶栏和内容装在一起，内容才会在上拖时滑进状态栏、
 * 由顶部模糊带糊开；否则内容被顶栏挡在下面，永远得不到那层透视。
 *
 * @param actionPrimary 右侧动作是否为主操作：true 用黑胶囊，false（默认）用白胶囊。
 *        目前各页都用默认值——顶栏里一块纯黑太重，压得整页都往下沉。
 * @param actionIcon 右侧圆形图标按钮（与返回圆钮同一族），传了就优先于 [actionText]。
 * @param backText 左侧返回键改成文字胶囊（如多选模式下的「取消」）。传了就顶替返回圆钮，
 *        材质仍是同一套液态玻璃，只把形状从圆改成胶囊、内容从箭头改成文字。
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
    backText: String? = null,
) {
    Box(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            // 返回键：白色圆钮 + 黑色尖括号。具体样式收在 [RoundBackButton]，
            // 导入页那种自定义顶栏用的是同一颗，两处不会再长得不一样。
            if (backText != null) {
                // 多选模式下的「取消」：同一颗玻璃，形状换成胶囊。
                // 传了它就顶替返回圆钮——这时返回的不再是「上一页」，而是「退出选择」。
                LiquidActionButton(
                    text = backText,
                    onClick = onBack,
                    contentColor = InteractionInk,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 16.dp),
                )
            } else {
                RoundBackButton(
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 16.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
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
                // 与左上角返回圆钮同一套液态玻璃配方，只是形状是胶囊、内容是文字。
                // 高度仍走 PillStyle.Height，和底部按钮、对话框按钮同高。
                LiquidActionButton(
                    text = actionText,
                    enabled = actionEnabled,
                    // 需要「黑块压场」时填深色表面；默认不填，保留玻璃的透明感。
                    surfaceColor = if (actionPrimary) InteractionInk else null,
                    contentColor = when {
                        !actionEnabled -> TextSecondary
                        actionPrimary -> OnInteractionInk
                        else -> InteractionInk
                    },
                    onClick = onAction,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp),
                )
            }
        }
    }
}
