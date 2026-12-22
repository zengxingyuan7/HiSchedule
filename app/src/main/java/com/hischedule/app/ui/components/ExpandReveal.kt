package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hischedule.app.ui.design.MotionScale

/**
 * 「展开一段内容」的唯一动画：更新日志的折叠行、手动添课的候选行都走这里。
 *
 * 为什么不是各处自己写一遍 `AnimatedVisibility`：这类展开全都长在**行的下缘**，
 * 一旦有人忘了写 `expandFrom = Alignment.Top`，默认的 Bottom 会让内容像从底部
 * 顶上来（先看见最后一行、再往上翻），看着很别扭。收到一处，时长也统一。
 *
 * 参数用「220ms 展开 / 180ms 收起」：展开比收起略慢，收起快一点才跟手。
 * 淡入淡出比高度动画短，避免边缘出现半透明的拉伸残影。
 *
 * **调用方注意**：这里用的 `AnimatedVisibility` 是顶层重载（不是 `ColumnScope` 那个），
 * `content` 里放多个同级 children 会全部叠在 (0,0) 而不是竖排。要显示多行内容时，
 * 调用方自己包一层 `Column`（成绩页分项、空教室筛选都是这么做的）；只放单个根节点则无需。
 */
@Composable
fun ExpandReveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(
            animationSpec = tween(MotionScale.of(220)),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(MotionScale.of(180))),
        exit = shrinkVertically(animationSpec = tween(MotionScale.of(180))) + fadeOut(tween(MotionScale.of(120))),
        content = content,
    )
}
