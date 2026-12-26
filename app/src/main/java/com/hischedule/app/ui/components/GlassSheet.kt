package com.hischedule.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppLayout
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.LocalAppWindowHeight
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.theme.GlassSheetFadeFill
import com.hischedule.app.ui.theme.GlassEdge
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 底部玻璃面板的宿主。
 *
 * **面板不能就地渲染在调用点上**，必须从这个宿主里画出来，原因只有一个：
 * 玻璃要采样「面板背后那片页面」，而页面内容是被 `layerBackdrop` 录进一张 GraphicsLayer 的。
 * 如果面板自己也画在那张层的子树里，采样就变成「录到一半去读自己」——
 * 轻则读到空白、重则 RenderThread 直接崩（见 RoundIconButton 里关于自引用的注释）。
 * 所以面板统一由 AppRoot 在录制层**外面**的那一层画，其它页面只负责 [show] 一个内容进来。
 *
 * 副作用是「面板状态不再天然绑定页面」：用户在面板开着时离开该页，面板不会自己消失。
 * 这类临时面板都由用户主动取消，实际走不到；真需要时调用方自己在 `onDispose` 里 [dismiss]。
 */
@Stable
class GlassSheetHost {

    internal var sheet by mutableStateOf<Entry?>(null)
        private set

    /** 打开一个面板。同一个宿主同时只存在一个，后开的替换先开的。 */
    fun show(entry: Entry) {
        sheet = entry
    }

    /**
     * 打开一个面板（简写）：内容自己持状态、自己调 `close`。
     *
     * 只能在**事件回调**里调（onClick 等），不要在组合期调：那会在组合中写状态，
     * 触发一次多余的重新组合。
     */
    fun show(content: @Composable (close: () -> Unit) -> Unit) {
        sheet = Entry(content)
    }

    fun dismiss() {
        sheet = null
    }

    /**
     * 一个面板的内容。`close` 由宿主提供：取消、点遮罩、返回键都走到它。
     *
     * 内容自己持有滚轮状态、自己调 [close]，所以每张面板都是「打开即初始化、关掉即丢弃」
     * 的一次性对象，不需要外部替它保存中间值。
     */
    @Immutable
    class Entry(val content: @Composable (close: () -> Unit) -> Unit)
}

/** 没有宿主时（预览、单页测试）取到 null，调用点据此跳过打开面板即可。 */
val LocalGlassSheetHost = compositionLocalOf<GlassSheetHost?> { null }

/** 面板内部的采样源，由 [GlassSheetOverlay] 填。 */
private val LocalSheetBackdrop = compositionLocalOf<Backdrop?> { null }

/** 面板的下拉关闭控制器，由 [GlassSheetOverlay] 填；脱离宿主的卡片（导课页）取到 null。 */
private val LocalSheetDrag = compositionLocalOf<SheetDragController?> { null }

/**
 * 下拉关闭的状态机（H2-b，2026-12-22，路线 A 押 iOS 语义）。
 *
 * 只挂在两块地方：卡片顶部的抓柄 + [GlassSheet] 的标题 / 说明区（非滚动头部）。
 * 面板内容里的滚轮 / 周次网格 / 列表滚动一律不接，避免抢它们的竖向手势。
 *
 * 拖动只改 [MutableFloatState] 的 `dragOffset`，由 overlay 的 `graphicsLayer` /
 * `drawBehind` 在绘制期读取——拖拽全程不触发一次重组。
 */
@Stable
private class SheetDragController(
    private val dragOffset: MutableFloatState,
    private val heightPx: () -> Float,
    private val scope: CoroutineScope,
    private val minDismissPx: Float,
    private val flingVelocityPx: Float,
    private val isActive: () -> Boolean,
    private val onDismiss: () -> Unit,
    private val onDismissHaptic: () -> Unit,
) {
    private var settleJob: Job? = null

    fun dragBy(dy: Float) {
        if (!isActive()) return
        settleJob?.cancel()
        val height = heightPx().takeIf { it > 0f } ?: return
        dragOffset.floatValue = (dragOffset.floatValue + dy).coerceIn(0f, height)
    }

    /**
     * 松手：拖过「面板高度 30% 或至少 56dp」或向下快甩（≥800dp/s）就关，
     * 否则弹回原位（[MotionScale] 关动画时瞬时归零）。
     */
    fun settle(velocityPx: Float) {
        if (!isActive()) return
        settleJob?.cancel()
        val height = heightPx()
        val threshold = maxOf(height * SHEET_DRAG_DISMISS_FRACTION, minDismissPx)
        if (dragOffset.floatValue >= threshold || velocityPx >= flingVelocityPx) {
            // HIG Impact：松手越过阈值、面板确实要离开时补一记轻反馈；
            // 拖动过程与未越阈值弹回都不震，避免高频打扰。
            onDismissHaptic()
            // 退场交给 overlay 的退出动画收尾：progress 1→0 与 dragOffset→0 同时走，
            // 卡片从手指松开处继续滑出屏幕，不回跳。
            onDismiss()
        } else {
            animateBack()
        }
    }

    fun cancelDrag() {
        if (!isActive()) return
        settleJob?.cancel()
        animateBack()
    }

    private fun animateBack() {
        settleJob = scope.launch {
            animate(
                initialValue = dragOffset.floatValue,
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = MotionScale.of(SHEET_SETTLE_MS),
                    easing = FastOutSlowInEasing,
                ),
            ) { value, _ ->
                dragOffset.floatValue = value
            }
        }
    }
}

/** 遮罩浓度：够压住页面，又不抢面板本身的对比度。 */
private val SheetScrim = Color.Black.copy(alpha = 0.18f)

/**
 * 画出宿主里当前那张面板：半透明遮罩 + 从底部升起的玻璃卡片。
 *
 * 必须与页面在同一个 Window 里，且位于录制层之后：跨窗口（Dialog / Popup）
 * 拿不到 GraphicsLayer，`drawLayer` 画出来是空的。
 */
@Composable
fun GlassSheetOverlay(
    host: GlassSheetHost,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val sheet = host.sheet
    // 退场动画期间内容已经被置空，留一份快照把它画完，不然会「啪」地消失。
    var retained by remember { mutableStateOf<GlassSheetHost.Entry?>(null) }
    val progress = remember { Animatable(0f) }
    // 面板实测高度：位移按它算（见下面 slidePx）。只给 graphicsLayer 读，
    // 不摆在组合期：换面板清零、量到新高度都不该让整张面板跟着重组一次。
    val cardHeightPx = remember { mutableFloatStateOf(0f) }
    val fallbackSlidePx = with(LocalDensity.current) { SHEET_SLIDE.toPx() }
    // 手指下拉的位移（px）。和 progress 分开存：progress 只管入场 / 退场，拖拽直接改这个值；
    // 松手回弹、退场收尾各自 animate 回 0。
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val dragScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val dismissHaptic by rememberUpdatedState({ AppHaptics.impact(haptic) })
    val dragController = remember(host, dragScope, density) {
        SheetDragController(
            dragOffset = dragOffset,
            heightPx = {
                if (cardHeightPx.floatValue > 0f) cardHeightPx.floatValue else fallbackSlidePx
            },
            scope = dragScope,
            minDismissPx = with(density) { SHEET_DRAG_MIN_DISMISS.toPx() },
            flingVelocityPx = with(density) { SHEET_DRAG_FLING_VELOCITY.toPx() },
            // 退场动画期间卡片还在画（retained 快照），但不再接受新的拖拽。
            isActive = { host.sheet != null },
            onDismiss = { host.dismiss() },
            onDismissHaptic = { dismissHaptic() },
        )
    }

    // 点下去的这一帧就画 `sheet` 自己，不再等「先把 retained 写上、下一帧再组合内容」：
    // 早先靠 `withFrameNanos {}` 空掉的那一帧，是拿「用户点下去没反应」换来的；
    // 现在内容在状态落下的那一帧就组合、测量、画到屏幕下沿以外，动画的首次取值
    // 自然落到下一帧，两件重活仍然不挤同一帧，却少等了一整帧。
    val current = sheet ?: retained

    LaunchedEffect(sheet) {
        if (sheet != null) {
            // 留快照给退场用。此刻画的就是 sheet 本身，这次写入不会换内容、也不会重组这一层
            //（当前这轮组合是在 `sheet != null` 分支短路掉 retained 的，没订阅它）。
            retained = sheet
            cardHeightPx.floatValue = 0f
            dragOffset.floatValue = 0f
            // 每次打开都从头播：上一张还没退完就点下一张时，不能从半空接上。
            progress.snapTo(0f)
            progress.animateTo(1f, tween(SHEET_ENTER_MS, easing = FastOutSlowInEasing))
        } else if (retained != null) {
            // 退场时 dragOffset 与 progress 同时往终点走：卡片从松手 / 手指离开的位置
            // 一路滑到屏幕下沿之外，不会先跳回原位再退出（全程单调向下）。
            val dragStart = dragOffset.floatValue
            coroutineScope {
                launch {
                    progress.animateTo(0f, tween(SHEET_EXIT_MS, easing = FastOutSlowInEasing))
                }
                if (dragStart > 0f) {
                    launch {
                        animate(
                            initialValue = dragStart,
                            targetValue = 0f,
                            animationSpec = tween(SHEET_EXIT_MS, easing = FastOutSlowInEasing),
                        ) { value, _ ->
                            dragOffset.floatValue = value
                        }
                    }
                }
            }
            retained = null
        }
    }

    if (current == null) return
    // 位移按**实测高度**，不再用固定的 520dp：固定值总比面板本身高一截，面板得先在屏幕外
    // 空走那一段才露头；面板比 520dp 更高时又会反过来，进度 0 就已经露出半个脑袋。
    // 按实测高度，位移恰好等于「整块板躲在屏幕下沿之外」（卡片自己的底部 padding 里含
    // 导航栏与 8dp 缝隙），第一帧就开始往上走；首帧还没测量时仍用固定值兜底。
    // 与弹窗同理：面板打开时重新注册，保证手势返回先关面板而不是退页面。
    key(sheet != null) {
        BackHandler(enabled = sheet != null) { host.dismiss() }
    }

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                // 遮罩浓度直接在绘制期写进颜色，不用 `graphicsLayer { alpha }`：
                // 那会给整屏建一张离屏层并每帧清一次，只为让一层纯色变淡，白白占一次全屏带宽。
                .drawBehind {
                    // 下拉时遮罩跟着变淡：拖到整块面板高度就完全透明，与按钮拖出一致。
                    val height = if (cardHeightPx.floatValue > 0f) {
                        cardHeightPx.floatValue
                    } else {
                        fallbackSlidePx
                    }
                    val draggedFraction = (dragOffset.floatValue / height).coerceIn(0f, 1f)
                    val visible = (progress.value - draggedFraction).coerceIn(0f, 1f)
                    drawRect(SheetScrim.copy(alpha = SheetScrim.alpha * visible))
                }
                // 点遮罩关闭：和无障碍返回键同一条路，都只关面板、不动导航栈。
                .clickable(interactionSource = null, indication = null) { host.dismiss() },
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            CompositionLocalProvider(
                LocalSheetBackdrop provides backdrop,
                LocalSheetDrag provides dragController,
            ) {
                Box(
                    Modifier
                        .onSizeChanged { cardHeightPx.floatValue = it.height.toFloat() }
                        // 高度与进度都在图层块里读：位移只改图层属性，整个入场不触发一次重组。
                        .graphicsLayer {
                            val slidePx = if (cardHeightPx.floatValue > 0f) {
                                cardHeightPx.floatValue
                            } else {
                                fallbackSlidePx
                            }
                            // 入场按 progress 滑入；下拉关闭再叠加手指位移（松手后由动画收回 / 完成退场）。
                            translationY = (1f - progress.value) * slidePx + dragOffset.floatValue
                        }
                        // 卡片自己吃掉点击：否则点在面板空白处会穿透到遮罩上，面板当场关掉。
                        .clickable(interactionSource = null, indication = null) {},
                ) {
                    current.content { host.dismiss() }
                }
            }
        }
    }
}

/**
 * 玻璃面板的**卡片本体**：只有材质、圆角和外边距，不含标题与按钮。
 *
 * 拆出来是为了给「不是从玻璃宿主里弹出来」的面板复用同一块玻璃 —— 比如导课页的
 * 「选择要导入的学期」（`scraper/TermSyncSheet`）。脱离宿主拿不到 `LocalSheetBackdrop`，
 * 这里退化成 `emptyBackdrop`：**保留库自带的高光、投影和表面填色，只是不折射内容**。
 *
 * 两种形态（[connectedToBottom] 切换）：
 * - 悬浮卡（默认）：四周留缝、离底 8dp——「贴上来的板」，选择面板用这一档；
 * - 贴底 sheet（[connectedToBottom]）：左右与底边零留缝、只圆上角、顶部带抓柄——
 *   内容「连接屏幕底部」的详情 / 大面板用这一档（iOS `sheets.md › Mobile`：
 *   grabber 属于贴底可拖的面板）。
 *
 * 圆角、留缝与 [GlassSheet] 完全同源，两种调用画出来是同一块板。
 *
 * @param connectedToBottom true = 贴底 sheet：零留缝、只圆上角、自带抓柄。
 *   抓柄区（含标题 / 说明等非滚动头部，见 [GlassSheet]）接 [LocalSheetDrag] 下拉关闭。
 */
@Composable
fun GlassSheetCard(
    modifier: Modifier = Modifier,
    connectedToBottom: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 宿主里取真实采样源；脱离宿主（导课页 / 预览）时用空采样，玻璃只剩高光与阴影。
    val sheetBackdrop = LocalSheetBackdrop.current
    val fallbackBackdrop = remember { emptyBackdrop() }
    val backdrop = sheetBackdrop ?: fallbackBackdrop
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 贴底 sheet 只圆上角：底部连接屏幕，下缘没有「缝」也没有圆角。
    // L0 浮起功能层走连续曲率 32dp，与菜单 / 弹窗同曲线体系。
    val shape = AppRadius.sheet(connectedToBottom)
    // 表面色必须在**绘制阶段**读：`onDrawSurface` 只在重绘时被调用，重组不会让绘制节点
    // 失效（同 GlassDock 的坑）。闭包捕获常量的话，面板开着时切深浅会停在旧色上。
    //
    // 空采样（导课页）那一档没有模糊、没有折射，0.72 的白等于「把背后的字透出来」：
    // 实测能看见网页遮罩上的「正在连接教务…」压在面板中间。这种场景把表面压实到 0.96，
    // 只留高光与投影——玻璃该挡住的背景由它自己挡住。有采样源时仍用 0.72，
    // 靠 vibrancy + blur 出材质，别也压成实底白卡。
    val surface = rememberUpdatedState(
        if (sheetBackdrop == null) GlassSheetFadeFill else GlassSheetFill,
    )
    // 高光细边：深色白 14%，浅色透明（不画边，浅色外观保持不变）。
    val glassEdge = GlassEdge

    // 最大高度：横屏高度只有 360dp 上下，长面板不限高会顶出屏幕上沿；超过时由内容自己
    // 纵向滚动（见 CourseDetailContent）。竖屏内容高度低于上限，观感与改动前一致。
    // 高度读根布局实测值（LocalAppWindowHeight）：旋转不重建 Activity 时 LocalConfiguration
    // 是启动时的旧值，不能拿来限高。
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxCardHeight: Dp =
        (LocalAppWindowHeight.current - statusTop - AppLayout.SheetTopGap).coerceAtLeast(0.dp)

    Box(
        modifier = modifier
            // 宽屏限宽 640dp 居中贴底（竖屏 < 640dp 不生效）。
            .widthIn(max = AppLayout.SheetMaxWidth)
            .fillMaxWidth()
            .heightIn(max = maxCardHeight)
            // 悬浮卡：左右各留一条缝、底边也浮起来；贴底 sheet 零留缝、直接连到屏幕底。
            .then(
                if (connectedToBottom) Modifier
                else Modifier
                    .padding(horizontal = SHEET_SIDE_GAP)
                    .padding(bottom = navBar + SHEET_BOTTOM_GAP),
            )
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    // 比 dock（8dp）糊得更狠：面板面积大，轻模糊压不住背后的标题和色块。
                    blur(SHEET_BLUR.toPx())
                },
                onDrawSurface = { drawRect(surface.value) },
            )
            .then(
                if (glassEdge != Color.Transparent) Modifier.border(1.dp, glassEdge, shape)
                else Modifier,
            ),
    ) {
        // 矮窗（手机横屏）收紧上下留白：配合滚轮行高收紧，标题 + 滚轮 + 按钮才放得进一屏。
        val compact = LocalAppWindowHeight.current < AppLayout.CompactSheetHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .then(
                    if (connectedToBottom) Modifier.padding(bottom = navBar + SHEET_CONNECTED_BOTTOM)
                    else Modifier.padding(
                        top = if (compact) 14.dp else 22.dp,
                        bottom = if (compact) 12.dp else 20.dp,
                    ),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        // 悬浮卡不画抓柄（iOS 的 grabber 只属于贴底多档位的面板）；
        // 贴底 sheet 自带抓柄，抓柄区同时是下拉关闭的手势区。
        if (connectedToBottom) {
            SheetGrabber()
        }
    }
}

/**
 * 贴底 sheet 顶部的抓柄：36×5dp 胶囊，水平居中，距顶 [SHEET_GRABBER_TOP]。
 *
 * 命中区 96×44dp（大于 HIG 移动端 44pt 的最小命中），比胶囊本身大一圈——
 * 这是面板上第一颗被摸到的控件，手感优先。整块命中区都接 [LocalSheetDrag]
 * 下拉关闭；无宿主（预览 / 脱离宿主的卡片）时取到 null，只画不接手势。
 *
 * 读屏语义：一个「关闭」的 Button（和系统返回、点遮罩同一条 [GlassSheetHost.dismiss]），
 * 不再让 VoiceOver / TalkBack 用户对着一条 5dp 的胶囊猜。
 */
@Composable
private fun SheetGrabber() {
    val drag = LocalSheetDrag.current
    val currentDrag = rememberUpdatedState(drag)
    val dragState = rememberDraggableState { delta -> currentDrag.value?.dragBy(delta) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SheetGrabberHit)
            .then(
                if (drag != null) {
                    Modifier.draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> currentDrag.value?.settle(velocity) },
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(top = SHEET_GRABBER_TOP)
                .size(width = SheetGrabberW, height = SheetGrabberH)
                .clip(RoundedCornerShape(SheetGrabberH / 2))
                .background(SheetGrabberInk),
        )
    }
}

/** 抓柄胶囊：36×5dp，距顶 8dp；命中区拉到 96×44dp。 */
private val SheetGrabberW = 36.dp
private val SheetGrabberH = 5.dp
private val SHEET_GRABBER_TOP = 8.dp
private val SheetGrabberHit = 44.dp

/** 抓柄颜色：半透明墨色——玻璃上不画实色块，跟随深浅色自动翻转。 */
private val SheetGrabberInk
    @Composable get() = TextPrimary.copy(alpha = 0.35f)

/**
 * 面板本体：标题 + 内容（滚轮 / 说明）+ 可选的文字按钮（取消 / 确定）。
 *
 * 所有选择面板共用这一层壳，各自只往 [content] 里放滚轮——
 * 「取消 / 确定」的位置、字号、离底边的高度因此全 App 一致。
 * 按钮不再铺第二层玻璃：苹果要求避免 glass on glass，嵌套控件用 vibrant 标签表现形状。
 *
 * 悬浮卡（默认）形态；要贴底 sheet（零留缝 + 抓柄）传 [connectedToBottom] = true。
 */
@Composable
fun GlassSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    // 标题下面那句灰说明。原来每张面板都在 content 里自己写一段
    // 「bodySmall/bodyMedium + TextSecondary + Center + fillMaxWidth」，
    // 字号在 13 / 14sp 之间漂、和标题的间距 6 / 12dp 也不一致。
    // 收进外壳后：标题下 6dp、说明与内容之间 12dp，全 App 只有这一种长相。
    note: String? = null,
    // 传 null 表示这张面板没有「确认」这一步（点内容即生效，比如周次网格）：
    // 只画一颗居中的「关闭」，而不是硬塞一个没有语义的确定键。
    confirmText: String? = "确定",
    // 传 null 表示这张面板不画取消键；只剩确认键时它自动居中占满整行。
    cancelText: String? = "取消",
    confirmEnabled: Boolean = true,
    // 确认键是销毁性动作（删除）时给红字：仍是同一枚文字按钮，
    // 只把字色换成 error，不另起一套「红色实心按钮」把面板的质感打断。
    confirmDestructive: Boolean = false,
    // 贴底 sheet 形态：零留缝、只圆上角、自带抓柄（课程详情用这一档）。
    connectedToBottom: Boolean = false,
    onConfirm: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSheetCard(modifier, connectedToBottom) {
        // 矮窗（手机横屏）收紧标题 / 说明 / 按钮之间的留白，把高度让给滚轮与按钮。
        val compact = LocalAppWindowHeight.current < AppLayout.CompactSheetHeight
        val drag = LocalSheetDrag.current
        val currentDrag = rememberUpdatedState(drag)
        val headerDragState = rememberDraggableState { delta -> currentDrag.value?.dragBy(delta) }
        val headerDragModifier = if (drag != null) {
            Modifier.draggable(
                state = headerDragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity -> currentDrag.value?.settle(velocity) },
            )
        } else {
            Modifier
        }
        // 标题 + 说明区（非滚动头部）接住下拉关闭；内容区里的滚轮 / 网格 / 列表不接。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                // 与居中弹窗同一档标题（[DialogType]）：原来这里用 titleLarge 22sp，
                // 同一个确认动作在屏幕中间和贴在底部字不一样大。
                style = DialogType.Title,
                fontWeight = FontWeight.SemiBold,
                color = InteractionInk,
                // 删除确认的标题是一整句（「删除「第1学期」？」），窄屏会折两行；
                // 不给居中时短行靠左，和上面的说明、下面的按钮不在一条中轴上。
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (note != null) {
                Spacer(Modifier.height(if (compact) 4.dp else AppSpacing.Sm))
                Text(
                    text = note,
                    style = DialogType.Note,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (note != null) {
            Spacer(Modifier.height(if (compact) 10.dp else AppSpacing.Md))
        } else {
            Spacer(Modifier.height(if (compact) 10.dp else AppSpacing.Lg))
        }
        val hasActions = cancelText != null || confirmText != null
        if (hasActions) {
            // 内容区可伸缩 + 可滚：矮窗 / 大字号下面板被 GlassSheetCard 限高时，先压缩内容区，
            // 底部「取消 / 确定」始终留在面板里（以前 Column 顺序测量，内容一高按钮就被挤成 0 高）。
            // 没有按钮的面板（课程详情）自己管理滚动与 weight，保持原样直出。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                content()
            }
        } else {
            content()
        }
        if (hasActions) {
            Spacer(Modifier.height(if (compact) 12.dp else AppSpacing.Xl))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 面板已经是玻璃，里面不再叠第二层材质：按钮退成 vibrant 文字标签，
                // 主次靠字重和颜色区分，反馈靠按下透明度 + 轻触感（见 TextActionButton）。
                if (cancelText != null) {
                    TextActionButton(
                        text = cancelText,
                        onClick = onDismiss,
                        contentColor = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (confirmText != null) {
                    TextActionButton(
                        text = confirmText,
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        contentColor = if (confirmDestructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            InteractionInk
                        },
                        emphasized = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private val SHEET_SIDE_GAP = 8.dp
private val SHEET_BOTTOM_GAP = 8.dp

/** 贴底 sheet 的内容离屏幕底边（含手势条）再留 16dp：内容不压到屏幕最下沿。 */
private val SHEET_CONNECTED_BOTTOM = 16.dp
private val SHEET_BLUR = 16.dp

private const val SHEET_ENTER_MS = 260
private const val SHEET_EXIT_MS = 180

/** 首帧还没量到实测高度时的兜底位移（量到后立刻按实测高度算）。 */
private val SHEET_SLIDE = 520.dp

/** 松手即关：下拉超过面板高度 30%，且不少于 56dp；或向下快甩 ≥800dp/s。 */
private const val SHEET_DRAG_DISMISS_FRACTION = 0.30f
private val SHEET_DRAG_MIN_DISMISS = 56.dp
private val SHEET_DRAG_FLING_VELOCITY = 800.dp

/** 未过阈值松手 / 取消拖拽时回弹到原位的时长（走 [MotionScale.of]）。 */
private const val SHEET_SETTLE_MS = 220
