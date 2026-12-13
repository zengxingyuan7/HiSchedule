package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.glass.inspectDragGestures
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.MenuOverlayFill
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * 通用弹出菜单条目：可选图标 + 文案 + 可选勾选标记 + 点击动作。
 * 课表菜单用「图标 + 文字」，关于页渠道菜单用「文字 + 勾」，同一套组件覆盖。
 */
data class PopupMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val checked: Boolean = false,
    val showCheck: Boolean = false,
    val onClick: () -> Unit,
)

// 阴影固定不随动画插值。
//
// 这里踩过一个很贵的坑：ShadowNode.shouldAutoInvalidate = false，想让它每帧变化
// 就必须在组合阶段读动画进度，于是每帧走一遍 ShadowElement.update → invalidateDraw，
// 在 268×300dp 的离屏层上用 BlurMaskFilter(24dp) 重录阴影——展开那 0.35s 全靠它掉帧。
// 其实不需要：外层 graphicsLayer 正在做 0→1 缩放，阴影跟着一起放大，
// 小的时候窄而淡、展开后到位，官方说的「展开时阴影变深」自动就成立了。
// 常量按展开态取值，与库默认 Shadow.Default（24dp / 黑 10%）同一量级。
private const val SHADOW_RADIUS = 24f
private const val SHADOW_OFFSET = 4f
private const val SHADOW_ALPHA = 0.12f

/**
 * Popup 是独立窗口、尺寸贴合内容，阴影向菜单外扩散时会被窗口边界裁成硬边。
 * 内容外留一圈透明绘制空间把阴影接住，再把 Popup 的 offset 反向补偿，
 * 菜单的视觉位置不变。32dp 足够覆盖 24dp 半径 + 4dp 偏移的可见扩散。
 */
private val POPUP_SHADOW_SPACE = 32.dp

/**
 * 展开弹簧：借仓库 DampedDragAnimation 的按下缩放量级（刚度 250~300 那一档），
 * 而不是我们原先的 1500。刚度决定落定快慢，阻尼决定过冲多少：
 *
 * - 刚度 520（ω≈22.8 rad/s）→ 第一峰在 0.17s 左右，整段约 0.35s 落定；
 *   再高就是「啪一下」，眼睛抓不到回弹，等于没有弹性。
 * - 横竖给两个不同阻尼：X 过冲约 6%，Y 过冲约 3%。落定前的一瞬面板会比正方
 *   略宽一点，像被轻轻捏了一下再松手——仓库里 scaleX/scaleY 各配一套弹簧
 *   （0.6 / 0.7）就是这个手法，只是幅度更小。
 */
private val GROW_X_SPEC = spring<Float>(dampingRatio = 0.66f, stiffness = 520f)
private val GROW_Y_SPEC = spring<Float>(dampingRatio = 0.74f, stiffness = 520f)

/**
 * 淡入淡出单独走 tween：alpha 过冲没有意义，而且缩放弹簧落定要 0.35s，
 * 让透明度先到位，观感是「先看清、再弹一下落定」，而不是整块半透明地膨胀。
 */
private const val FADE_IN_MS = 130
private const val FADE_OUT_MS = 100


/**
 * 胶囊的按下放大比例，喂给 `DampedDragAnimation(pressedScale = ...)`。
 * 仓库 dock 给的是 78/56 ≈ 1.39——那是 56dp 的图标要撑满水晶滴。
 * 我们的胶囊就是整行（38dp），放大 39% 会盖住上下两行，按行高比例收成 6%（约 2dp）：
 * 弹性来自上游那条 `scaleX spring(0.6, 250)` / `scaleY spring(0.7, 250)`，
 * 阻尼低所以落定前会过冲，6% × 17% 的那一点点抖动就是「按下去被弹了一下」。
 */
private const val PILL_PRESSED_SCALE = 1.06f

/**
 * 通用弹出菜单：液态玻璃圆角浮层 + 从触发点缩放扩散的进出动画 + 拖动跟随的高亮胶囊。
 *
 * 材质配方来自仓库 demo 的 DialogContent：vibrancy + blur(16dp) + lens(24dp, 48dp)
 * + Highlight.Plain + #FAFAFA@0.5。backdrop 由 LocalGlassBackdrop 提供。
 *
 * - 动画：从右上角（触发按钮处）缩放 0→1 + 淡入，退出反向收拢。
 *   缩放走仓库那一档低刚度弹簧（见 GROW_X_SPEC），落定前会过冲几个百分点，
 *   横竖阻尼略有差异，于是落定时「弹」一下而不是硬停。
 *   阴影固定为展开态的浓度，靠这一层的缩放跟着放大——「展开时阴影变深」由缩放完成，
 *   不逐帧插值（逐帧插值会让 ShadowNode 每帧用 BlurMaskFilter 重录阴影，实测掉帧）。
 * - 长按拖动：形变只发生在整块面板上（`InteractiveHighlight` 的 spring(0.5, 300) 驱动，
 *   公式见 `applyLiquidPress`）——位移压到约 1/3、拉伸基准提到 10dp，让面板成为主角；
 *   高亮胶囊只由 DampedDragAnimation 在行间滑行，不再挤扁拉长，避免整块一起晃。
 * - 关闭：点外部或点条目都先播收起动画，动画真正收敛到 0 才移除 Popup 并执行动作。
 * - 触摸反馈：按下/拖动由列表容器统一处理，高亮胶囊用弹簧在行间滑行，
 *   跟得上一根手指快速划过；每行不再各自 clickable，避免「涟漪 + 背景色」双反馈闪两下。
 *
 * @param offsetY Popup 相对锚点向下的偏移（一般 = 触发按钮高度 40dp + 间隙）。
 * @param offsetX Popup 相对锚点的水平偏移，负值向左（默认 0，贴锚点右边缘）。
 */
@Composable
fun AnimatedPopupMenu(
    items: List<PopupMenuItem>,
    onDismiss: () -> Unit,
    width: Dp = 172.dp,
    offsetY: Dp = 44.dp,
    offsetX: Dp = 0.dp,
    // 展开方向：顶栏那种「按钮在上、菜单往下」用默认值；
    // dock 右侧的「+」在菜单下方，要翻成「底边贴按钮上沿、往上长」。
    expandUp: Boolean = false,
    // 行高可调：课表那种「图标 + 四字」的行用 38dp 正合适，
    // 只有两个「三字 + 勾」的渠道菜单 38dp 显得很扁，可以单独给大一点。
    rowHeight: Dp = POPUP_MENU_ROW_HEIGHT,
) {
    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<() -> Unit>({}) }
    val growX by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = GROW_X_SPEC,
        label = "popupMenuGrowX",
    )
    val growY by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = GROW_Y_SPEC,
        label = "popupMenuGrowY",
    )
    val fade by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(if (shown) FADE_IN_MS else FADE_OUT_MS),
        label = "popupMenuFade",
    )
    // 高亮胶囊的位移/缩放交给仓库 DampedDragAnimation（dock 的滑块同款）：
    // value Spring(1, 1000) 跟手、velocity Spring(0.5, 300) 带惯性。
    val animationScope = rememberCoroutineScope()
    // 整块面板的按压弹性交给仓库 InteractiveHighlight：它与 LiquidButton 用的是同一个类，
    // pressProgress spring(0.5, 300)、offset 也走 spring(0.5, 300)。
    // 换句话说这个菜单的「按钮手感」不是仿的，就是按钮本身在用的那两条动画。
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val dampedDragAnimation = remember(animationScope, items.size) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = 0f,
            valueRange = 0f..(items.size - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = PILL_PRESSED_SCALE,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> },
        )
    }
    val requestClose: (after: () -> Unit) -> Unit = { after ->
        if (!closing) {
            pendingAction = after
            closing = true
            shown = false
        }
    }
    LaunchedEffect(Unit) { shown = true }
    // 等退出动画真正收敛到 0 再移除 Popup、执行点击动作（切界面等）。
    // 用 X 轴判收敛：它阻尼更低、先穿过 0；此时面板已缩到 1% 以下，肉眼不可见。
    LaunchedEffect(closing) {
        if (closing) {
            snapshotFlow { growX }.first { it <= 0.002f }
            onDismiss()
            pendingAction()
        }
    }

    Popup(
        // 按钮在上方时：菜单从按钮下沿往下长，锚点右上角；
        // 按钮在下方时（dock 的「+」）：菜单底边贴按钮上沿往上长，锚点右下角。
        alignment = if (expandUp) Alignment.BottomEnd else Alignment.TopEnd,
        offset = IntOffset(
            // 内容外多留了一圈 POPUP_SHADOW_SPACE 给阴影：盒子整体变大且向右下扩，
            // 这里把 offset 反向补偿，菜单的视觉位置和包围盒与改动前一致。
            // 向上展开时留白在上方，补偿方向跟着翻。
            with(LocalDensity.current) { (offsetX + POPUP_SHADOW_SPACE).roundToPx() },
            with(LocalDensity.current) {
                val space = POPUP_SHADOW_SPACE.roundToPx()
                if (expandUp) space - offsetY.roundToPx() else offsetY.roundToPx() - space
            },
        ),
        onDismissRequest = { requestClose({}) },
        properties = PopupProperties(focusable = true),
    ) {
        val menuFill = MenuOverlayFill
        // 阴影 lambda 用 remember 钉住引用：equals 比的是 lambda 身份，
        // 每帧新建一个就等于每帧通知 ShadowNode 重录阴影。固定之后整段动画只录一次。
        val shadow: () -> Shadow = remember {
            {
                Shadow(
                    radius = SHADOW_RADIUS.dp,
                    offset = DpOffset(0.dp, SHADOW_OFFSET.dp),
                    color = Color.Black.copy(alpha = SHADOW_ALPHA),
                )
            }
        }
        Box(
            // 透明留白：让阴影有地方画，不被 Popup 窗口裁成硬边。
            // pointerInput 要放在 padding 之前，才能覆盖到留白那一圈；
            // 点留白等同于点菜单外部，直接收起。菜单行自己会先消费点击，
            // 这里的 requestClose 因 closing 守卫不会重复执行。
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures { requestClose({}) }
                }
                .padding(POPUP_SHADOW_SPACE),
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        // 从触发按钮那个角「一个点展开」：锚点钉在右上角。
                        // 两个轴各走一条弹簧，落定时有极轻的横竖不同步（弹一下）；
                        // 下限夹在 0.02，避免过冲穿到负值把面板翻面。
                        // 按压形变不在这里——那层交给 drawBackdrop 的 layerBlock，
                        // 让玻璃、高光、阴影一起形变，和按钮的做法一致。
                        scaleX = growX.coerceAtLeast(0.02f)
                        scaleY = growY.coerceAtLeast(0.02f)
                        alpha = fade
                        transformOrigin = if (expandUp) TransformOrigin(1f, 1f) else TransformOrigin(1f, 0f)
                    }
                    .drawBackdrop(
                        // Popup 是独立窗口，不能复用主窗口的 LayerBackdrop：跨窗口 drawLayer 会让
                        // RenderThread native 崩溃、应用被系统踢回桌面。菜单用空 backdrop，
                        // 只保留高光 + 半透明表面色，vibrancy/blur/lens 作用为空内容，不产生折射。
                        backdrop = com.kyant.backdrop.backdrops.emptyBackdrop(),
                        shape = { RoundedRectangle(22.dp) },
                        shadow = shadow,
                        // 面板形变只来自拖动方向：位移压到约 1/3（留一点跟手感，但不"被拖着走"），
                        // 拉伸基准 10dp（126dp 高的面板上约 8%）。按下时不均匀放大，避免
                        // 「吸气」感、也别和胶囊反馈撞在一起。作用在玻璃自己那层，
                        // 高光、阴影、表面色一起变形。dock / 圆钮 / 动作按钮仍走默认值。
                        layerBlock = {
                            applyLiquidPress(
                                pressProgress = interactiveHighlight.pressProgress,
                                dragOffset = interactiveHighlight.offset,
                                translationScale = 0.35f,
                                pressScaleDp = 10f,
                                growOnPress = false,
                            )
                            // 拉伸锚点跟随拖动方向：被钉住的是「不动的那一端」，跟手那端随手指走。
                            // 否则中心缩放会让两条边对称外扩——往下拖上边缘被抬起来（「往下拖、上边反向上」），
                            // 往左拖则右边缘往右顶出去（用户指出的「左拉扯、右边向右」）。
                            // 两个轴各判各的：斜着拖时沿拖向的那条对角边不动，另一角张开。
                            // transformOrigin 只作用于这一层的缩放，与 translation 无关，
                            // 平移仍按 translationScale 走。方向反转经过 0 时该轴 scale≈1，
                            // 锚点跳变不可见。
                            transformOrigin = TransformOrigin(
                                pivotFractionX = when {
                                    interactiveHighlight.offset.x > 0f -> 0f
                                    interactiveHighlight.offset.x < 0f -> 1f
                                    else -> 0.5f
                                },
                                pivotFractionY = when {
                                    interactiveHighlight.offset.y > 0f -> 0f
                                    interactiveHighlight.offset.y < 0f -> 1f
                                    else -> 0.5f
                                },
                            )
                        },
                        effects = {
                            vibrancy()
                            blur(16f.dp.toPx())
                            lens(24f.dp.toPx(), 48f.dp.toPx(), depthEffect = true)
                        },
                        highlight = { Highlight.Plain },
                        onDrawSurface = { drawRect(menuFill) },
                    ),
            ) {
                PopupMenuList(
                    items = items,
                    width = width,
                    rowHeight = rowHeight,
                    dampedDragAnimation = dampedDragAnimation,
                    interactiveHighlight = interactiveHighlight,
                    requestClose = requestClose,
                )
            }
        }
    }
}

/** 菜单默认行高 38dp，容器按这个高度把手指 y 坐标换算成命中行（可按菜单覆盖）。 */
private val POPUP_MENU_ROW_HEIGHT = 38.dp

/**
 * 菜单列表：按下与拖动都由这一层统一处理，高亮胶囊跟着手指在行间移动。
 * 不在每行放 clickable + 涟漪（会被锁在单行里拖不动、还会双反馈闪两下），
 * 只在容器收一次手势，每行按 activeIndex 画唯一的灰胶囊，抬起才执行命中行动作。
 */
@Composable
private fun PopupMenuList(
    items: List<PopupMenuItem>,
    width: Dp,
    rowHeight: Dp,
    dampedDragAnimation: DampedDragAnimation,
    interactiveHighlight: InteractiveHighlight,
    requestClose: (after: () -> Unit) -> Unit,
) {
    var activeIndex by remember { mutableIntStateOf(-1) }
    val rowHeightPx = with(LocalDensity.current) { rowHeight.roundToPx() }
    val menuWidthPx = with(LocalDensity.current) { width.roundToPx() }
    val topPaddingPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    // 胶囊的显隐仓库没有对应物（dock 的滑块一直可见），这一条留给我们自己：
    // 只是个透明度过渡，不参与弹性。
    val pillAlpha by animateFloatAsState(
        targetValue = if (activeIndex >= 0) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f),
        label = "menuPillAlpha",
    )
    // 手势坐标相对列表左上角（不含 Column 上下 6dp padding）。
    // 除了按 y 换算行号，还要判 x/上下越界：手指移出菜单外要判成「未命中任何行」，
    // 这样高亮胶囊才会消失、松手才不会误触发最后停留的那一项。
    fun indexAt(position: Offset): Int {
        val x = position.x
        val y = position.y
        if (x < 0f || x > menuWidthPx || y < 0f) return -1
        val i = (y / rowHeightPx).toInt()
        return i.takeIf { it in items.indices } ?: -1
    }

    Box(Modifier.width(width)) {
        // 高亮胶囊画在行背后：行本身不再各铺一层底色，改由这一颗胶囊在行间滑。
        // 位置 = DampedDragAnimation.value × 行高，和 dock 的
        // `translationX = value * tabWidth` 是同一个式子，只是换成纵轴。
        Box(
            Modifier
                .padding(horizontal = 8.dp)
                .offset {
                    IntOffset(0, topPaddingPx + (dampedDragAnimation.value * rowHeightPx).roundToInt())
                }
                .fillMaxWidth()
                .height(rowHeight)
                // 胶囊只做淡入淡出 + 行间滑行，不再挤扁拉长——形变交给整块面板去演。
                // 两处都形变会让菜单「整块都在晃」，看不清哪一项被选中。
                .graphicsLayer {
                    alpha = pillAlpha
                }
                .clip(RoundedCornerShape(50))
                .background(InteractionPale),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                // 只挂手势入口，不挂 interactiveHighlight.modifier（那层负责画跟手白光斑）。
                // 光斑半径写死成 size.minDimension * 1.5f：40dp 的圆钮上是 60dp，刚好吃住本体；
                // 菜单的短边是 172dp，半径会变成 258dp，等于把整块面板加周围都糊白，
                // 所以容器不用这层。形变仍然要它的弹簧，pressProgress/offset 由这里喂。
                .then(interactiveHighlight.gestureModifier)
                .pointerInput(items) {
                    inspectDragGestures(
                        onDragStart = {
                            val hit = indexAt(it.position)
                            activeIndex = hit
                            // 直接落位：胶囊是按下才出现的，不能从上一位置滑过来。
                            // 之后每一次换行才走 updateValue 的跟手弹簧。
                            if (hit >= 0) dampedDragAnimation.snapToValue(hit.toFloat())
                            // 手指按下（开始长按拖动）时面板回缩一下。
                            dampedDragAnimation.press()
                        },
                        onDrag = { change, _ ->
                            val next = indexAt(change.position)
                            // 移出菜单时 next == -1，这里要同步清掉高亮胶囊；
                            // 之前只在 next >= 0 时才写，导致手指移出后胶囊停在最后一行。
                            if (next != activeIndex) {
                                activeIndex = next
                                // 只有落在有效行才让胶囊跟过去；移出时静默。
                                if (next >= 0) {
                                    dampedDragAnimation.updateValue(next.toFloat())
                                }
                            }
                            // 不再 consume 拖动事件：InteractiveHighlight 的手势探针
                            // 遇到被消费的 change 会直接走 onDragCancel，跟手光斑和拉伸会瞬间断掉。
                            // 外层的「点空白收起」有 closing 守卫，不会和这里重复触发。
                        },
                        onDragEnd = { change ->
                            // 只认松手那一刻命中的行，不再用 activeIndex 兜底。
                            // 移出菜单松手时 indexAt 返回 -1，不触发任何选项。
                            val hit = indexAt(change.position)
                            activeIndex = -1
                            dampedDragAnimation.release()
                            if (hit in items.indices) requestClose(items[hit].onClick)
                        },
                        onDragCancel = {
                            activeIndex = -1
                            dampedDragAnimation.release()
                        },
                    )
                },
        ) {
            items.forEach { item ->
                PopupMenuRow(item, rowHeight)
            }
        }
    }
}

/** 单行菜单项：只排内容，高亮由列表底层的弹簧胶囊负责；点击由容器统一处理。 */
@Composable
private fun PopupMenuRow(item: PopupMenuItem, rowHeight: Dp) {
    Row(
        modifier = Modifier
            .height(rowHeight)
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = TextSecondary)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            item.label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (item.showCheck && item.checked) {
            // 勾选标记用全局区别色 Accent：它是「已选中」的意思，和开关的「已开启」同义，
            // 都用同一管颜色，用户不用学第二套语义。其余文字仍是黑，勾只是旁注。
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = Accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
