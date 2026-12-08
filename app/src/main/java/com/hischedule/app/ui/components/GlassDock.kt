package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.GlassDockFill
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * 底部浮层的液态玻璃按钮：一颗胶囊，图标在左、文字在右。
 *
 * 课表管理的「新建课表 / 删除」和添加课程页的「添加上课时段」共用这一颗——
 * 它们都是浮在列表之上、底下压着内容的动作，差别只在外层给的宽度和内容颜色：
 * 通栏（新建课表 / 添加上课时段）、收到中间（删除），墨色或 error。
 *
 * 材质与顶栏胶囊、行尾「编辑」同一套配方（vibrancy + 轻糊 + lens + 库自带高光/阴影，
 * 按压跟手位移与拉伸由 [InteractiveHighlight] 驱动）。采样源为空（理由见
 * [RoundIconButton]），所以表面要自己填一层半透明的页面底色：只靠高光描边的话，
 * 中间会是个空框，背后清晰的内容直接穿过去，看着像一块镂空的塑料。
 */
@Composable
fun GlassDock(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = InteractionInk,
) {
    // 不可用时整体退成半透明，但仍留在原地。
    val tint = if (enabled) contentColor else contentColor.copy(alpha = 0.38f)
    // 空采样源：底栏与滚动内容同处一屏，采「自己所在的这一层」有自引用风险
    // （见 RoundIconButton 的注释），与顶栏胶囊同一个取舍。
    val backdrop = remember { emptyBackdrop() }
    // 表面底色要自己给：采样源是空的，只靠库自带那圈白光高光的话，
    // 落在白卡上会与底色合而为一，整颗胶囊只剩一团看不见的轮廓。
    // 用中性灰（R=G=B）压到 0.72：比白卡暗一档、比页面灰也略暗一档，两种底下都看得见边界。
    //
    // 不要退回 surfaceContainer：那个 token 的色相是偏蓝的冷灰，0.72 之后整颗胶囊发蓝，
    // 和顶栏那颗不填色、只靠背景的中性玻璃并排放着是两块颜色（用户明确指出过）。
    val surface = GlassDockFill.copy(alpha = 0.72f)
    val animationScope = rememberCoroutineScope()
    val highlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }

    Row(
        modifier = modifier
            .height(DockHeight)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(percent = 50) },
                effects = {
                    vibrancy()
                    blur(2.dp.toPx())
                    lens(12.dp.toPx(), 24.dp.toPx())
                },
                layerBlock = {
                    applyLiquidPress(
                        pressProgress = highlight.pressProgress,
                        dragOffset = highlight.offset,
                    )
                },
                onDrawSurface = { drawRect(surface) },
            )
            .clickable(
                enabled = enabled,
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .then(highlight.modifier)
            .then(highlight.gestureModifier)
            // 内边距放在最后：它只影响里面的图标和文字，不影响胶囊本身和它的触控区。
            .padding(horizontal = DockPaddingH),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            // 显式给紧行高：默认会继承正文的 24sp 行高，胶囊被撑高、图标被顶偏。
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 底部玻璃胶囊的高度：与旧的通栏白卡（52dp）齐平，换材质不换体量。 */
private val DockHeight = 52.dp

/** 胶囊左右内边距：通栏时只是留白，收窄到 140dp 时靠它把文字托在正中。 */
private val DockPaddingH = 24.dp

/**
 * 底部浮层的外壳：左右缩进、压掉手势条、离底 18dp。
 *
 * 两个页面都要这一层（否则胶囊会贴着屏幕边缘、或是压在手势条上），
 * 收在这里免得两边各写一份 padding。
 */
@Composable
fun GlassDockSlot(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = SettingsStyle.ScreenPadding,
                end = SettingsStyle.ScreenPadding,
                bottom = DockSlotBottom,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 胶囊离屏幕底边的距离：与旧的底部白卡同一档，换材质不换位置。 */
private val DockSlotBottom = 18.dp
