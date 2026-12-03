package com.hischedule.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.hischedule.app.glass.DampedDragAnimation
import com.hischedule.app.glass.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    // 默认强调色＝黑（选中滑块与选中图标用），不再用蓝色。
    accentColor: Color = Color(0xFF17191D),
    content: @Composable RowScope.() -> Unit
) {
    // 中性冷白玻璃表面（配浅色背景不会发黄）。黑色只用在「选中滑块」上，
    // 整条 dock 保持玻璃质感，不要把 dock 本身刷黑。
    // 应用只有浅色方案，这里不再跟随系统深色（否则会出黑玻璃 + 黑滑块，看不见）。
    val containerColor = Color(0xFFFCFDFF).copy(0.58f)

    // 深色强调色（黑）时，跟随手指的光斑要用白，否则是一团黑影；
    // 折射采样层也要用浅灰，黑滑块里才透得出玻璃的折射感。
    val accentIsDark = accentColor.luminance() < 0.3f
    val glowColor = if (accentIsDark) Color.White else accentColor
    val refractionTint = if (accentIsDark) Color(0xFF4A5058) else accentColor

    val tabsBackdrop = rememberLayerBackdrop()

    // 整个 dock 在 root 坐标里的位置：水滴也换算到 root 坐标，
    // 图标那边用 positionInRoot 取值，两边同一坐标系，不用层层垫 padding。
    var dockOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier
            .onGloballyPositioned { dockOrigin = it.positionInRoot() },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }
        val dropCornerRadius = with(density) { 28f.dp.toPx() }
        val dropTop = with(density) { 4f.dp.toPx() }
        val dropBottom = with(density) { (4f + 56f).dp.toPx() }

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
        // 玻璃手感：按下、拨过一格、落定各有一档震感，强度跟动作力度走。
        val glassHaptics = rememberGlassHaptics()
        // selectedTabIndex 是外部每次重组新建的 lambda，不能直接当 remember/LaunchedEffect 的 key，
        // 否则每次重组都会重置索引：选中项变了滑块却留在原地（表现就是「不动」）。
        val selectedIndexProvider by rememberUpdatedState(selectedTabIndex)
        var currentIndex by remember { mutableIntStateOf(selectedIndexProvider()) }
        // 区分「用户拖动/点击产生」与「外部路由变化产生」的索引变化，避免重复回调导航。
        var indexFromUser by remember { mutableStateOf(false) }
        // 上次拨过的档位：拖动中每跨过半个 tab 给一次极轻的「哒」。
        var ratchetIndex by remember { mutableIntStateOf(selectedIndexProvider()) }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndexProvider().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                // 按压增幅从 78/56≈1.39 降到 70/56=1.25：原值水滴按下时显得过大（用户反馈），
                // 同时保留「按下去有东西被压扁」的水感。速度拉伸公式不变，仍叠加在这上面。
                pressedScale = 70f / 56f,
                onDragStarted = {
                    // 指尖按下玻璃：厂商预置的轻触波形，像水滴表面被按出一个小坑。
                    glassHaptics.press()
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    // 落定震感跟仓库的水滴形变调教走：拉伸公式 velocity/10f*0.75、clamp ±0.2，
                    // 就是本文件下方 drawWithContent 里把水滴拉长的那组数。视觉上水滴被甩得
                    // 越长，弹回时的震感越重——触感与看到的形变严格同步，慢拨几乎无感。
                    // 拉伸过半升级为厂商预置的重击波形（0916 调校）。
                    val stretch = (abs(velocity) / 10f * 0.75f).fastCoerceIn(0f, 0.2f)
                    glassHaptics.settle(stretch / 0.2f)
                    indexFromUser = true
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
                    // 拨动棘轮：目标档位每变一次（跨过半个 tab），一档极轻的「哒」，
                    // 像水滴在档位之间流过时的触感刻度。
                    val step = targetValue.fastRoundToInt()
                    if (step != ratchetIndex) {
                        ratchetIndex = step
                        glassHaptics.tick(0.42f)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        // 外部路由变化（点击图标 / 返回）只更新位置，不再回调导航，避免重复 navigate。
        LaunchedEffect(Unit) {
            snapshotFlow { selectedIndexProvider() }
                .collectLatest { index ->
                    if (index != currentIndex) {
                        indexFromUser = false
                        currentIndex = index
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    if (indexFromUser) {
                        indexFromUser = false
                        onTabSelected(index)
                    }
                }
        }

        // 水滴布局原点带 4dp 水平 padding，光斑中心必须同样加上，否则光斑整体比
        // 水滴中心偏左 4dp（RTL 偏右）——水滴会多盖住光斑的一侧，露出的另一侧
        // 看起来范围更大（用户反馈「光斑左边范围比右边大」）。
        val dropInset = with(density) { 4f.dp.toPx() }
        val interactiveHighlight = remember(animationScope, glowColor, dropInset) {
            InteractiveHighlight(
                animationScope = animationScope,
                glowColor = glowColor,
                position = { size, offset ->
                    Offset(
                        if (isLtr) {
                            dropInset + (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        } else {
                            size.width - dropInset -
                                (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        },
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                // 缩放必须写在 draw 阶段。drawBackdrop 内部自管 GraphicsLayer，只 observe effects，
                // 把 scale 写在它的 layerBlock 里，按下时状态变了却不会触发重绘 —— 表现就是「玻璃不动」。
                .drawWithContent {
                    val progress = dampedDragAnimation.pressProgress
                    // 整条玻璃的按压撑大与水滴的按压增幅同步降档：官方值 16dp 对应水滴
                    // 1.39 倍，水滴降到 70/56=1.25 后按比例（0.25/0.39）折算为 10dp。
                    val scaleFactor = lerp(1f, 1f + 10f.dp.toPx() / size.width, progress)
                    if (scaleFactor != 1f) {
                        scale(scaleFactor, scaleFactor) { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                }
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        // 不用 vibrancy()：它会把米白背景的暖调（R>G>B）饱和放大，dock 明显发黄。
                        blur(12f.dp.toPx())
                        lens(28f.dp.toPx(), 24f.dp.toPx())
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = 0.45f + 0.45f * progress)
                    },
                    shadow = { Shadow(alpha = 0.5f) },
                    innerShadow = { InnerShadow(radius = 8f.dp, alpha = 0.3f) },
                    onDrawSurface = {
                        drawRect(containerColor)
                        val progress = dampedDragAnimation.pressProgress
                        if (progress > 0f) {
                            // 黑色强调色只做一点点压暗，别把整条 dock 染成灰。
                            drawRect(accentColor.copy(alpha = 0.06f * progress))
                        }
                    }
                )
                .then(interactiveHighlight.modifier)
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            // 这一层只画玻璃。图标画在下方两层：可见层被滑块盖住，滑块内显示的是
            // tabsBackdrop 里那份被 lens 折射的透明副本。
            content = {}
        )

        // 图标画两遍：可见层放在滑块之前（被滑块玻璃盖住），透明层录入 tabsBackdrop
        // 当采样源。滑块采样 combinedBackdrop(backdrop, tabsBackdrop)，lens 才会把图标
        // 一起折射进去 —— 这就是官方示例里的「透明图标副本」，之前被删掉了。
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                // 按压放大 1.2 → 1.1 → 1.05：折射副本跟着这个缩放走，值越大按压时
                // lens 里的图标扭曲越夸张（用户持续反馈「按压扭曲太重」）。
                lerp(1f, 1.05f, dampedDragAnimation.pressProgress)
            },
            LocalLiquidBottomTabPressProgress provides {
                dampedDragAnimation.pressProgress
            },
            // 水滴的实时位置与形变（root 坐标）。宽一个 tab 位、高 56dp。
            // 必须把按下放大与速度拉伸算进去：滑块视觉上撑到 1.39 倍，
            // 若只给基础矩形，图标只会变黑一小块，和眼睛看到的水滴边缘对不上。
            LocalLiquidBottomTabWaterDrop provides {
                val inset = with(density) { 4f.dp.toPx() }
                val baseWidth = tabWidth
                val baseHeight = dropBottom - dropTop
                val centerX =
                    dockOrigin.x + inset + (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset

                // 与滑块那一层完全相同的形变公式（见下方 drawWithContent）。
                val velocity = dampedDragAnimation.velocity / 10f
                val sx = dampedDragAnimation.scaleX /
                    (1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f))
                val sy = dampedDragAnimation.scaleY *
                    (1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f))

                val halfW = baseWidth * sx / 2f
                val halfH = baseHeight * sy / 2f
                val cy = dockOrigin.y + (dropTop + dropBottom) / 2f
                LiquidBottomTabWaterDrop(
                    bounds = Rect(
                        left = centerX - halfW,
                        top = cy - halfH,
                        right = centerX + halfW,
                        bottom = cy + halfH,
                    ),
                    // 圆角跟着纵向缩放走，否则放大后两端会变成直角。
                    cornerRadius = dropCornerRadius * sy,
                )
            },
        ) {
            Row(
                Modifier
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .height(64f.dp)
                    .fillMaxWidth()
                    .padding(4f.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )

            // 透明采样层：alpha(0) 使副本不可见，但它绘制的内容被录进 tabsBackdrop。
            // interactive=false：点击只走可见层那一遍，避免一次点击导航两次。
            // clearAndSetSemantics：TalkBack 也不会把三个 tab 读两遍。
            CompositionLocalProvider(LocalLiquidBottomTabInteractive provides false) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .height(56f.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 4f.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                // 位置用 offset（布局阶段）而不是 graphicsLayer.translationX：
                // 滑块移动是这块玻璃最关键的反馈，放布局阶段最稳，任何重组/重绘都不会被吞掉。
                .offset {
                    val x = if (isLtr) {
                        dampedDragAnimation.value * tabWidth + panelOffset
                    } else {
                        constraints.maxWidth - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    }
                    IntOffset(x.fastRoundToInt(), 0)
                }
                // 缩放同样放 draw 阶段，原因见上方玻璃层的注释。
                .drawWithContent {
                    var sx = dampedDragAnimation.scaleX
                    var sy = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    sx /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    sy *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    if (sx != 1f || sy != 1f) {
                        scale(sx, sy) { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                }
                // 手势仍交给下方的可见图标层：这一层本身没有 pointerInput，
                // 事件会穿透过去；透明采样层也已关掉 clickable。
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        // 按压时 lens 反而放松：(8,12) → (5,8)。水滴被拖着走时压在两个图标
                        // 中间，图标恰好处在 lens 边缘扭曲最强的位置，再加上白高光一压，
                        // 两边的折射副本会被扭到认不出来、看起来「没进入水滴」（用户反馈）。
                        // 静止时水滴居中压着图标，(8,12) 的折射是安全的。
                        lens(
                            lerp(8f, 5f, progress).dp.toPx(),
                            lerp(12f, 8f, progress).dp.toPx(),
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        // 静止 0.08；按压增强 +0.12：边缘高光的白圈压在图标折射副本上，
                        // 增强过猛会把进入水滴的图标洗白。
                        // 方向保持官方默认 45° 左上打光（用户要求不要改方向）。
                        Highlight.Default.copy(alpha = 0.08f + 0.12f * progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = 0.3f + 0.4f * progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = (4f + 4f * progress).dp,
                            alpha = 0.45f + 0.4f * progress
                        )
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        // 静止磨砂压到 0.04：折射出的黑色图标要隔着这层显示，白蒙层一重就被
                        // 冲成深灰——0.22 时 ≈ (74,76,79)，0.10 时 ≈ (47,48,52)，用户仍嫌
                        // 不够黑，0.04 理论值 ≈ (32,34,38)。按下白化反馈保留。
                        drawRect(Color.White.copy(0.04f), alpha = 1f - progress)
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(56f.dp)
                .fillMaxWidth(1f / tabsCount)
        )
    }
}
