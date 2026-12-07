package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionInk

/** 圆钮直径：与左上角返回圆钮同尺寸，顶栏一排按钮不分大小。 */
val RoundButtonSize: Dp = 40.dp

/** 圆钮里图标的默认边长：40dp 的圆配 20dp 的符号，四周留白才均匀。 */
val RoundButtonIconSize: Dp = 20.dp

/**
 * 白底圆形图标按钮：圆 + 2dp 轻投影，按下**不出现**灰色涟漪。
 *
 * 全 App 的「圆形图标按钮」都走这一处定义（左上角返回用它、课表页的分享与更多也用它），
 * 免得同一个圆在不同页面各写一遍 size / 阴影 / 底色，改一处就全站生效。
 *
 * 为什么不用 `Surface(onClick)`：那个重载固定带 Material 涟漪，按下去整个圆会蒙一层灰，
 * 在白底圆上特别显脏。这里改成「静态 Surface + indication = null 的 clickable」，
 * 外观完全不受按压影响，点击照样生效。
 *
 * @param onClick 点击回调。
 * @param size 圆直径，默认 [RoundButtonSize]。
 * @param tint 符号颜色，默认 [InteractionInk]；无障碍描述写在 [content] 的 Icon 上。
 * @param content 圆内内容，通常是 [androidx.compose.material3.Icon]。
 */
@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = RoundButtonSize,
    tint: Color = InteractionInk,
    content: @Composable () -> Unit,
) {
    // 涟漪关掉后仍要显式给一个 interactionSource：clickable 必须拿到「不做反馈」的 indication，
    // 否则会退回 LocalIndication（又是那层灰）。
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = Color.White,
        shadowElevation = 2.dp,
        contentColor = tint,
        // 不要在这里加 clip(CircleShape)：clip 会把 Surface 画在圆外的 2dp 投影一起裁掉，
        // 白圆在纯白页面上就彻底没了轮廓。涟漪已关掉，本来也没有需要裁的按压层。
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
