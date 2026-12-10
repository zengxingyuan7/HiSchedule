package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.GlassButtonFill
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/** 圆钮直径：与左上角返回圆钮同尺寸，顶栏一排按钮不分大小。 */
val RoundButtonSize: Dp = 40.dp

/** 圆钮里图标的默认边长：40dp 的圆配 20dp 的符号，四周留白才均匀。 */
val RoundButtonIconSize: Dp = 20.dp

/**
 * 液态玻璃圆形图标按钮，配方来自仓库 demo 的 LiquidButton：
 * vibrancy() + blur(2dp) + lens(12dp, 24dp)，库自带高光/阴影，
 * 按压时按 4dp/直径 放大，并跟手位移 + 按拖动方向拉伸，InteractiveHighlight 画跟手加性白光斑。
 * 相对 demo 只改两点：形状 Capsule → Circle、高度固定 48dp → 传入 size，其余逐行一致。
 *
 * backdrop 由 [LocalGlassBackdrop] 提供，调用方不用传参；脱离 AppRoot 单独预览时
 * 退化为 emptyBackdrop，玻璃只剩高光和阴影，不会崩。
 *
 * 按下不出现 Material 涟漪：indication = null，反馈交给 InteractiveHighlight。
 */
@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = RoundButtonSize,
    tint: Color = InteractionInk,
    /** 圆钮表面底色，默认 [GlassButtonFill]：与顶栏动作胶囊、底部贴底胶囊同一层白玻璃。 */
    surfaceColor: Color? = GlassButtonFill,
    // 允许调用方共享这个实例：顶部灰幕要在圆钮底下挖洞，洞得跟着按钮的按压/拖动一起偏，
    // 否则拖动时玻璃移开、洞的边缘就露成一道比周围亮的月牙。
    highlight: InteractiveHighlight? = null,
    content: @Composable () -> Unit,
) {
    // 圆钮位于 glassBackdrop 的录制层内部，采样它会形成自引用（绘制时录图层、图层里又有圆钮），
    // RenderThread 会 native 崩溃、应用被踢回桌面。这里用空 backdrop：保留仓库的 vibrancy /
    // blur / lens / 高光配方与按压缩放，但不采样内容——浅色页面底下本来也折射不出东西。
    val backdrop = com.kyant.backdrop.backdrops.emptyBackdrop()
    val animationScope = rememberCoroutineScope()
    // 调用方没传时自己建一个；传了就用它的（同一个实例同时驱动形变和外部挖洞）。
    // 两条分支各建一个对象，避免在组合里写条件 remember。
    val ownHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val interactiveHighlight = highlight ?: ownHighlight
    // 表面底色与 [GlassDock] 同一处定义、同一套绘制期读取：这只圆钮以前不填色，
    // 只靠 vibrancy 和库自带高光，压在页面底色上几乎是透明的，和底部白胶囊同屏
    // 就是两种颜色。闭包捕获常量会让它在切深色后停在旧色（同 GlassDock 的旧问题）。
    val fill = surfaceColor
    val fillColor = rememberUpdatedState(fill)
    Box(
        modifier = modifier
            .size(buttonSize)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(2f.dp.toPx())
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                layerBlock = {
                    // 仓库 LiquidButton 的完整按压反馈：按压放大 + 跟手位移 + 方向性拉伸。
                    // 只用均匀放大时，按住往旁边拖按钮是死的，少了那点「被捏住」的手感。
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
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}
