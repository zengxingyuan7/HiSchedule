package com.hischedule.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.glass.applyLiquidPress
import com.hischedule.app.glass.inspectDragGestures
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.LocalAppWindowWidth
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.MenuHighlight
import com.hischedule.app.ui.theme.GlassEdge
import com.hischedule.app.ui.theme.MenuOverlayFill
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * 通用弹出菜单条目：可选图标 + 文案 + 可选勾选标记 + 点击动作。
 * 课表菜单用「图标 + 文字」，关于页渠道菜单用「文字 + 勾」，同一套组件覆盖。
 *
 * @param iconTint 图标颜色，默认 null 走 [TextSecondary]（与其余菜单一致）。
 *        需要图标与正文同色时（如我的页「登出」要图标加黑）传 `TextPrimary`，别改公共默认值。
 * @param enabled false = 当前上下文里这项动作没有作用对象（如没有课表时的「手动添课」）。
 *        按 HIG menus.md「Show people when a menu item is unavailable」保留在菜单里、
 *        文字与图标降一档、点按无效；不把整项拿掉，否则菜单项数量随状态跳动。
 * @param onImmediate 按下瞬间就执行的就地副作用（带勾开关项用）：让勾与页面状态当帧翻转，
 *        不等收起动画播完；[onClick] 仍是动画收起结束后执行的动作（切页 / 弹面板）。
 */
data class PopupMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val checked: Boolean = false,
    val showCheck: Boolean = false,
    val iconTint: Color? = null,
    val enabled: Boolean = true,
    val onImmediate: (() -> Unit)? = null,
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
 * 菜单玻璃本体外留一圈透明绘制空间，把向外的投影接住（阴影画在玻璃盒外，
 * 不会被菜单本体裁成硬边）。32dp 足够覆盖 24dp 半径 + 4dp 偏移的可见扩散。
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
// 改成函数而非 val：移除动画时系统缩放为 0，弹簧要当场变 snap()。
// val 在类加载时求值一次，读不到运行期的 MotionScale；函数每次取 spec 都能拿到当前值。
private fun growXSpec() = MotionScale.springOrSnap<Float>(dampingRatio = 0.66f, stiffness = 520f)
private fun growYSpec() = MotionScale.springOrSnap<Float>(dampingRatio = 0.74f, stiffness = 520f)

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
 * 弹出菜单宿主：菜单必须画在 AppRoot 的录制层**外面**，才能把页面内容当 backdrop
 * 真采样（vibrancy + blur + lens 才有效果）。页面只登记「在哪展开、开什么项」，
 * 由 [PopupMenuOverlay] 统一画；不再用独立 Popup 窗口——跨窗口拿不到页面图层，
 * 只能 `emptyBackdrop`，模糊 / 折射空转，只剩一层 0.97 实底。
 */
@Stable
class PopupMenuHost {

    internal var entry by mutableStateOf<Entry?>(null)
        private set

    internal fun show(entry: Entry) {
        this.entry = entry
    }

    internal fun dismiss(token: Any? = null) {
        if (token == null || entry?.token === token) entry = null
    }

    internal class Entry(
        val token: Any,
        val anchorBounds: Rect,
        val items: List<PopupMenuItem>,
        val width: Dp,
        val offsetX: Dp,
        val offsetY: Dp,
        val expandUp: Boolean,
        val rowHeight: Dp,
        val onDismiss: () -> Unit,
    )
}

/** 没有宿主时（预览）取到 null，调用点直接不展开。 */
val LocalPopupMenuHost = compositionLocalOf<PopupMenuHost?> { null }

/**
 * 通用弹出菜单：液态玻璃圆角浮层 + 从触发点缩放扩散的进出动画 + 拖动跟随的高亮胶囊。
 *
 * **本函数只登记参数**，真正的面板由 AppRoot 在录制层外的 [PopupMenuOverlay] 画，
 * 所以用的是页面那份 `glassBackdrop`（真采样）。材质配方仍对齐官方 DialogContent
 * （vibrancy + blur(16dp) + lens(24dp, 48dp, depthEffect = true) + Highlight.Plain），
 * 但表面色 [MenuOverlayFill] 是半透明档（浅 0.82 / 深 0.78，2026-12-19 用户反馈
 * 「透明度太低」调回）：底下彩色课表格透多少由它以 blur 后的柔和色晕给出，
 * 既能看出玻璃浮在课表上，又不至于花到看不清字。**别调到 0.6 以下**（会回到发花那档）。
 *
 * - 动画：从锚点右上角（向上展开时右下角）缩放 0→1 + 淡入，退出反向收拢。
 *   缩放走仓库那一档低刚度弹簧（见 growXSpec），落定前会过冲几个百分点，
 *   横竖阻尼略有差异，于是落定时「弹」一下而不是硬停。
 *   阴影固定为展开态的浓度，靠这一层的缩放跟着放大——「展开时阴影变深」由缩放完成，
 *   不逐帧插值（逐帧插值会让 ShadowNode 每帧用 BlurMaskFilter 重录阴影，实测掉帧）。
 * - 长按拖动：形变只发生在整块面板上（`InteractiveHighlight` 的 spring(0.5, 300) 驱动，
 *   公式见 `applyLiquidPress`）——位移压到约 1/3、拉伸基准提到 10dp，让面板成为主角；
 *   高亮胶囊只由 DampedDragAnimation 在行间滑行，不再挤扁拉长，避免整块一起晃。
 * - 关闭：点外部或点条目都先播收起动画，动画真正收敛到 0 才通知收起并执行 [PopupMenuItem.onClick]；
 *   带勾开关项的就地状态翻转走 [PopupMenuItem.onImmediate]，按下当帧生效，不等动画。
 * - 触摸反馈：按下/拖动由列表容器统一处理，高亮胶囊用弹簧在行间滑行，
 *   跟得上一根手指快速划过；每行不再各自 clickable，避免「涟漪 + 背景色」双反馈闪两下。
 *
 * @param offsetY 相对锚点向下的偏移（一般 = 触发按钮高度 + 间隙）。
 * @param offsetX 相对锚点的水平偏移，负值向左（默认 0，贴锚点右边缘）。
 */
@Composable
fun AnimatedPopupMenu(
    items: List<PopupMenuItem>,
    onDismiss: () -> Unit,
    width: Dp = 172.dp,
    offsetY: Dp = 44.dp,
    offsetX: Dp = 0.dp,
    // 展开方向：顶栏那种「按钮在上、菜单往下」用默认值；
    // 触发按钮在下方时翻成「底边贴按钮上沿、往上长」。
    expandUp: Boolean = false,
    // 行高可调：课表那种「图标 + 四字」的行用 38dp 正合适，
    // 只有两个「三字 + 勾」的渠道菜单 38dp 显得很扁，可以单独给大一点。
    rowHeight: Dp = POPUP_MENU_ROW_HEIGHT,
) {
    val host = LocalPopupMenuHost.current ?: return
    val token = remember { Any() }
    // 大字号适配：容器不按 fontScale 整体翻倍（2026-12-21 用户反馈 2.0 下每行 76dp、
    // 整块面板被撑得又高又大），只在文字真的放不下时把行高加到「一行文字 + 上下 6dp」，
    // 1.0 字号仍是 38dp。宽度按每条菜单自己的「文案 + 实际图标/勾选开销」取最宽值，
    // 不再统一多留勾选位；上限为屏幕宽度减两侧 8dp。
    val density = LocalDensity.current
    val labelStyle = popupMenuLabelStyle()
    val lineHeightDp = with(density) { labelStyle.lineHeight.toDp() }
    val effectiveRowHeight = maxOf(rowHeight, lineHeightDp + 12.dp)
    val measurer = rememberTextMeasurer()
    val widestLabelDp = remember(items, labelStyle, density) {
        val widestPx = items.maxOfOrNull { item ->
            val labelPx = measurer.measure(
                text = item.label,
                style = labelStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
            val chromePx = with(density) {
                val iconChrome = if (item.icon != null) 20.dp + 12.dp else 0.dp
                val checkChrome = if (item.showCheck) 20.dp else 0.dp
                (40.dp + iconChrome + checkChrome).roundToPx()
            }
            labelPx + chromePx
        } ?: 0
        with(density) { widestPx.toDp() }
    }
    val effectiveWidth = minOf(
        maxOf(width, widestLabelDp),
        // 上限读根布局实测宽度：旋转 / 改窗口不重建 Activity，LocalConfiguration 是旧值。
        LocalAppWindowWidth.current - 16.dp,
    )
    // 0 尺寸占位节点：取父 Box 的边界作锚，和原先 Popup 的 alignment 同口径
    // （相对触发控件所在的 Box，而不是屏幕或占位节点自己）。
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        Modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.parentLayoutCoordinates?.boundsInRoot()
                ?: coordinates.boundsInRoot()
            if (bounds != anchorBounds) anchorBounds = bounds
        },
    )
    val anchor = anchorBounds
    if (anchor != null) {
        SideEffect {
            host.show(
                PopupMenuHost.Entry(
                    token = token,
                    anchorBounds = anchor,
                    items = items,
                    width = effectiveWidth,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    expandUp = expandUp,
                    rowHeight = effectiveRowHeight,
                    onDismiss = onDismiss,
                ),
            )
        }
    }
    DisposableEffect(host, token) {
        onDispose { host.dismiss(token) }
    }
}

/**
 * 画出宿主里当前那张菜单：全屏点空白收起层 + 按锚点定位的玻璃面板。
 *
 * 必须和页面在同一个 Window、且位于录制层之后（与 [GlassSheetOverlay] /
 * [AppDialogOverlay] 同层）：这样 [backdrop] 才是真实页面内容。
 */
@Composable
fun PopupMenuOverlay(
    host: PopupMenuHost,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val entry = host.entry ?: return
    // 覆盖层根坐标实测一次：目前就是 0,0，将来外层加 padding / inset 也自动跟。
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        key(entry.token) {
            PopupMenuPanel(
                entry = entry,
                backdrop = backdrop,
                hostOrigin = origin,
            )
        }
    }
}

@Composable
private fun PopupMenuPanel(
    entry: PopupMenuHost.Entry,
    backdrop: Backdrop,
    hostOrigin: Offset,
) {
    val items = entry.items
    val width = entry.width
    val rowHeight = entry.rowHeight
    val expandUp = entry.expandUp

    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<() -> Unit>({}) }
    val growX by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = growXSpec(),
        label = "popupMenuGrowX",
    )
    val growY by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = growYSpec(),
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
    // 就地切换的勾选项：状态翻转走 onImmediate（当帧），切页 / 弹面板仍等收起动画结束。
    val activateItem: (PopupMenuItem) -> Unit = { item ->
        item.onImmediate?.invoke()
        requestClose(item.onClick)
    }
    LaunchedEffect(Unit) {
        shown = true
    }
    // 等退出动画真正收敛到 0 再通知调用点移除菜单、执行点击动作（切界面等）。
    // 用 X 轴判收敛：它阻尼更低、先穿过 0；此时面板已缩到 1% 以下，肉眼不可见。
    LaunchedEffect(closing) {
        if (closing) {
            snapshotFlow { growX }.first { it <= 0.002f }
            entry.onDismiss()
            pendingAction()
        }
    }
    // 菜单开着时返回键先收菜单（替代 Popup focusable 的 onDismissRequest）。
    BackHandler { requestClose({}) }

    val density = LocalDensity.current
    val menuWidthPx = with(density) { width.toPx() }
    val rowHeightPx = with(density) { rowHeight.toPx() }
    // 面板高度 = 每行固定高 × 行数 + 列表上下各 6dp（PopupMenuList 的 Column padding）。
    val menuHeightPx = rowHeightPx * items.size + with(density) { 12.dp.toPx() }
    val offsetXPx = with(density) { entry.offsetX.toPx() }
    val offsetYPx = with(density) { entry.offsetY.toPx() }
    val spacePx = with(density) { POPUP_SHADOW_SPACE.toPx() }

    val anchorTop = entry.anchorBounds.top - hostOrigin.y
    val anchorRight = entry.anchorBounds.right - hostOrigin.x
    val anchorBottom = entry.anchorBounds.bottom - hostOrigin.y
    // 和原 Popup 的 TopEnd / BottomEnd + offset 等价：菜单右缘贴锚点右缘 + offsetX；
    // 向下时顶缘在锚点顶 + offsetY，向上时底缘在锚点底 - offsetY。
    // 大字号下菜单更宽，左缘至少离屏幕左边 8dp，不滑出屏幕。
    val menuLeft = (anchorRight + offsetXPx - menuWidthPx)
        .coerceAtLeast(with(density) { 8.dp.toPx() })
    val menuTop = if (expandUp) anchorBottom - offsetYPx - menuHeightPx else anchorTop + offsetYPx
    val outerLeft = menuLeft - spacePx
    val outerTop = menuTop - spacePx

    val menuFill = MenuOverlayFill
    // 高光细边：深色白 14%，浅色透明（不画边）；菜单用的是 Highlight.Plain，没有库自带高光。
    val glassEdge = GlassEdge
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

    Box(Modifier.fillMaxSize()) {
        // 模态层：菜单开着时点空白任意处只收起菜单（替代 Popup 独立窗口的 onDismissRequest）。
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(entry.token) {
                    detectTapGestures { requestClose({}) }
                },
        )
        Box(
            Modifier
                .offset { IntOffset(outerLeft.roundToInt(), outerTop.roundToInt()) }
                .padding(POPUP_SHADOW_SPACE),
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        // 从触发按钮那个角「一个点展开」：锚点钉在右上角（向上展开时右下角）。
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
                        // 与页面共用 AppRoot 的 glassBackdrop：真采样 + vibrancy + blur + lens。
                        backdrop = backdrop,
                        shape = { AppRadius.menu() },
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
                    )
                    .then(
                        if (glassEdge != Color.Transparent) {
                            Modifier.border(1.dp, glassEdge, AppRadius.menu())
                        } else {
                            Modifier
                        },
                    )
                    // 面板自己吃掉边缘 / 空白点击：否则点到圆角外或列表上下 6dp padding 上
                    // 会穿透到后面的全屏收起层，菜单当场关掉（同 GlassSheetCard 的遮罩坑）。
                    .clickable(interactionSource = null, indication = null) {},
            ) {
                PopupMenuList(
                    items = items,
                    width = width,
                    rowHeight = rowHeight,
                    dampedDragAnimation = dampedDragAnimation,
                    interactiveHighlight = interactiveHighlight,
                    activateItem = activateItem,
                )
            }
        }
    }
}

/** 菜单默认行高 38dp，容器按这个高度把手指 y 坐标换算成命中行（可按菜单覆盖）。 */
private val POPUP_MENU_ROW_HEIGHT = 38.dp

/**
 * 菜单项文字取 15sp Regular / 20sp 行高（全局字阶 [AppType.RowTitle] 字号档，
 * 对应 iOS Subhead 15pt）：14sp 偏小、16sp 仍偏大，15sp 落在两者中间；
 * lineHeight 按 iOS Subhead 的 20pt 给，不用 Body 的 22/21，避免 44dp 行里上下顶满。
 * 宽度测量与渲染共用这一份，两处字号不会分叉。
 */
@Composable
private fun popupMenuLabelStyle(): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(
        fontSize = AppType.RowTitle,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp,
    )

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
    activateItem: (PopupMenuItem) -> Unit,
) {
    var activeIndex by remember { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val rowHeightPx = with(LocalDensity.current) { rowHeight.roundToPx() }
    val menuWidthPx = with(LocalDensity.current) { width.roundToPx() }
    val topPaddingPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    // 读屏：菜单展开后把焦点送进第一个可用项，否则 TalkBack 从触发按钮右滑会先遍历页面其余节点，
    // 也不会一进来就停在一项「不可用」上（无课表时首项「切换学期」就是禁用的）。
    val firstEnabledIndex = items.indexOfFirst { it.enabled }
    val firstRowFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstRowFocusRequester.requestFocus() }
    }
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
        // 禁用项不命中：按下不出高亮胶囊、松手不执行动作（HIG menus.md：不响应交互）。
        return i.takeIf { it in items.indices && items[it].enabled } ?: -1
    }

    Box(Modifier.width(width)) {
        // 高亮胶囊画在行背后：行本身不再各铺一层底色，改由这一颗胶囊在行间滑。
        // 颜色必须走 MenuHighlight（半透明暗化 / 提亮），不能拿标签用的 InteractionPale：
        // 那是不透明实灰，压在 60% 的玻璃上等于贴一块灰塑料，blur / lens 的色散全被盖掉。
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
                .background(MenuHighlight),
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
                                    // HIG Selection：与 dock 水滴拖动同构，按住菜单跨到新行轻「嗒」一次；
                                    // next != activeIndex 已按行去重，按下与松手都不震。
                                    AppHaptics.selection(haptic)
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
                            if (hit in items.indices) activateItem(items[hit])
                        },
                        onDragCancel = {
                            activeIndex = -1
                            dampedDragAnimation.release()
                        },
                    )
                },
        ) {
            items.forEachIndexed { index, item ->
                PopupMenuRow(
                    item = item,
                    rowHeight = rowHeight,
                    onActivate = { activateItem(item) },
                    modifier = if (index == firstEnabledIndex) {
                        Modifier.focusRequester(firstRowFocusRequester).focusable()
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

/** 单行菜单项：只排内容，高亮由列表底层的弹簧胶囊负责；点击由容器统一处理。 */
@Composable
private fun PopupMenuRow(
    item: PopupMenuItem,
    rowHeight: Dp,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 不可用项压到二级灰（HIG labels.md：tertiary label 专用于描述不可用项），
    // 与正常项的 TextPrimary 拉开一档，手指按下也不会亮胶囊（indexAt 已过滤）。
    val ink = if (item.enabled) TextPrimary else TextSecondary
    Row(
        modifier = modifier
            .heightIn(min = rowHeight)
            .fillMaxWidth()
            // 只补读屏动作：行本身仍不加 clickable，手指按下 / 拖动与高亮胶囊全由容器手势统一处理。
            // TalkBack 双击时走同一个 activateItem（和松手命中同一收尾）。
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (item.enabled) {
                    onClick(label = "选择") {
                        onActivate()
                        true
                    }
                } else {
                    // 读屏读出「不可用」，而不是给一个点了没反应的按钮。
                    disabled()
                }
                if (item.showCheck) {
                    stateDescription = if (item.checked) "已选中" else "未选中"
                }
            }
            .padding(horizontal = 8.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(
                item.icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (item.enabled) item.iconTint ?: TextSecondary else ink,
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            item.label,
            style = popupMenuLabelStyle(),
            color = ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
