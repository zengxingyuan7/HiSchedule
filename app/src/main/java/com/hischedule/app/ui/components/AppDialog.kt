package com.hischedule.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hischedule.app.ui.design.MotionScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

/**
 * 对话框宿主：**全局单例**，不挂在 CompositionLocal 上。
 *
 * 理由：自动检查更新的卡片在 MainActivity 里、AppRoot 之外弹出（见 MainActivity 的
 * AutoUpdateCheckEffect），拿不到 AppRoot 提供的 LocalGlassSheetHost。全局单例让
 * 「关于页手动检查」和「冷启动自动检查」两个入口走同一张卡，不需要把状态提到 Activity。
 *
 * 一个宿主同时只画一张：后开的替换先开的，和 GlassSheetHost 的取舍一致。
 */
@Stable
object AppDialogHost {
    var entry by mutableStateOf<Entry?>(null)
        private set

    /**
     * 调用点每次重组都写一次：弹窗里的更新进度、按钮文案都是动态状态，
     * 只在首次 show 时捕获 lambda 会让卡片停在打开那一刻。
     * 新 Entry 实例必然触发覆盖层重组，但入场动画由覆盖层自己的 remember 管，不重播。
     */
    fun show(token: Any, onDismiss: () -> Unit, content: @Composable () -> Unit) {
        entry = Entry(token, onDismiss, content)
    }

    fun dismiss(token: Any? = null) {
        if (token == null || entry?.token === token) entry = null
    }

    class Entry(
        val token: Any,
        val onDismiss: () -> Unit,
        val content: @Composable () -> Unit,
    )
}

/** 覆盖层把真实的页面 backdrop 传进来；预览等无宿主场景取到 null，卡片退回实底。 */
private val LocalDialogBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 全 App 对话框的唯一外壳：只负责把内容注册给 [AppDialogHost]，本身不画任何东西。
 *
 * **为什么不再是 Dialog 窗口**：独立窗口拿不到页面的 GraphicsLayer（跨窗口 `drawLayer`
 * 会崩），只能用 `emptyBackdrop` + 系统窗口模糊——那套方案里 vibrancy 空转，透出来的
 * 是清晰锐利的背景，`0.72` 的底因此比滚轮面板透得多。改成页内覆盖层画在录制层外面后，
 * 卡片用的是和 [GlassSheet] **同一个 backdrop、同一套 vibrancy + blur(16dp)、同一个
 * GlassSheetFill**，质感才真正对齐，而不是靠调 alpha 去猜。
 *
 * 系统对话框的焦点 / 输入法行为这里用不上：弹窗里没有输入框，返回键由覆盖层的
 * BackHandler 接管，点遮罩关闭由覆盖层的全屏 Box 接管。
 *
 * @param buttons 底部操作区。标准「次操作在左、主操作在右」用 [AppConfirmDialog]；
 *        需要自定义按钮时才直接写这一格（RowScope，内部已排好 12dp 间距）。
 * @param content 正文，在标题（和可选副标题）之下、按钮之上，左右留白由外壳统一给。
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = InteractionInk,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    // 身份令牌：条件一撤销，DisposableEffect 只关自己这张，不会误伤后开的另一张。
    val token = remember { Any() }
    SideEffect {
        AppDialogHost.show(token, onDismiss) {
            AppDialogCard(
                title = title,
                buttons = buttons,
                modifier = modifier,
                subtitle = subtitle,
                icon = icon,
                iconTint = iconTint,
                content = content,
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose { AppDialogHost.dismiss(token) }
    }
}

/**
 * 画宿主里当前那张卡片：全屏遮罩 + 居中的玻璃卡片。
 *
 * 必须与页面在同一个 Window、且位于录制层之后——这是能采到真实 backdrop 的前提。
 * 由 AppRoot 在 `GlassSheetOverlay` 旁边调用。
 */
@Composable
fun AppDialogOverlay(backdrop: Backdrop) {
    val entry = AppDialogHost.entry
    // 退场要留一帧快照：entry 一置空，宿主就没内容了，直接 return 会「啪」地消失。
    // 和 GlassSheetOverlay 同一套做法——先记住最后一张，把淡出播完再真正丢掉。
    var retained by remember { mutableStateOf<AppDialogHost.Entry?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(entry) {
        if (entry != null) {
            retained = entry
            progress.snapTo(0f)
            progress.animateTo(1f, tween(MotionScale.of(APP_DIALOG_ENTER_MS)))
        } else if (retained != null) {
            progress.animateTo(0f, tween(MotionScale.of(APP_DIALOG_EXIT_MS)))
            retained = null
        }
    }

    // enabled 跟着真实状态 entry 走，不跟着退场快照：动画期间返回键已经不关弹窗了。
    // 必须在「弹窗从无到有」时重新注册：NavHost / 二级页自己的 BackHandler 可能在
    // 首次组合之后才注册，排在它前面的话，手势返回会先退页面而不是关弹窗。
    // key 变化会让这条 BackHandler 先移除再重新添加，从而成为最后注册、优先级最高的一条。
    key(entry != null) {
        BackHandler(enabled = entry != null) { entry?.onDismiss?.invoke() }
    }
    val current = retained ?: return

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(DialogScrim)
                // 点卡片外面关掉，和面板遮罩同一条路（都走调用点的 onDismiss）。
                .clickable(interactionSource = null, indication = null) {
                    if (entry != null) current.onDismiss()
                },
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = progress.value
                    val scale = 0.94f + 0.06f * progress.value
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalDialogBackdrop provides backdrop) {
                current.content()
            }
        }
    }
}

/**
 * 卡片本体。材质配方逐项对齐 [GlassSheet]：真实 backdrop + vibrancy + blur(16dp) +
 * [GlassSheetFill]，只有圆角小一档（28 vs 32）、位置居中（面板贴底）。
 */
@Composable
private fun AppDialogCard(
    title: String,
    buttons: @Composable RowScope.() -> Unit,
    modifier: Modifier,
    subtitle: String?,
    icon: ImageVector?,
    iconTint: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 入场 / 退场动画统一由覆盖层持有（它才能在 entry 置空后继续播完退场），
    // 卡片这里只负责画自己，不再自己记一份 progress。
    val shape = RoundedCornerShape(DialogCorner)
    // 对话框比底部面板小，四周压着的都是页面正文：0.72 的表面色 + blur(16dp) 之后，
    // 背后的大字标题仍然读得出来（切换账号弹窗正压在「学校 / 学号 / 密码」三行上），
    // 看着像内容糊在一起。苹果的 alert 用 thick 档——照样 blur + vibrancy，只是表面更实，
    // 所以这里单独抬到 0.92：仍有 blur + vibrancy 的透色和边缘高光，但背后的正文读不出来了。
    // `GlassSheet` 的大面板（贴底、离内容远）仍保持 0.72。
    val fill = rememberUpdatedState(GlassSheetFill.copy(alpha = 0.92f))
    val backdrop = LocalDialogBackdrop.current

    Box(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .widthIn(max = DialogMaxWidth)
            .fillMaxWidth()
            .then(
                if (backdrop != null) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(DialogBackdropBlur.toPx())
                        },
                        onDrawSurface = { drawRect(fill.value) },
                    )
                } else {
                    Modifier.background(fill.value, shape)
                },
            )
            // 卡片自己吃掉点击：否则点到留白会穿透到遮罩把对话框关掉。
            .clickable(interactionSource = null, indication = null) {},
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(DialogIconSize),
                )
                Spacer(Modifier.height(10.dp))
            }
            Text(
                text = title,
                // 弹窗标题与说明的字号/间距统一在 [DialogType] 里，和底部面板同一档。
                style = DialogType.Title,
                fontWeight = FontWeight.SemiBold,
                color = InteractionInk,
                textAlign = TextAlign.Center,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = subtitle,
                    style = DialogType.Note,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(AppSpacing.Md))
            } else {
                // 没有说明时，标题与正文之间留一档 16dp，和「标题 + 说明 + 正文」读起来同宽。
                Spacer(Modifier.height(AppSpacing.Lg))
            }
            content()
            Spacer(Modifier.height(AppSpacing.Xl))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                buttons()
            }
        }
    }
}

/**
 * 标准两按钮形态：次要操作在左、主要操作在右，两颗都是 [TextActionButton] 文字按钮。
 *
 * 全 App 的删除确认、撞课提醒、课表已存在、开学日期提醒、更新提示都走这里，
 * 圆角、留白、按钮顺序和高度不会再各自漂移。主按钮只把文字染成 error 表示销毁性动作，
 * 不做红色实心块。卡片本身已经是玻璃，按苹果「避免玻璃叠玻璃」的要求，嵌套控件退成
 * vibrant 文字标签，不铺第二层材质。
 *
 * @param primaryEnabled / secondaryEnabled 下载中等场景用：按钮还在原位、只是点不动，
 *        文案照常显示，不会让操作区突然少一颗而左右跳动。
 */
@Composable
fun AppConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = InteractionInk,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    destructive: Boolean = false,
    primaryEnabled: Boolean = true,
    secondaryEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    AppDialog(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
        subtitle = subtitle,
        icon = icon,
        iconTint = iconTint,
        content = content,
        buttons = {
            if (secondaryLabel != null) {
                TextActionButton(
                    text = secondaryLabel,
                    onClick = onSecondary,
                    enabled = secondaryEnabled,
                    contentColor = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            TextActionButton(
                text = primaryLabel,
                onClick = onPrimary,
                enabled = primaryEnabled,
                contentColor = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    InteractionInk
                },
                emphasized = true,
                modifier = Modifier.weight(1f),
            )
        },
    )
}

/** 遮罩浓度：和底部面板的 SheetScrim 同一个值——先压住页面，玻璃再透出糊过的色团。 */
private val DialogScrim = Color.Black.copy(alpha = 0.18f)

/** 比设置卡（20dp）大、比底部面板（32dp）小一档——它四周都留白，不必那么圆。 */
private val DialogCorner = 28.dp

/** 与面板完全相同的模糊半径：质感对齐的关键，不要单独调小。 */
private val DialogBackdropBlur = 16.dp

private val DialogIconSize = 26.dp
private val DialogMaxWidth = 360.dp

/** 入场 160ms、退场 150ms：退场略快一点，关掉时不拖沓。 */
private const val APP_DIALOG_ENTER_MS = 160
private const val APP_DIALOG_EXIT_MS = 150
