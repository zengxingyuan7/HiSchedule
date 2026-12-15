package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.theme.DockInk
import com.hischedule.app.ui.theme.GlassContainer
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

// ── 渐进模糊（本地改动，上游没有）──────────────────────────────────────────
//
// 上游的材质是「均匀糊」：`blur(8dp)` 对整块 56dp 的胶囊一个半径，13sp 的课表文字
// 在 3.5x 屏上会被 28px 的模糊半径彻底抹平 —— 观感就是毛玻璃（看不清字，只剩颜色）。
//
// 官方 demo 的 `ProgressiveBlurContent` 用的是另一套：先 `blur` 出一份副本，
// 再用一个 AGSL shader 按位置把**副本的 alpha** 淡掉。因为 backdrop 只是背景的一份拷贝、
// 原件仍在下面正常绘制，副本透明的地方露出来的就是**锐利的原文** —— 这才是「液态」的层次。
// 注意它不是「变半径模糊」：库里的 `BlurEffect` 只能整块一个半径，做不到按位置变。
//
// 我们照同一路子，但蒙版改成「按到边缘的距离」而不是官方的竖直渐变（那是给顶部工具栏用的）：
// 边缘保持全糊（有厚度），中心只留 35% 模糊（能看出有字，但读不清）。
// 表面色也得跟着「中间淡、边缘浓」，否则中心的锐利原文会被 0.4 白再洗一层，白忙。
//
// 回退：把 [DockProgressiveBlur] 改 false，回到上游那套均匀糊。
private const val DockProgressiveBlur = true

/** 模糊半径。比上游的 8dp 小：中心还要靠蒙版擦回来，边缘那圈太糊反而会露出橡胶感。 */
private const val DockBlurDp = 5f

/** 边缘带宽度：离边这么近的地方保持全糊，往中心逐渐让位给锐利原文。 */
private const val DockMaskBandDp = 16f

/** 中心残留的模糊量。0 = 中心完全锐利，1 = 和边缘一样糊。 */
private const val DockMaskCenterAlpha = 0.65f

/** 表面色在中心的 alpha（边缘仍用 containerColor 本身的 0.4）。 */
private const val DockSurfaceCenterAlpha = 0.18f

/** AGSL：按「到最近边的距离」给出 alpha，边缘 1、中心 centerAlpha。 */
private const val DockProgressiveShader = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float band;
uniform float centerAlpha;

half4 main(float2 coord) {
    float2 p = coord + offset;
    float2 edgeDist = min(p, size - p);
    float edge = 1.0 - smoothstep(0.0, band, min(edgeDist.x, edgeDist.y));
    float alpha = mix(centerAlpha, 1.0, edge);
    return content.eval(coord) * alpha;
}
"""

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    // 强调色取 app 的 dock 前景：浅色黑、深色白。容器底色同样走 app token，
    // 避免组件自己读系统设置与应用主题不一致。模糊/折射等材质参数保持原样。
    // 读 LocalDarkTheme 而不是 isSystemInDarkTheme()：本 App 的 LocalConfiguration 不随
    // 系统 uiMode 更新（Locale 被 createConfigurationContext 固定，见 MainActivity）。
    val isLightTheme = !LocalDarkTheme.current
    val accentColor = DockInk
    val containerColor = GlassContainer

    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember(selectedTabIndex) {
            mutableIntStateOf(selectedTabIndex())
        }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    currentIndex = index
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    onTabSelected(index)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, offset ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        if (DockProgressiveBlur) {
                            // 先糊一份副本，再用 shader 把副本中心的 alpha 压低 —— 露出下面锐利的原文。
                            blur(DockBlurDp.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                            val bandPx = DockMaskBandDp.dp.toPx()
                            runtimeShaderEffect(
                                key = "DockProgressiveMask",
                                shaderString = DockProgressiveShader,
                                uniformShaderName = "content",
                            ) {
                                setFloatUniform("size", size.width, size.height)
                                // 与 lens 同一套坐标约定：shader 的 coord 带上了 padding 偏移。
                                setFloatUniform("offset", -padding, -padding)
                                setFloatUniform("band", bandPx)
                                setFloatUniform("centerAlpha", DockMaskCenterAlpha)
                            }
                        } else {
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        }
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = {
                        if (DockProgressiveBlur) {
                            // 中心淡、边缘浓：中间那圈要能让锐利原文透出来。
                            drawRect(
                                brush = Brush.radialGradient(
                                    0f to containerColor.copy(alpha = DockSurfaceCenterAlpha),
                                    1f to containerColor,
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.maxDimension * 0.62f,
                                )
                            )
                        } else {
                            drawRect(containerColor)
                        }
                    }
                )
                .then(interactiveHighlight.modifier)
                // 高度改读 DOCK_HEIGHT，不再写死 64dp：课表页要靠这个常量把内容
                // 停在 dock 上沿，两处一旦不同步，拉到底时最后一节会差几 dp。
                // 内部 Row 与滑块比它矮 8dp，也就是上下各留 4dp 内边距。
                .height(DOCK_HEIGHT)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            },
            LocalLiquidBottomTabDropLayer provides true
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(
                                24f.dp.toPx() * progress,
                                24f.dp.toPx() * progress
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(DOCK_HEIGHT - 8.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 8f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(
                            if (isLightTheme) Color.Black.copy(0.1f)
                            else Color.White.copy(0.1f),
                            alpha = 1f - progress
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(DOCK_HEIGHT - 8.dp)
                .fillMaxWidth(1f / tabsCount)
        )
    }
}
