package com.hischedule.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.theme.GlassSheetFadeFill
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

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
    // 面板实测高度：入场位移按它算（见下面 slidePx）。
    var cardHeight by remember { mutableIntStateOf(0) }
    val fallbackSlidePx = with(LocalDensity.current) { SHEET_SLIDE.toPx() }

    LaunchedEffect(sheet) {
        if (sheet != null) {
            retained = sheet
            // 换一张面板就重新量：上一张是滚轮、这一张是周次网格，高度差得远，
            // 留着旧值会让第一帧按错的高度摆位（或露半个头、或在屏幕外空走）。
            // 清零后这一帧的测量会把真值写回来，绘制时读到的就是它。
            cardHeight = 0
            // 每次打开都从头播：上一张还没退完就点下一张时，不能从半空接上。
            progress.snapTo(0f)
            // 先空出一帧再起动画：这一帧要把面板内容组合、测量完（周次面板是 20~30 颗圆，
            // 每颗 4 条动画 + 一段文字），和动画的首帧挤在同一帧里就会顿一下。
            // 面板此刻整个在屏幕下沿以外，这一帧花在它身上没有人看得见。
            withFrameNanos { }
            if (retained === sheet) {
                progress.animateTo(1f, tween(SHEET_ENTER_MS, easing = FastOutSlowInEasing))
            }
        } else if (retained != null) {
            progress.animateTo(0f, tween(SHEET_EXIT_MS, easing = FastOutSlowInEasing))
            retained = null
        }
    }

    val current = retained ?: return
    // 位移按**实测高度**，不再用固定的 520dp：固定值总比面板本身高一截，面板得先在屏幕外
    // 空走那一段才露头 —— 260ms 的动画里前 60ms 屏幕上什么都不会发生，点下去就成了一记「卡」；
    // 面板比 520dp 更高时又会反过来，进度 0 就已经露出半个脑袋。按实测高度，位移恰好等于
    // 「整块板躲在屏幕下沿之外」（卡片自己的底部 padding 里含导航栏与 8dp 缝隙），
    // 第一帧就开始往上走；首帧还没测量时仍用固定值兜底。
    val slidePx = if (cardHeight > 0) cardHeight.toFloat() else fallbackSlidePx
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
                    drawRect(SheetScrim.copy(alpha = SheetScrim.alpha * progress.value))
                }
                // 点遮罩关闭：和无障碍返回键同一条路，都只关面板、不动导航栈。
                .clickable(interactionSource = null, indication = null) { host.dismiss() },
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            CompositionLocalProvider(LocalSheetBackdrop provides backdrop) {
                Box(
                    Modifier
                        .onSizeChanged { cardHeight = it.height }
                        .graphicsLayer { translationY = (1f - progress.value) * slidePx }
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
 * 「选择要导入的学期」（`scraper/TermSyncSheet`）。那一页为了 WebView 不撕裂退出了整屏
 * 采样（`SuppressGlassRecording`），拿不到 `LocalSheetBackdrop`，于是这里退化成
 * `emptyBackdrop`：**保留库自带的高光、投影和表面填色，只是不折射内容**。
 * 这不是妥协而是唯一可行解——那页背后要么是实色遮罩层、要么是不能被重录的 WebView，
 * 采样「自己所在的录制层」会自引用（见 RoundIconButton 的注释，RenderThread 会 native 崩）。
 *
 * 圆角、左右留缝、离底距离与 [GlassSheet] 完全同源，所以两种调用画出来是同一块板。
 */
@Composable
fun GlassSheetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 宿主里取真实采样源；脱离宿主（导课页 / 预览）时用空采样，玻璃只剩高光与阴影。
    val sheetBackdrop = LocalSheetBackdrop.current
    val fallbackBackdrop = remember { emptyBackdrop() }
    val backdrop = sheetBackdrop ?: fallbackBackdrop
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = RoundedCornerShape(SHEET_CORNER)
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 左右各留一条缝、底边也浮起来：玻璃卡片是一块「贴上来的板」，
            // 贴死三边就成了一堵墙，也看不出它有厚度。
            .padding(horizontal = SHEET_SIDE_GAP)
            .padding(bottom = navBar + SHEET_BOTTOM_GAP)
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
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * 面板本体：标题 + 内容（滚轮 / 说明）+ 可选的文字按钮（取消 / 确定）。
 *
 * 所有选择面板共用这一层壳，各自只往 [content] 里放滚轮——
 * 「取消 / 确定」的位置、字号、离底边的高度因此全 App 一致。
 * 按钮不再铺第二层玻璃：苹果要求避免 glass on glass，嵌套控件用 vibrant 标签表现形状。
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
    // 传 null 连取消也不画：点格子即生效的面板（如「选择周次」）不需要一个「关闭」按钮，
    // 点遮罩 / 手势返回 / 选中某一周都能关掉它。
    cancelText: String? = "取消",
    confirmEnabled: Boolean = true,
    // 确认键是销毁性动作（删除）时给红字：仍是同一枚文字按钮，
    // 只把字色换成 error，不另起一套「红色实心按钮」把面板的质感打断。
    confirmDestructive: Boolean = false,
    onConfirm: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSheetCard(modifier) {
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
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = note,
                style = DialogType.Note,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppSpacing.Md))
        } else {
            Spacer(Modifier.height(AppSpacing.Lg))
        }
        content()
        // 两个文案都传 null 时不画操作区，但不能让内容直接贴着面板底边：
        // 原来按钮占的那段空间要空出来，最后一行周次离底边才有呼吸感。
        if (cancelText == null && confirmText == null) {
            Spacer(Modifier.height(SHEET_NO_BUTTON_BOTTOM))
        }
        if (cancelText != null || confirmText != null) {
            Spacer(Modifier.height(AppSpacing.Xl))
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

/** 面板顶边圆角。比设置卡（20dp）大一档：这是整屏宽的板，圆角小了会显得硬。 */
private val SHEET_CORNER = 32.dp
private val SHEET_SIDE_GAP = 8.dp
private val SHEET_BOTTOM_GAP = 8.dp
/** 没有「取消 / 确定」时，内容下方仍要留的空间：约等于一枚按钮加间距。 */
private val SHEET_NO_BUTTON_BOTTOM = 44.dp
private val SHEET_BLUR = 16.dp

private const val SHEET_ENTER_MS = 260
private const val SHEET_EXIT_MS = 180

/** 入场位移用固定值而不是实测高度：卡片首帧还没测量完，读 size 会从 0 起跳闪一下。 */
private val SHEET_SLIDE = 520.dp
