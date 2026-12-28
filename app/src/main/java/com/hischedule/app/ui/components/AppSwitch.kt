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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.MotionScale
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
 * 自绘之后按压只改轨道颜色，拇指尺寸固定 23dp，开、关、按压都不会变。
 *
 * 视觉规格：原按 iOS 原生比例做过 51×31dp（拇指 27dp），2026-12-28 用户反馈「开关按钮太大」，
 * 整体收到轨道 44×27dp、拇指 23dp（两端仍各留 2dp），行内比例更轻、不压过 17sp 标题。
 * 开启主题蓝 [Accent]、关闭中性灰 [InteractionFill]。
 */
private val TrackWidth = 44.dp
private val TrackHeight = 27.dp
private val ThumbSize = 23.dp

/**
 * 开 / 关的进度，0 关、1 开。轨道颜色、拇指直径、拇指位置都从它插值，
 * 只有 `checked` 变化才会动，和按压完全无关。
 */
/**
 * @param interactive false 时只当「开关外观」画：不挂 toggleable、不进无障碍树、不响应触摸。
 *   开关行（SettingsSwitchRow）把整行做成 toggleable + Role.Switch，由行负责点击、语义与触感，
 *   开关本体只跟着 checked 做动画，避免出现「行一个开关、圆点又一个小开关」的双热区。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    interactive: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()
    val enabled = onCheckedChange != null
    val dark = LocalDarkTheme.current

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        // 移除动画时拇指直接跳终态，不播弹簧（HIG §3，2026-12-21）。
        animationSpec = MotionScale.springOrSnap(dampingRatio = 0.75f, stiffness = 500f),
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

    // 拇指开 / 关都是同一个 23dp 圆（用户要求：两态白圆点一样大，统一按开态尺寸），
    // 只有位置随进度滑动；不做 14→20 的缩放。两端各留 (轨道高 - 拇指) / 2。
    val thumbInset = (TrackHeight - ThumbSize) / 2
    val thumbX = lerpDp(
        thumbInset,
        TrackWidth - thumbInset - ThumbSize,
        progress,
    )

    Box(
        modifier = Modifier
            .then(
                if (interactive) {
                    // 保留 M3 原来的 48dp 最小触控热区：行高没变，点按范围不缩水。
                    Modifier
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
                            onValueChange = { value ->
                                // HIG Impact：iOS 原生 UISwitch 自带轻拍，自绘控件补回这一记；
                                // 只认用户翻转，程序化改 checked 不走这里。
                                // 先落状态再震：关掉「触感反馈」本身时，回调已把 AppHaptics 关掉，
                                // 这一记 Impact 才会如实静默；打开时则能收到确认的一记轻震。
                                onCheckedChange?.invoke(value)
                                AppHaptics.impact(haptic)
                            },
                        )
                } else {
                    // 纯展示：尺寸与圆角照旧，不挂任何语义与交互（整行开关行负责）。
                    Modifier
                        .size(TrackWidth, TrackHeight)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(trackColor)
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        thumbX.roundToPx(),
                        thumbInset.roundToPx(),
                    )
                }
                .size(ThumbSize)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}
