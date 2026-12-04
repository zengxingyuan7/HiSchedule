package com.hischedule.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.hischedule.app.glass.inspectDragGestures
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.flow.first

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

/**
 * 通用弹出菜单：白底圆角浮层 + 从触发点缩放扩散的进出动画 + 拖动跟随的高亮胶囊。
 *
 * - 动画：从右上角（触发按钮处）scaleX/scaleY 0→1 + 淡入，退出反向收拢；
 *   阴影固定不随动画变化，避免逐帧重算 blur 导致闪烁。
 * - 关闭：点外部或点条目都先播收起动画，动画真正收敛到 0 才移除 Popup 并执行动作。
 * - 触摸反馈：按下/拖动由列表容器统一处理，高亮胶囊跟着手指在行间移动；
 *   每行不再各自 clickable，避免「涟漪 + 背景色」双反馈闪两下。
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
) {
    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<() -> Unit>({}) }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "popupMenuAnim",
    )
    val requestClose: (after: () -> Unit) -> Unit = { after ->
        if (!closing) {
            pendingAction = after
            closing = true
            shown = false
        }
    }
    LaunchedEffect(Unit) { shown = true }
    // 等退出动画真正收敛到 0 再移除 Popup、执行点击动作（切界面等）。
    LaunchedEffect(closing) {
        if (closing) {
            snapshotFlow { progress }.first { it <= 0.001f }
            onDismiss()
            pendingAction()
        }
    }

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(
            with(LocalDensity.current) { offsetX.roundToPx() },
            with(LocalDensity.current) { offsetY.roundToPx() },
        ),
        onDismissRequest = { requestClose({}) },
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
            modifier = Modifier.graphicsLayer {
                alpha = progress
                // 从右上角那个点缩放扩散/收拢，锚点钉在触发按钮处。
                scaleX = progress
                scaleY = progress
                transformOrigin = TransformOrigin(1f, 0f)
            },
        ) {
            PopupMenuList(items, width, requestClose)
        }
    }
}

/** 菜单行高 38dp，容器按这个高度把手指 y 坐标换算成命中行。 */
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
    requestClose: (after: () -> Unit) -> Unit,
) {
    var activeIndex by remember { mutableIntStateOf(-1) }
    val haptics = rememberGlassHaptics()
    val rowHeightPx = with(LocalDensity.current) { POPUP_MENU_ROW_HEIGHT.roundToPx() }
    // 手势坐标相对列表顶部（不含 Column 上下 6dp padding），直接按行高换算命中行。
    fun indexAt(y: Float): Int {
        val i = (y / rowHeightPx).toInt()
        return i.takeIf { it in items.indices } ?: -1
    }

    Column(
        modifier = Modifier
            .width(width)
            .padding(vertical = 6.dp)
            .pointerInput(items) {
                inspectDragGestures(
                    onDragStart = {
                        activeIndex = indexAt(it.position.y)
                        // 手指按下（开始长按拖动）就给一次轻触反馈。
                        haptics.press()
                    },
                    onDrag = { change, _ ->
                        val next = indexAt(change.position.y)
                        // 高亮胶囊换到另一行时给一次轻拨震动；按下（onDragStart 那次
                        // onDrag）next 与 activeIndex 相同，不会误触发。
                        if (next >= 0 && next != activeIndex) {
                            activeIndex = next
                            haptics.tick(0.45f)
                        }
                        if (change.position != change.previousPosition) change.consume()
                    },
                    onDragEnd = { change ->
                        val hit = indexAt(change.position.y).takeIf { it >= 0 } ?: activeIndex
                        activeIndex = -1
                        if (hit in items.indices) requestClose(items[hit].onClick)
                    },
                    onDragCancel = { activeIndex = -1 },
                )
            },
    ) {
        items.forEachIndexed { index, item ->
            PopupMenuRow(item, highlighted = activeIndex == index)
        }
    }
}

/** 单行菜单项：按下时整行等宽灰胶囊；点击由容器统一处理，这里只画样式。 */
@Composable
private fun PopupMenuRow(item: PopupMenuItem, highlighted: Boolean) {
    Row(
        modifier = Modifier
            .height(POPUP_MENU_ROW_HEIGHT)
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) InteractionPale else Color.Transparent)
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
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
