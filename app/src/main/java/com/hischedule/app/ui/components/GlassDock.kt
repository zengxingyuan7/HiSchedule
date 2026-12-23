package com.hischedule.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.ui.DOCK_PILL_GAP
import com.hischedule.app.ui.DOCK_PILL_ICON_SIZE
import com.hischedule.app.ui.DOCK_PILL_LABEL_SIZE
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.GlassButtonFill
import com.hischedule.app.ui.theme.GlassEdge
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow

/**
 * 底部浮层的液态玻璃按钮：一颗胶囊，图标在上、文字在下（参考「全部删除」样式）。
 *
 * 课表管理的「新建 / 删除」、添加课程页的「添加上课时段」和课程详情里删时段的小胶囊
 * 共用这一颗——差别只在外层给的尺寸和内容颜色，材质是同一套。
 *
 * 材质与顶栏胶囊、行尾「编辑」同一套配方（vibrancy + 轻糊 + lens + 库自带高光/阴影，
 * 按压跟手位移与拉伸由 [InteractiveHighlight] 驱动）。采样源为空（理由见
 * [RoundIconButton]），所以表面要自己填一层半透明的页面底色：只靠高光描边的话，
 * 中间会是个空框，背后清晰的内容直接穿过去，看着像一块镂空的塑料。
 *
 * @param height 胶囊高度：底部浮层用默认的大颗，时段删除的小胶囊传 40dp。
 * @param iconSize / textSize / paddingH 小胶囊整体缩一号时单独给。
 * @param content 自定义内容，传了就不画默认的「图标 + 文字」。回调参数是算好的内容色
 *        （禁用时已压到 38%）。课表管理的「新建 ↔ 删除」用它做内容层交叉淡入：
 *        同一位上换成两颗胶囊各播显隐，会让两块玻璃和两层阴影叠在一起，
 *        看着像糊了一团；玻璃本身 alpha 恒为 1 就不会有这个重影。
 */
@Composable
fun GlassDock(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = InteractionInk,
    height: Dp = DockHeight,
    iconSize: Dp = DOCK_PILL_ICON_SIZE,
    textSize: TextUnit = DOCK_PILL_LABEL_SIZE,
    paddingH: Dp = DockPaddingH,
    content: (@Composable ColumnScope.(Color) -> Unit)? = null,
) {
    // 不可用时整体退成半透明，但仍留在原地。
    val tint = if (enabled) contentColor else contentColor.copy(alpha = 0.38f)
    // 空采样源：底栏与滚动内容同处一屏，采「自己所在的这一层」有自引用风险
    // （见 RoundIconButton 的注释），与顶栏胶囊同一个取舍。
    // 真采样：所在页面通过 [LocalGlassSamplingBackdrop] 下发了「不含这颗胶囊」的录制层时才采
    // （[ScrollPage] 把 bottomBar 包在滚动区那层外面，胶囊是它的兄弟节点）。没下发时空采样。
    val samplingBackdrop = LocalGlassSamplingBackdrop.current
    val backdrop = if (GlassSampling.ButtonsSampleBackdrop && samplingBackdrop != null) {
        samplingBackdrop
    } else {
        remember { emptyBackdrop() }
    }
    val samplingReal = GlassSampling.ButtonsSampleBackdrop && samplingBackdrop != null
    // 表面底色要自己给：采样源是空的，只靠库自带那圈白光高光的话，
    // 落在白卡上会与底色合而为一，整颗胶囊只剩一团看不见的轮廓。
    //
    // 2026-12-09：用户要求「底部按钮改成白底」，所以这一层从原来的中性灰
    // （0xFFEDEDEF）换成了白（见主题的 glassDock）。边界现在靠自绘阴影 + 高光那圈。
    // 不要退回 surfaceContainer：那个 token 的色相是偏蓝的冷灰，压 0.72 之后整颗胶囊发蓝，
    // 和顶栏那颗并排放着是两块颜色（用户明确指出过）。
    // 2026-12-10：顶栏玻璃按钮也补上了同一层（[GlassButtonFill]），三处只剩一个出处。
    val surface = glassButtonFill(samplingReal)
    // 表面色必须在**绘制阶段**读，不能直接闭包捕获这个常量。
    //
    // `drawBackdrop` 的 onDrawSurface 只在重绘时被调用，而重组本身不会让绘制节点失效
    // （库的 update() 只重挂 effect，不调 invalidateDraw）。闭包里塞一个常量的话，
    // 切深色时胶囊会停在旧的白底上，直到离开再进来重建节点才变色 —— 用户实测的
    // 「底部创建按钮没变色，要重新进入页面才行」就是这个。
    // 换成 State 后：颜色变 → 绘制期读到的是新值，快照系统自动把这一层标脏重绘；
    // 颜色没变则一次都不多画。
    val surfaceColor = rememberUpdatedState(surface)
    // 高光细边：深色白 14%，浅色透明（不画边）。
    val glassEdge = GlassEdge
    val pillShape = RoundedCornerShape(percent = 50)
    val animationScope = rememberCoroutineScope()
    val highlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }

    Column(
        modifier = modifier
            // 含「图标 + 文字」：大字号下按内容长高，不裁字；1.0 字号仍由 height 兜底。
            .heightIn(min = height)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(percent = 50) },
                effects = {
                    // 官方 demo 配方：vibrancy + blur(8dp) + lens(24dp, 24dp)。
                    // 空采样时这些效果没有内容可作用（只留库高光/阴影），那一支保持原样。
                    if (samplingReal) {
                        colorControls(
                            brightness = GlassSampling.SampleBrightness,
                            saturation = GlassSampling.SampleSaturation,
                        )
                    } else {
                        vibrancy()
                    }
                    blur(if (samplingReal) GlassSampling.SampleBlurDp.dp.toPx() else 2.dp.toPx())
                    // 折射随按压加深，色散只在按下去时开（与顶栏圆钮同一套手感）。
                    val press = highlight.pressProgress
                    val lensDp = (if (samplingReal) GlassSampling.SampleLensDp else 12f) *
                        (0.35f + 0.65f * press)
                    lens(
                        lensDp.dp.toPx(),
                        24.dp.toPx(),
                        chromaticAberration = press > 0.02f,
                    )
                },
                // 内缘阴影：静止一圈极淡的，按压加深（理由见 RoundIconButton）。
                innerShadow = {
                    InnerShadow(radius = 6.dp, alpha = 0.08f + 0.42f * highlight.pressProgress)
                },
                layerBlock = {
                    applyLiquidPress(
                        pressProgress = highlight.pressProgress,
                        dragOffset = highlight.offset,
                    )
                },
                onDrawSurface = { drawRect(surfaceColor.value) },
            )
            .then(
                if (glassEdge != Color.Transparent) Modifier.border(1.dp, glassEdge, pillShape)
                else Modifier,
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
            .padding(horizontal = paddingH, vertical = DockPaddingV),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (content != null) {
            content(tint)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
            Spacer(Modifier.height(DOCK_PILL_GAP))
            Text(
                text = text,
                fontSize = textSize,
                // 显式给紧行高：默认会继承正文的行高，内容被撑偏、图标跟着歪。
                lineHeight = (textSize.value + 2).sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

/** 底部玻璃胶囊的高度：竖排「图标 + 文字」需要比旧横排（52dp）更高一档。 */
private val DockHeight = 64.dp

/**
 * 底部浮层胶囊的宽度：「新建 / 删除」「添加时段」共用这一档窄胶囊。
 *
 * 2026-12-09 用户明确要求：底部按钮不要做成一根通栏横条，两三个字的文案都用这颗窄胶囊。
 * 四字文案（「添加时段」）在 24dp 内边距下还剩 92dp 可用，14sp 正好一行放得下。
 */
val DockPillWidth = 140.dp

// 图标 / 文字 / 间距的默认值统一在 DockMetrics 里（DOCK_PILL_*）：
// dock tab 与这颗胶囊必须一样大，否则同一屏上下两颗按钮的图标会差出一档。

/** 胶囊左右内边距：通栏时只是留白，收窄的「删除」靠它和居中一起把文字托在正中。 */
private val DockPaddingH = 24.dp

/** 胶囊上下最小内边距：小胶囊内容贴边时兜底留一口气。 */
private val DockPaddingV = 2.dp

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
