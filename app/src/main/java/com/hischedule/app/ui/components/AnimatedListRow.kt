package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.hischedule.app.ui.design.MotionScale

/** 行展开时长；比收起略长，长出来的东西慢一点更自然。 */
private const val LIST_ROW_ENTER_MS = 220

/**
 * 行收起时长。
 *
 * 调用方要「先播完动画再改数据」时按这个值延时（例如删除请求排队），
 * 所以它是公开的——改这里，那边等的时长跟着一起变。
 */
const val LIST_ROW_EXIT_MS = 200

/**
 * 列表行的加入 / 删除动画。
 *
 * Compose 不会给「从 Column 里被删掉的子项」播退场动画（LazyColumn 的 animateItem
 * 也要求数据先变、行先没），所以这类整行增删必须拆成两步：先让这一行在原地收起到 0，
 * 播完再动数据。这个组件把这两步包起来，调用方只管两件事：
 *
 * - 新加的行把 [appearing] 传 true：第一次组合时从 0 高度撑开 + 淡入；一直是 true 也没关系，
 *   状态只在第一次组合时读，之后不会重播。
 * - 要删的行把 [disappearing] 传 true：原地收起，播完回调 [onDisappeared]，
 *   这时才真正从数据里删掉（或从渲染列表里摘掉）。
 *
 * 注意：同一条行在「正常」「收起」两种状态下必须用同一套内容与内边距，
 * 否则收起会从错误的高度开始，看起来像跳了一下。
 */
@Composable
fun AnimatedListRow(
    appearing: Boolean = false,
    disappearing: Boolean = false,
    onDisappeared: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = remember { MutableTransitionState(!appearing).apply { targetState = true } }
    // 收起请求放在副作用里下发：直接在组合期间写 targetState 会踩「组合中改状态」。
    if (disappearing) {
        LaunchedEffect(Unit) { state.targetState = false }
    }
    // 目标态和当前态都已经是「隐藏」：动画播完了，这时才让调用方删数据。
    if (!state.currentState && !state.targetState) {
        LaunchedEffect(Unit) { onDisappeared() }
    }
    AnimatedVisibility(
        visibleState = state,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(MotionScale.of(LIST_ROW_ENTER_MS), easing = FastOutSlowInEasing),
        ) + fadeIn(tween(MotionScale.of(160))),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(MotionScale.of(LIST_ROW_EXIT_MS), easing = FastOutSlowInEasing),
        ) + fadeOut(tween(MotionScale.of(140))),
    ) {
        Column(content = content)
    }
}
