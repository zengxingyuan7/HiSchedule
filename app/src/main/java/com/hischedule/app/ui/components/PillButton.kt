package com.hischedule.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics

/**
 * 胶囊按钮的统一尺寸。
 *
 * 顶栏动作、页面底部的主按钮、对话框里的一对按钮全部取这一档：同一个高度、
 * 同一圈正圆角，界面上任何两颗胶囊摆在一起都是一样高的。
 */
object PillStyle {
    /** 胶囊净高度：labelLarge 一行 20dp + 上下各 10dp，也是 M3 按钮的标准高度。 */
    val Height = 40.dp

    /** 纯文字胶囊的左右留白。带图标的按钮在自己的 Row 里单独给宽一点。 */
    val PaddingH = 18.dp
}

/**
 * 胶囊按钮：全 app 通用的按压入口。
 *
 * 选中/强调态黑底白字（container = InteractionInk），
 * 次要态白底描边（border = BorderStroke(1.dp, Divider)），
 * 危险态浅红底红字——只传颜色组合就能变出这三种样子，不再各写一套 Button。
 *
 * 高度固定走 [PillStyle]，不要在调用处再写 padding；否则同一屏里会出现
 * 36 / 40 / 50 三种高度的胶囊。
 *
 * 按下时一档极轻的触感：指尖碰到按钮的瞬间就有反馈，不用等松手。
 *
 * @param enabled 禁用态：Surface 自己会把内容和底色压暗，调用处只需传正常颜色。
 * @param minHeight 最小高度，默认走 [PillStyle.Height]。需要更厚的胶囊时传更大值，
 *   内部 Box 撑高后文字仍居中，不要在外层再套 height（那会只加高底色、文字顶着上沿）。
 * @param shadowElevation 白胶囊靠一点投影从浅灰底上浮起来时用；黑胶囊保持 0。
 */
@Composable
fun PillButton(
    text: String,
    container: Color,
    content: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = PillStyle.Height,
    shadowElevation: Dp = 0.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val glassHaptics = rememberGlassHaptics()
    LaunchedEffect(pressed) {
        if (pressed) glassHaptics.press()
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        color = container,
        contentColor = content,
        border = border,
        shadowElevation = shadowElevation,
        interactionSource = interactionSource,
        modifier = modifier,
    ) {
        // heightIn 而不是 height：系统字号调大时行高会变，胶囊跟着长高，文字不会被切。
        Box(
            modifier = Modifier
                .heightIn(min = minHeight)
                .padding(horizontal = PillStyle.PaddingH, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
