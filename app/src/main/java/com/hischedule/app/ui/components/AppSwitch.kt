package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentPressed
import com.hischedule.app.ui.theme.InteractionFill
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.OnAccent

/**
 * 全局统一的开关：开启浅蓝轨道白圆点，关闭浅灰轨道白圆点。
 *
 * 完全自绘，不使用 material3 的 `Switch`。原因：
 * - M3 的 `Switch` 在按下时会把拇指从 24dp 撑到 28dp（内部 `ThumbNode` 的 isPressed 逻辑），
 *   这个放大没有公开参数能关；长按那颗圆会“鼓”一圈，正是我们不要的。
 * - 它自带的圆形涟漪也和全 App 其它控件（[pressHighlight] 的纯色块、无涟漪）不是一套，
 *   还会被 0.85 的缩放一起缩、圆心半径跟着变形。
 * 自绘之后按压只改轨道颜色，拇指尺寸只跟「开 / 关」有关，按多久都不会变大。
 *
 * 视觉沿用原来的规格：轨道 44×27dp、拇指关态 14dp 开态 20dp、开启浅蓝 [Accent]、
 * 关闭中性灰 [InteractionFill]；这些都是把 M3 原尺寸（52×32、16/24）按 0.85 折过来的。
 */
private val TrackWidth = 44.dp
private val TrackHeight = 27.dp
private val ThumbUnchecked = 14.dp
private val ThumbChecked = 20.dp

/**
 * 开 / 关的进度，0 关、1 开。轨道颜色、拇指直径、拇指位置都从它插值，
 * 只有 `checked` 变化才会动，和按压完全无关。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val enabled = onCheckedChange != null
    val dark = LocalDarkTheme.current

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "appSwitchProgress",
    )

    // 轨道：开态浅蓝、关态中性灰；按下加深一格（开态用现成的 AccentPressed，
    // 关态按明暗把灰压暗/提亮）。按下瞬间切换，松手补间回原色——和 pressHighlight 一致。
    val baseTrack = if (checked) Accent else InteractionFill
    val pressedTrack = if (checked) {
        AccentPressed
    } else if (dark) {
        lerp(InteractionFill, Color.White, 0.08f)
    } else {
        lerp(InteractionFill, Color.Black, 0.08f)
    }
    val trackColor by animateColorAsState(
        targetValue = if (pressed) pressedTrack else baseTrack,
        animationSpec = if (pressed) snap() else tween(180),
        label = "appSwitchTrack",
    )

    // 拇指：开态用轨道上的字色（OnAccent），关态纯白；跟着开关切换补间。
    val thumbColor by animateColorAsState(
        targetValue = if (checked) OnAccent else Color.White,
        animationSpec = tween(180),
        label = "appSwitchThumb",
    )

    val thumbSize = lerpDp(ThumbUnchecked, ThumbChecked, progress)
    // 关态拇指贴左边（垂直居中的边距），开态贴右边；直径变大时两端自动让位。
    val thumbX = lerpDp(
        (TrackHeight - ThumbUnchecked) / 2,
        TrackWidth - (TrackHeight - ThumbChecked) / 2 - ThumbChecked,
        progress,
    )

    Box(
        modifier = Modifier
            // 保留 M3 原来的 48dp 最小触控热区：行高没变，点按范围不缩水。
            .minimumInteractiveComponentSize()
            .size(TrackWidth, TrackHeight)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = onCheckedChange ?: {},
            ),
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        thumbX.roundToPx(),
                        ((TrackHeight - thumbSize) / 2).roundToPx(),
                    )
                }
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}
