package com.hischedule.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 页面里「一步到底」的主胶囊：黑底白字、略微浮起、可带一枚图标。
 *
 * 建新学期、确认开学日、添加上课时段都是同一个动作——把当前这一步落定，
 * 以前每处各写一遍 Surface + 圆角 + 颜色 + 高度，改一次要翻三个文件，
 * 而且高度一度出现 40 / 50 / 52 三种。现在统一收在这里：
 * 高度走 [PillStyle.Height]（和顶栏动作、对话框按钮同档），
 * 颜色走 [InteractionInk]，不可点时压成浅灰并锁死点击。
 *
 * @param icon 文字前的图标，传 null 就是纯文字胶囊。
 * @param elevation 浮起高度。压在内容上的底部按钮用默认 10dp；
 *   跟随表单滚动、下面还有空白时传 0，避免投影把表单切出一道边。
 */
@Composable
fun BottomPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    elevation: Dp = 10.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = rememberGlassHaptics()
    LaunchedEffect(pressed) {
        if (pressed) haptics.press()
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        color = if (enabled) InteractionInk else TextSecondary.copy(alpha = 0.22f),
        contentColor = OnInteractionInk,
        shadowElevation = if (enabled) elevation else 0.dp,
        interactionSource = interactionSource,
        modifier = modifier.height(PillStyle.Height),
    ) {
        Row(
            // 带图标时左边留 24、右边 26：图标本身的视觉重心比文字轻，
            // 左边少给一点，整颗胶囊的字才落在视觉中心。
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    start = if (icon != null) 24.dp else 32.dp,
                    end = if (icon != null) 26.dp else 32.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
            )
        }
    }
}
