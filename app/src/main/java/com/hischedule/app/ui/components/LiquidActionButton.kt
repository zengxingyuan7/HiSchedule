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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.GlassButtonFill
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow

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
 * @param surfaceColor 胶囊表面底色，默认走 [glassButtonFill]（有采样薄白 / 无采样厚白）——与底部贴底胶囊、
 *        顶栏圆钮同一层白玻璃，同屏时不会一颗白一颗透明。传 `null` 得到「只靠背景」
 *        的纯折射玻璃（目前没有调用点这么做）；主操作要黑块压场时传 [InteractionInk]。
 * @param shape 按钮形状，默认正圆胶囊。整页主按钮（如登录卡）想要更饱满的圆角矩形时传
 *        卡片圆角一档的 RoundedCornerShape；尺寸仍需调用方用 modifier 自己给。
 * @param contentAlignment 文字在胶囊里的位置。顶栏默认居中；贴屏幕边缘、右半截
 *        被裁掉的悬浮胶囊要传 CenterStart，否则文字会跟着胶囊中心跑出屏幕。
 * @param textStyle 默认 labelLarge；悬浮胶囊这种离手远的控件传 bodyLarge 更好读。
 * @param textPadding 文字内边距，默认 [PillStyle] 的 18dp。缩窄的悬浮胶囊要传小一点，
 *        否则四字文案加两侧留白会超出可见宽度，被屏幕边缘裁掉。
 * @param content 自定义内容，传了就不画默认的 [text]。回调参数是算好的内容色
 *        （禁用时已压到 50%），调用方不用再自己判断 enabled。
 *        **切换态请走这里，不要在调用处用 AnimatedVisibility 换两颗胶囊**：玻璃带自绘阴影，
 *        对整颗胶囊做透明度动画会建离屏层，首帧阴影按矩形画成方角、之后才弹回圆角
 *        （「回到本周」胶囊和底部 dock 都踩过这个坑）。内容层的交叉淡入只作用于
 *        图标和文字，玻璃本身 alpha 恒为 1，不会触发这个问题。
 */
@Composable
fun LiquidActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    surfaceColor: Color? = Color.Unspecified,
    contentColor: Color = InteractionInk,
    shape: Shape = RoundedCornerShape(percent = 50),
    contentAlignment: Alignment = Alignment.Center,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    textPadding: PaddingValues = PaddingValues(horizontal = PillStyle.PaddingH),
    content: (@Composable (Color) -> Unit)? = null,
) {
    // 真采样：上层（ScrollPage / WeekScreen）把滚动区那层 LayerBackdrop 下发时就采它，
    // 顶栏胶囊是那层的兄弟节点，不会自引用；没下发时空采样（= 改动前的行为）。
    val emptyBackdrop = remember { com.kyant.backdrop.backdrops.emptyBackdrop() }
    val samplingBackdrop = LocalGlassSamplingBackdrop.current
    val backdrop = if (GlassSampling.ButtonsSampleBackdrop && samplingBackdrop != null) {
        samplingBackdrop
    } else {
        emptyBackdrop
    }
    val samplingReal = backdrop !== emptyBackdrop
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val fill = when (surfaceColor) {
        Color.Unspecified -> glassButtonFill(samplingReal)
        else -> surfaceColor
    }
    // 填充色同样要在绘制期读（理由见 GlassDock）：绘制节点不会因为重组而失效，
    // 闭包里捕获常量的话，切深色后这颗胶囊会停在旧色（顶栏「管理」这类主操作是
    // InteractionInk 填充，黑白正好对调，停在旧色会直接看不清字）。
    val fillColor = rememberUpdatedState(fill)
    Box(
        modifier = modifier
            .heightIn(min = PillStyle.Height)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    // 官方 demo 配方：vibrancy + blur(8dp) + lens(24dp, 24dp)。
                    // 空采样时这些效果没有内容可作用，只留库高光/阴影，所以那一支保持原样。
                    if (samplingReal) {
                        colorControls(
                            brightness = GlassSampling.SampleBrightness,
                            saturation = GlassSampling.SampleSaturation,
                        )
                    } else {
                        vibrancy()
                    }
                    blur(if (samplingReal) GlassSampling.SampleBlurDp.dp.toPx() else 2f.dp.toPx())
                    // 折射随按压加深：静止留一点（玻璃本身有厚度），按下去才明显；
                    // 色散（chromaticAberration）只在按下去时开，静止一点色边都不露。
                    val press = interactiveHighlight.pressProgress
                    val lensDp = (if (samplingReal) GlassSampling.SampleLensDp else 12f) *
                        (0.35f + 0.65f * press)
                    lens(
                        lensDp.dp.toPx(),
                        24f.dp.toPx(),
                        chromaticAberration = press > 0.02f,
                    )
                },
                // 内缘阴影：静止给一圈极淡的，按压加深。
                // 官方的水滴是纯按压驱动的（静止一点内缘都没有），但那是给「选中的那一格」用的；
                // 我们的按钮静止完全没有内缘时，边缘会「贴」在背景上，看着不像一块有厚度的玻璃。
                innerShadow = {
                    InnerShadow(radius = 6.dp, alpha = 0.08f + 0.42f * interactiveHighlight.pressProgress)
                },
                layerBlock = {
                    // 与圆钮同一套反馈：按压缩放 + 跟手位移 + 按拖动方向拉伸。
                    applyLiquidPress(
                        pressProgress = interactiveHighlight.pressProgress,
                        dragOffset = interactiveHighlight.offset,
                    )
                },
                onDrawSurface = if (fill != null) {
                    { fillColor.value?.let { drawRect(it) } }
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
        val resolved = if (enabled) contentColor else contentColor.copy(alpha = 0.5f)
        if (content != null) {
            content(resolved)
        } else {
            Text(
                text = text,
                style = textStyle,
                color = resolved,
                maxLines = 1,
                modifier = Modifier.padding(textPadding),
            )
        }
    }
}
