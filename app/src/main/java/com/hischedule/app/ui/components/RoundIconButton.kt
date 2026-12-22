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
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow

/** 圆钮直径：与左上角返回圆钮同尺寸，顶栏一排按钮不分大小。44dp 对齐 HIG 控件默认
 * 尺寸（accessibility.md › Mobility，R3，2026-12-23）——顶栏高 56dp 装得下。 */
val RoundButtonSize: Dp = 44.dp

/** 圆钮里图标的默认边长：44dp 的圆配 22dp 的符号（直径一半），四周留白才均匀。 */
val RoundButtonIconSize: Dp = 22.dp

/**
 * 液态玻璃圆形图标按钮，配方来自仓库 demo 的 LiquidButton：
 * vibrancy() + blur(2dp) + lens(12dp, 24dp)，库自带高光/阴影，
 * 按压时按 4dp/直径 放大，并跟手位移 + 按拖动方向拉伸，InteractiveHighlight 画跟手加性白光斑。
 * 相对 demo 只改两点：形状 Capsule → Circle、高度固定 48dp → 传入 size，其余逐行一致。
 *
 * backdrop 由 [LocalGlassSamplingBackdrop] 提供：**只有上层明确下发时**才真采样，
 * 且下发的必须是「不包含这颗圆钮」的录制层（ScrollPage / WeekScreen 的滚动区），
 * 否则就是自引用 native 崩溃。没下发时退化为空采样（只有高光和阴影），不会崩。
 * 开关在 [GlassSampling]，关掉即回到空采样。
 *
 * 按下不出现 Material 涟漪：indication = null，反馈交给 InteractiveHighlight。
 *
 * @param enabled false 时图标压成次级灰（[TextSecondary]），点击与按压反馈全部关闭。
 */
@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = RoundButtonSize,
    tint: Color = InteractionInk,
    enabled: Boolean = true,
    /**
     * 圆钮表面底色。
     *
     * 不传（[Color.Unspecified]）= 走 [glassButtonFill]：有真采样时是官方那档薄白 0.4，
     * 没有采样时退回 0.72 的厚白。传 `null` = 完全不填色（只要高光/阴影）。
     * 传具体颜色 = 调用方自定（如主操作的 Ink 底），此时不参与采样档位切换。
     */
    surfaceColor: Color? = Color.Unspecified,
    // 允许调用方共享这个实例：顶部灰幕要在圆钮底下挖洞，洞得跟着按钮的按压/拖动一起偏，
    // 否则拖动时玻璃移开、洞的边缘就露成一道比周围亮的月牙。
    highlight: InteractiveHighlight? = null,
    content: @Composable () -> Unit,
) {
    // 真采样背景：只有上层（ScrollPage / WeekScreen）明确下发了「不含本按钮」的采样源才用。
    // 那两层把滚动区录成 LayerBackdrop，顶栏是它的兄弟节点，所以采自己不会形成自引用——
    // 顶部模糊带一直是这么采的。没有下发时退回空采样（= 本次改动之前的行为）。
    val emptyBackdrop = remember { com.kyant.backdrop.backdrops.emptyBackdrop() }
    val samplingBackdrop = LocalGlassSamplingBackdrop.current
    val backdrop = if (GlassSampling.ButtonsSampleBackdrop && samplingBackdrop != null) {
        samplingBackdrop
    } else {
        emptyBackdrop
    }
    val samplingReal = backdrop !== emptyBackdrop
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
    val fill = when (surfaceColor) {
        Color.Unspecified -> glassButtonFill(samplingReal)
        else -> surfaceColor
    }
    val fillColor = rememberUpdatedState(fill)
    Box(
        modifier = modifier
            .size(buttonSize)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    // 官方 demo（LiquidBottomTabs）的配方：vibrancy + blur(8dp) + lens(24dp, 24dp)。
                    // 空采样时 blur/lens/vibrancy 本来就是空转的（没有内容可作用），
                    // 只留下库自带的高光与阴影，所以那一支保持原样即可。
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
                enabled = enabled,
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (enabled) interactiveHighlight.modifier else Modifier)
            .then(if (enabled) interactiveHighlight.gestureModifier else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val resolvedTint = if (enabled) tint else TextSecondary
        CompositionLocalProvider(LocalContentColor provides resolvedTint) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}
