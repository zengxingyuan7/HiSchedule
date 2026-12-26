package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import com.hischedule.app.ui.design.AppHaptics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.hischedule.app.ui.dockHeight
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.DockInk
import com.hischedule.app.ui.theme.GlassContainer
import com.hischedule.app.ui.theme.GlassEdge
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 液态玻璃 tab 栏。
 *
 * [vertical] = false：横排贴底（竖屏，原样）。
 * [vertical] = true：竖排（横屏时立在左侧，避让摄像头）。材质 / 折射 / 水滴采样 / 拖拽逻辑
 * 与横排完全共用同一套参数，只是布局轴从 x 换成 y、tab 内容竖向排列。
 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    content: @Composable LiquidTabScope.() -> Unit
) {
    // 强调色取 app 的 dock 前景：浅色黑、深色白。容器底色同样走 app token，
    // 避免组件自己读系统设置与应用主题不一致。模糊/折射等材质参数保持原样。
    // 读 LocalDarkTheme 而不是 isSystemInDarkTheme()：本 App 的 LocalConfiguration 不随
    // 系统 uiMode 更新（Locale 被 createConfigurationContext 固定，见 MainActivity）。
    val isLightTheme = !LocalDarkTheme.current
    val accentColor = DockInk
    val containerColor = GlassContainer

    val tabsBackdrop = rememberLayerBackdrop()
    // 竖排水滴的底衬：页面录制层（backdrop）在没有内容的区域是透明的，水滴的玻璃又只有
    // 0.4 的底色，胶囊底层的灰色内容会透上来，和水滴里放大后的强调色内容叠成重影。
    // 先铺一层不透明的页面底色再叠页面内容与水滴采样层，水滴就盖住底下的内容了；
    // 横排保持原样（仍直接采样页面 + 水滴采样层）。
    val pageBackground = AppBackground
    val opaqueBase = rememberCanvasBackdrop(
        onDraw = remember(pageBackground) {
            { drawRect(pageBackground) }
        },
    )
    // dock 高度固定 56dp：字号放大时 tab 文案自己变大，但不把整条胶囊一起撑高。
    // 竖排时它就是胶囊的宽度（横截面尺寸与横排的厚度一致）。
    val dockHeight = dockHeight()

    BoxWithConstraints(
        modifier,
        // 横排时胶囊高度 == 容器高度，CenterStart 与 TopCenter 等价（保持原样）；
        // 竖排时滑块只有 1/3 高，必须顶对齐，否则会被垂直居中后再叠加 translationY，
        // 水滴就落到胶囊下方一格。横向仍居中：水滴采样层比胶囊窄 8dp，左对齐会偏 4dp
        // 导致采样内容与胶囊内容错位（重影）。
        contentAlignment = if (vertical) Alignment.TopCenter else Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabSize = with(density) {
            val span = if (vertical) constraints.maxHeight else constraints.maxWidth
            (span.toFloat() - 8f.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, vertical, constraints.maxWidth, constraints.maxHeight) {
            derivedStateOf {
                val span = if (vertical) constraints.maxHeight else constraints.maxWidth
                val fraction = (offsetAnimation.value / span).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val haptic = LocalHapticFeedback.current
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember(selectedTabIndex) {
            mutableIntStateOf(selectedTabIndex())
        }
        // 拖动水滴跨过 tab 中线时记一次轻触感；按落到的 tab 去重，同一 tab 内不重复震。
        // 不带 key：dampedDragAnimation 只随 (animationScope, vertical) 重建，
        // 这份 State 必须在整个组件生命周期内保持同一个对象供它的 onDrag 闭包读写。
        var lastHapticIndex by remember {
            mutableIntStateOf(selectedTabIndex())
        }
        val dampedDragAnimation = remember(animationScope, vertical) {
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
                    val delta = if (vertical) {
                        dragAmount.y
                    } else {
                        dragAmount.x * if (isLtr) 1f else -1f
                    }
                    val nextValue = (targetValue + delta / tabSize)
                        .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    updateValue(nextValue)
                    // 拖动水滴落到新 tab 就震一下；程序化切页不走 onDrag，不会误震。
                    val hoveredIndex = nextValue.fastRoundToInt()
                    if (hoveredIndex != lastHapticIndex) {
                        lastHapticIndex = hoveredIndex
                        AppHaptics.selection(haptic)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + delta)
                    }
                }
            )
        }
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    currentIndex = index
                    // 快捷方式 / 登录等程序化切页后同步基线，下次拖动不会多震一次。
                    lastHapticIndex = index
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

        val interactiveHighlight = remember(animationScope, vertical) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    if (vertical) {
                        Offset(
                            size.width / 2f,
                            (dampedDragAnimation.value + 0.5f) * tabSize + panelOffset
                        )
                    } else {
                        Offset(
                            if (isLtr) (dampedDragAnimation.value + 0.5f) * tabSize + panelOffset
                            else size.width - (dampedDragAnimation.value + 0.5f) * tabSize + panelOffset,
                            size.height / 2f
                        )
                    }
                }
            )
        }

        // 高光细边：深色白 14%，浅色透明（不画边）。与面板 / 胶囊同一视觉语言。
        val glassEdge = GlassEdge
        if (vertical) {
            Column(
                Modifier
                    .graphicsLayer {
                        translationY = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        },
                        layerBlock = {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16f.dp.toPx() / size.height, progress)
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(
                        if (glassEdge != Color.Transparent) Modifier.border(1.dp, glassEdge, Capsule())
                        else Modifier,
                    )
                    .then(interactiveHighlight.modifier)
                    .width(dockHeight)
                    .fillMaxHeight()
                    .padding(4f.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val scope = LiquidTabScope { it.fillMaxWidth().weight(1f) }
                scope.content()
            }
        } else {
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
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        },
                        layerBlock = {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(
                        if (glassEdge != Color.Transparent) Modifier.border(1.dp, glassEdge, Capsule())
                        else Modifier,
                    )
                    .then(interactiveHighlight.modifier)
                    // 高度改读 DOCK_HEIGHT，不再写死 64dp：课表页要靠这个常量把内容
                    // 停在 dock 上沿，两处一旦不同步，拉到底时最后一节会差几 dp。
                    // 内部 Row 与滑块比它矮 8dp，也就是上下各留 4dp 内边距。
                    .height(dockHeight)
                    .fillMaxWidth()
                    .padding(4f.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val scope = LiquidTabScope { it.fillMaxHeight().weight(1f) }
                scope.content()
            }
        }

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            },
            LocalLiquidBottomTabDropLayer provides true
        ) {
            if (vertical) {
                Column(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer {
                            translationY = panelOffset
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
                        .width(dockHeight - 8.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4f.dp)
                        .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val scope = LiquidTabScope { it.fillMaxWidth().weight(1f) }
                    scope.content()
                }
            } else {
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
                        .height(dockHeight - 8.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 4f.dp)
                        .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val scope = LiquidTabScope { it.fillMaxHeight().weight(1f) }
                    scope.content()
                }
            }
        }

        val sliderBackdrop = if (vertical) {
            rememberCombinedBackdrop(opaqueBase, backdrop, tabsBackdrop)
        } else {
            rememberCombinedBackdrop(backdrop, tabsBackdrop)
        }

        if (vertical) {
            Box(
                Modifier
                    .padding(4f.dp)
                    .graphicsLayer {
                        translationY = dampedDragAnimation.value * tabSize + panelOffset
                    }
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .drawBackdrop(
                        backdrop = sliderBackdrop,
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
                    .width(dockHeight - 8.dp)
                    .fillMaxHeight(1f / tabsCount)
            )
        } else {
            Box(
                Modifier
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer {
                        translationX =
                            if (isLtr) dampedDragAnimation.value * tabSize + panelOffset
                            else size.width - (dampedDragAnimation.value + 1f) * tabSize + panelOffset
                    }
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .drawBackdrop(
                        backdrop = sliderBackdrop,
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
                    .height(dockHeight - 8.dp)
                    .fillMaxWidth(1f / tabsCount)
            )
        }
    }
}
