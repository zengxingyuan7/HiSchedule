package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.theme.InteractionInk

/**
 * 玻璃面板 / 玻璃弹窗里的操作按钮：只有 vibrant 文字标签，不再叠一层玻璃材质。
 *
 * 苹果 WWDC25 Group Lab 明确要求避免 glass on glass；系统遇到嵌套玻璃会自动转成
 * vibrant fill 与标签来表现控件形状。我们这里照这个方向做：面板本身保留 regular
 * 玻璃（实度、模糊、vibrancy 都在），里面的「取消 / 确定」退成纯文字——用字重和
 * 颜色区分主次，用按下透明度给出反馈，不再铺第二层材质。
 *
 * 只用于**玻璃容器内部**。顶栏、dock 这些功能层仍用 [LiquidActionButton] /
 * RoundIconButton，那里玻璃是主角的本身，不属于嵌套控件。
 *
 * @param emphasized 主操作用 SemiBold，次操作用 Medium；不靠底色也能分出主次。
 * @param contentColor 正常态文字色。销毁性动作传 error，禁用态由本组件统一降透明度。
 */
@Composable
fun TextActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = InteractionInk,
    emphasized: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 按下反馈走补间而不是硬切：原来直接切到 0.6，摸起来是「闪一下」，
    // 不像按下去。110ms 与胶囊按钮的按压同一档（AppMotion.Press）。
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.6f else 1f,
        animationSpec = tween(AppMotion.Press),
        label = "textActionPress",
    )

    Box(
        modifier = modifier
            .heightIn(min = TextActionButtonHeight)
            .graphicsLayer { alpha = pressAlpha }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            // 纯文字按钮没有胶囊底色托着，14sp 会显得偏小；用弹窗那一档 17sp
            // （和标题同字号、靠字重区分），见 [DialogType]。
            style = DialogType.Action,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/** 与原来的胶囊按钮同高：换成文字后触控面积不缩水。 */
val TextActionButtonHeight = 52.dp
