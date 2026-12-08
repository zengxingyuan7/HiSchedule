package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import android.view.View
import android.view.Window
import android.view.WindowManager
import com.hischedule.app.ui.theme.GlassContainer
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

/**
 * 居中的玻璃提示卡：可选图标 + 标题 + 说明 + 两枚玻璃胶囊按钮。
 *
 * 它是全 App 所有「提示 / 确认」弹窗的唯一实现，删除确认、撞课提醒、课表已存在、
 * 发现新版本都走这一张，圆角、留白、按钮顺序不会再各自漂移。
 *
 * **为什么不是底部面板那种「页面内覆盖层」**：提示卡必须盖住整屏、并且要能被系统
 * 当作对话框处理（焦点、输入法、返回键）。它因此跑在自己的 Dialog 窗口里，
 * 而 Dialog 是独立 Window，`LayerBackdrop` 采不到页面的 GraphicsLayer
 * （跨窗口 drawLayer 会崩），所以这里改用**窗口级背景模糊**：
 * `Window.setBackgroundBlurRadius` 由系统把这张窗口背后的内容糊开，
 * 卡片再铺一层半透明底色——结果和底部面板是同一观感，只是模糊由系统代劳。
 * 本项目 minSdk 是 31，这套 API 正好从 31 起可用；个别设备关掉了模糊时
 * 会静默退回「只透不糊」，卡片仍有底色兜着，不会糊成一片透明。
 *
 * @param destructive 主按钮是不是销毁性动作（删除）：只把字染成 error，
 *        仍是同一颗玻璃胶囊，不做红色实心块。
 */
@Composable
fun GlassDialog(
    title: String,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = InteractionInk,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // 窗口级模糊要在对话框自己的窗口里设置，所以这一步必须写在 Dialog 的内容里。
        DialogWindowBlur()
        // 卡片入场：对话框窗口是「啪」地出现的，卡片再自己淡入 + 微放大一点，
        // 才不会像一张硬贴上去的白板。退场由系统收窗口，这里不做。
        var entered by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { entered = true }
        val progress by animateFloatAsState(
            targetValue = if (entered) 1f else 0f,
            animationSpec = tween(160),
            label = "glassDialogEnter",
        )
        val shape = RoundedCornerShape(DialogCorner)
        // 底色先在组合里取好：DialogFill 是 @Composable 值，绘制回调里取会编译不过。
        val fill = DialogFill

        Box(
            modifier = Modifier
                .fillMaxSize()
                // 点卡片外面关掉：Dialog 自己的「点外部关闭」在整屏内容下没有边界可判，
                // 所以由这层铺满的 Box 接管，和系统对话框的行为一致。
                .clickable(interactionSource = null, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .graphicsLayer {
                        alpha = progress
                        val scale = 0.94f + 0.06f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    .padding(horizontal = 32.dp)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .drawBackdrop(
                        // 采样源为空：模糊交给窗口（见上），这里只要那块玻璃的表面、
                        // 高光和阴影——和顶栏胶囊、底部胶囊同一个取舍。
                        backdrop = emptyBackdrop(),
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(8.dp.toPx())
                        },
                        onDrawSurface = { drawRect(fill) },
                    )
                    // 卡片自己吃掉点击：否则点在卡片的留白处会穿透到外层、把对话框关掉。
                    .clickable(interactionSource = null, indication = null) {}
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(9.dp))
                content()
                Spacer(Modifier.height(20.dp))
                // 顺序固定「次操作在左、主操作在右」，和底部面板那两颗一致。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (secondaryLabel != null) {
                        LiquidActionButton(
                            text = secondaryLabel,
                            onClick = onSecondary,
                            surfaceColor = GlassContainer,
                            contentColor = TextSecondary,
                            modifier = Modifier.weight(1f).height(DialogButtonHeight),
                        )
                    }
                    LiquidActionButton(
                        text = primaryLabel,
                        onClick = onPrimary,
                        surfaceColor = GlassContainer,
                        contentColor = if (destructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            InteractionInk
                        },
                        modifier = Modifier.weight(1f).height(DialogButtonHeight),
                    )
                }
            }
        }
    }
}

/**
 * 让对话框窗口把背后的内容糊开。
 *
 * 必须在 Dialog 的内容里调用：`LocalView.current` 这时才指向对话框窗口里的那个 View，
 * 它的 parent 链上挂着实现 [DialogWindowProvider] 的 wrapper，能拿到 Window。
 * 拿不到（预览、宿主换实现）就什么都不做，退回「只透不糊」。
 */
@Composable
private fun DialogWindowBlur() {
    val view = LocalView.current
    val radius = with(LocalDensity.current) { DialogWindowBlurRadius.toPx() }.toInt()
    SideEffect {
        val window = view.dialogWindow() ?: return@SideEffect
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.setBackgroundBlurRadius(radius)
    }
}

/**
 * 顺着 parent 链找对话框窗口：不同版本的 Compose 里，实现 [DialogWindowProvider]
 * 的那一层可能是 `LocalView` 自己（DialogLayout 就是根 ComposeView），也可能是它的父 View，
 * 所以两边都试，别赌其中一种。
 */
private fun View.dialogWindow(): Window? {
    (this as? DialogWindowProvider)?.let { return it.window }
    var parent = this.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) return parent.window
        parent = parent.parent
    }
    return null
}

/** 卡片圆角：比设置卡（20dp）大、比底部面板（32dp）小一档——它四周都留白，不必那么圆。 */
private val DialogCorner = 28.dp

/** 卡片底色：与底部面板同源（0xFAFAFA / 0x121212），略透一点让窗口模糊透上来。 */
private val DialogFill: Color
    @Composable get() = GlassSheetFill.copy(alpha = 0.66f)

/** 按钮高度与底部面板齐平，两颗弹窗的按钮不会一大一小。 */
private val DialogButtonHeight = 52.dp

/** 窗口背后的模糊半径：够把字迹化开，又不至于糊成一团色斑。 */
private val DialogWindowBlurRadius = 20.dp
