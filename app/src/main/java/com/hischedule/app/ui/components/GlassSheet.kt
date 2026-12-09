package com.hischedule.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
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
    val slidePx = with(LocalDensity.current) { SHEET_SLIDE.toPx() }

    LaunchedEffect(sheet) {
        if (sheet != null) {
            retained = sheet
            // 每次打开都从头播：上一张还没退完就点下一张时，不能从半空接上。
            progress.snapTo(0f)
            progress.animateTo(1f, tween(SHEET_ENTER_MS, easing = FastOutSlowInEasing))
        } else if (retained != null) {
            progress.animateTo(0f, tween(SHEET_EXIT_MS, easing = FastOutSlowInEasing))
            retained = null
        }
    }

    val current = retained ?: return
    // 与弹窗同理：面板打开时重新注册，保证手势返回先关面板而不是退页面。
    key(sheet != null) {
        BackHandler(enabled = sheet != null) { host.dismiss() }
    }

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(SheetScrim)
                // 点遮罩关闭：和无障碍返回键同一条路，都只关面板、不动导航栈。
                .clickable(interactionSource = null, indication = null) { host.dismiss() },
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            CompositionLocalProvider(LocalSheetBackdrop provides backdrop) {
                Box(
                    Modifier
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
    val backdrop = LocalSheetBackdrop.current
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = RoundedCornerShape(SHEET_CORNER)
    val fill = GlassSheetFill

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 左右各留一条缝、底边也浮起来：玻璃卡片是一块「贴上来的板」，
            // 贴死三边就成了一堵墙，也看不出它有厚度。
            .padding(horizontal = SHEET_SIDE_GAP)
            .padding(bottom = navBar + SHEET_BOTTOM_GAP)
            .then(
                if (backdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            // 比 dock（8dp）糊得更狠：面板面积大，轻模糊压不住背后的标题和色块。
                            blur(SHEET_BLUR.toPx())
                        },
                        onDrawSurface = { drawRect(fill) },
                    )
                } else {
                    // 没有采样源时退回实色：至少保证面板是完整可读的一块。
                    Modifier.background(fill, shape)
                },
            )
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = InteractionInk,
        )
        Spacer(Modifier.height(18.dp))
        content()
        // 两个文案都传 null 时不画操作区，但不能让内容直接贴着面板底边：
        // 原来按钮占的那段空间要空出来，最后一行周次离底边才有呼吸感。
        if (cancelText == null && confirmText == null) {
            Spacer(Modifier.height(SHEET_NO_BUTTON_BOTTOM))
        }
        if (cancelText != null || confirmText != null) {
            Spacer(Modifier.height(20.dp))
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
