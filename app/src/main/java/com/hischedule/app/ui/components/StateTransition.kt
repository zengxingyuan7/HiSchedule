package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.MotionScale

/** 内容进场时从下方浮起的距离（很小，只为让替换不是「啪」地一下）。 */
private val StateEnterShift = 8.dp

/**
 * 页面状态切换的过渡容器：加载中 / 空 / 失败 / 有内容之间换画面时统一走这里。
 *
 * 解决的问题：这些页原来用 `when` 直接替换 `HintSlot` 和列表，请求一回来整块内容
 * 瞬间跳变（从「正在查询…」直接变成一屏卡片）；状态提示本身也是硬切的。
 *
 * 过渡由三件事组成：
 * - **淡入淡出**：新内容 [AppMotion.Fade]（180ms）淡入，旧内容 120ms 淡出，压住跳变；
 * - **轻微上浮**：新内容从下方 8dp 浮上来，旧内容向上退 4dp，方向与「内容往上翻」一致；
 * - **高度补间**：提示槽（固定 220dp）和长列表之间用 [SizeTransform] 平滑过渡，
 *   下方的内容不会被一帧顶下去；显式 `clip = false`，避免圆角/阴影被裁成方形。
 *
 * 只给「离散状态切换」用；同一状态里的滚动、勾选、展开这些连续交互不要套进来
 * （每次 value 变化都换画面会闪）。`state` 只在**语义状态**变化时换值，例如
 * `Loading / Empty / Error / Content`，或需要区分不同提示文案时的 `"loading:校区"` 字符串。
 *
 * @param state 当前语义状态；相等即视为同一画面，只重组内容、不播转场。
 * @param content 按状态画对应内容，必须是单个根节点（多行用 `Column` 包起来）。
 */
@Composable
fun <T> StateTransition(
    state: T,
    modifier: Modifier = Modifier,
    label: String = "stateTransition",
    content: @Composable (T) -> Unit,
) {
    val density = LocalDensity.current
    val enterShiftPx = with(density) { StateEnterShift.roundToPx() }
    val exitShiftPx = enterShiftPx / 2
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            (
                fadeIn(
                    animationSpec = tween(MotionScale.of(AppMotion.Fade), easing = FastOutSlowInEasing),
                ) + slideInVertically(
                    animationSpec = tween(MotionScale.of(AppMotion.Fade), easing = FastOutSlowInEasing),
                ) { enterShiftPx }
            ) togetherWith (
                fadeOut(
                    animationSpec = tween(StateExitMs),
                ) + slideOutVertically(
                    animationSpec = tween(StateExitMs),
                ) { -exitShiftPx }
            ) using SizeTransform(
                clip = false,
                sizeAnimationSpec = { _, _ ->
                    tween(MotionScale.of(AppMotion.Expand), easing = FastOutSlowInEasing)
                },
            )
        },
        label = label,
        content = { target -> content(target) },
    )
}

/** 旧状态退场时长：比进场略快，交接时不会两套内容挤在一起。 */
private const val StateExitMs = 120
