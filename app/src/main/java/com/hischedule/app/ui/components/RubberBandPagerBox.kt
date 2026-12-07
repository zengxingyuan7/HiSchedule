package com.hischedule.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics

/**
 * 横向回弹的曲线：比纵向那条紧一档。只弹几十 dp，用纵向的 0.45 / MediumLow 要晃 400ms
 * 还会过冲到反方向 30 多 dp，看着像「手松了它没跟上」；这里压到 ~140ms 收住，
 * 只留一点点过冲维持「Q」的观感。
 */
private val PagerRubberBandSpec = spring<Float>(
    dampingRatio = 0.7f,
    stiffness = Spring.StiffnessMedium,
)

/**
 * 给 [androidx.compose.foundation.pager.HorizontalPager] 补一段「到头继续拉」的橡皮筋。
 *
 * 为什么需要：Pager 在首页再往右拉、末页再往左拉时是硬夹住的 —— 手指还在动、
 * 内容一动不动，松手也没有任何动画，看起来就是「手势和画面不同步」。
 * Pager 自己不提供 overscroll 效果（`overscrollEffect` 默认 null），
 * 所以这里借 nested scroll 拿到它「没消化掉的横向位移」，只改一层的 `translationX`，
 * 阻尼与「越拉越紧」的张力震感沿用纵向 [RubberBandScrollBox]，回弹曲线另给一条更紧的。
 *
 * 回弹必须发生在**手指抬起的那一刻**，不能等 nested scroll 的 `onPostFling`：
 * 那个回调是 Pager 自己的 fling / settle 动画**跑完之后**才派发的（这里还要等 180ms
 * 的 tween），手松开后会先僵住一小会儿才弹回来。所以抬起由下面 `releaseOnPointerUp`
 * 自己盯着，`onPostFling` 与 `isScrollInProgress` 只当兜底 —— 而 [RubberBand.release]
 * 在弹簧跑动期间会忽略这些迟到调用，否则从半路重启动画等于把回弹时长翻倍。
 */
@Composable
fun RubberBandPagerBox(
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    /** 关掉时不接管任何手势：只剩一周（没有学期）的预览态是「一张固定表格」，不该能被拉动。 */
    enabled: Boolean = true,
    maxOverScroll: Dp = 64.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val maxOffset = with(LocalDensity.current) { maxOverScroll.toPx() }
    val scope = rememberCoroutineScope()
    val glassHaptics = rememberGlassHaptics()
    val band = remember(maxOffset, glassHaptics) {
        RubberBand(
            maxOffset = maxOffset,
            scope = scope,
            horizontal = true,
            onTension = { glassHaptics.tension(it) },
            spec = PagerRubberBandSpec,
        )
    }

    // 兜底：手指抬起后没有 fling（速度为零的路径）也能自己弹回去。
    LaunchedEffect(band, pagerState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow { pagerState.isScrollInProgress }
            .collect { scrolling -> if (!scrolling) band.release() }
    }

    Box(
        modifier = modifier.then(
            if (enabled) {
                Modifier
                    .nestedScroll(band.connection)
                    .releaseOnPointerUp { velocity -> band.release(velocity) }
            } else {
                Modifier
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 只在 layer 里读位移：拖动与回弹都不触发组合/重绘。
                .graphicsLayer { translationX = band.offset },
            content = content,
        )
    }
}

/**
 * 手指一抬就回调横向速度（px/s），不等 Pager 的 fling 结束。
 *
 * 挂在父节点上只是「旁观」：不消费任何 change，Pager 该怎么拖还怎么拖。
 * 速度用 [VelocityTracker] 从原始触点采样，和 `onPostFling` 给的 available 速度同一量纲，
 * 所以橡皮筋能顺着甩出去的方向再带一下，而不是从静止开始弹。
 */
private fun Modifier.releaseOnPointerUp(onRelease: (Float) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            var tracker: VelocityTracker? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull() ?: continue
                when {
                    change.pressed && !change.previousPressed -> {
                        tracker = VelocityTracker().apply {
                            addPosition(change.uptimeMillis, change.position)
                        }
                    }

                    change.pressed -> tracker?.addPosition(change.uptimeMillis, change.position)

                    change.previousPressed -> {
                        val velocity = tracker?.calculateVelocity() ?: Velocity.Zero
                        tracker = null
                        onRelease(velocity.x)
                    }
                }
            }
        }
    }
