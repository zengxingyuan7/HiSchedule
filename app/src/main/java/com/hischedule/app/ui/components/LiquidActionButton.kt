package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.ui.theme.InteractionInk
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * 顶栏动作胶囊：「保存 / 管理 / 完成」用的液态玻璃按钮。
 *
 * 与 [RoundIconButton] 完全同一套材质配方 ——
 * vibrancy + blur(2dp) + lens(12dp, 24dp) + 库默认高光/阴影 + 4dp 按压缩放 + 跟手位移/拉伸 + 跟手光斑，
 * 只把形状从 [androidx.compose.foundation.shape.CircleShape] 改成胶囊、内容从图标改成文字。
 * 这样二级页顶栏左边返回、右边动作是同一种材质，不会出现一边玻璃一边实色。
 *
 * 与圆钮一样用 emptyBackdrop：两者都在 glassBackdrop 的录制层内部，
 * 采样它会自引用导致 RenderThread native 崩溃；空采样只保留高光和阴影。
 *
 * 尺寸走 [PillStyle]，和底部按钮、对话框按钮同一高度；
 * 顶栏动作和课表右下角那颗「回到本周」悬浮胶囊都用它 —— 两者都是功能层控件，
 * 内容层按钮（对话框 / 面板里的操作）按 HIG 保持纯文字，不铺玻璃。
 *
 * @param contentAlignment 文字在胶囊里的位置。顶栏默认居中；贴屏幕边缘、右半截
 *        被裁掉的悬浮胶囊要传 CenterStart，否则文字会跟着胶囊中心跑出屏幕。
 * @param textStyle 默认 labelLarge；悬浮胶囊这种离手远的控件传 bodyLarge 更好读。
 * @param textPadding 文字内边距，默认 [PillStyle] 的 18dp。缩窄的悬浮胶囊要传小一点，
 *        否则四字文案加两侧留白会超出可见宽度，被屏幕边缘裁掉。
 */
@Composable
fun LiquidActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    surfaceColor: Color? = null,
    contentColor: Color = InteractionInk,
    contentAlignment: Alignment = Alignment.Center,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    textPadding: PaddingValues = PaddingValues(horizontal = PillStyle.PaddingH),
) {
    // 空采样源：理由见 RoundIconButton 的注释（自引用会 native 崩溃）。
    val backdrop = com.kyant.backdrop.backdrops.emptyBackdrop()
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val fill = surfaceColor
    Box(
        modifier = modifier
            .heightIn(min = PillStyle.Height)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(percent = 50) },
                effects = {
                    vibrancy()
                    blur(2f.dp.toPx())
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                layerBlock = {
                    // 与圆钮同一套反馈：按压缩放 + 跟手位移 + 按拖动方向拉伸。
                    applyLiquidPress(
                        pressProgress = interactiveHighlight.pressProgress,
                        dragOffset = interactiveHighlight.offset,
                    )
                },
                onDrawSurface = if (fill != null) {
                    { drawRect(fill) }
                } else {
                    null
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier),
        contentAlignment = contentAlignment,
    ) {
        Text(
            text = text,
            style = textStyle,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
            maxLines = 1,
            modifier = Modifier.padding(textPadding),
        )
    }
}
