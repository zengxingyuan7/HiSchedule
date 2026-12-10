package com.hischedule.app.ui.components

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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * 给 [androidx.compose.foundation.pager.HorizontalPager] 补一段「到头继续拉」的橡皮筋。
 *
 * 为什么需要：Pager 在首页再往右拉、末页再往左拉时是硬夹住的 —— 手指还在动、
 * 内容一动不动，松手也没有任何动画，看起来就是「手势和画面不同步」。
 * Pager 自己不提供 overscroll 效果（`overscrollEffect` 默认 null），
 * 所以这里借 nested scroll 拿到它「没消化掉的横向位移」，只改一层的 `translationX`，
 * 手感与纵向 [RubberBandScrollBox] 共用同一份 [RubberBand] 与同一条 [BandSpring]，
 * 只有行程短一些（48dp vs 64dp）：翻到头不必像滚到底那样走那么远。
 *
 * 回弹必须发生在**手指抬起的那一刻**，不能等 nested scroll 的 `onPostFling`：
 * 那个回调是 Pager 自己的 fling / settle 动画**跑完之后**才派发的（这里还要等 180ms
 * 的 tween），手松开后会先僵住一小会儿才弹回来。所以抬起由下面 `releaseOnPointerUp`
 * 自己盯着，`onPostFling` 与 `isScrollInProgress` 只当兜底 —— 而 [RubberBand.release]
 * 在弹簧跑动期间会忽略这些迟到调用，否则从半路重启动画等于把回弹时长翻倍。
 *
 * 位移走**绘制阶段**的平移，不走 `graphicsLayer`：这里被搬动的那个 Box **套着 Pager 本身**，
 * 而图层变换会把手指坐标一起搬走 —— 内容刚被推出去 10dp，Pager 下一帧算出来的手指位移
 * 就变成「真实位移 − 10dp」，等于自己吃掉自己的手势。表现出来就是越拉越不跟手、
 * 同样的力拉不出应有的行程（实测只有标称的四成），而且吃掉多少取决于掉不掉帧，
 * 于是「有时」发涩、顿一下才继续。绘制阶段平移不改布局也不改坐标，Pager 拿到的
 * 永远是手指的真实位移。
 */
@Composable
fun RubberBandPagerBox(
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    /** 关掉时不接管任何手势：只剩一周（没有学期）的预览态是「一张固定表格」，不该能被拉动。 */
    enabled: Boolean = true,
    maxOverScroll: Dp = 48.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val maxOffset = with(LocalDensity.current) { maxOverScroll.toPx() }
    val scope = rememberCoroutineScope()
    val axisLock = remember { DragAxisLock() }
    val band = remember(maxOffset, axisLock) {
        RubberBand(
            maxOffset = maxOffset,
            scope = scope,
            horizontal = true,
            axisLock = axisLock,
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
                    .trackDragAxis(axisLock)
                    .releaseOnPointerUp { velocity -> band.release(velocity) }
            } else {
                Modifier
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 只在绘制阶段读位移：不重组、不重绘网格，也不会把 Pager 的手势坐标搬走。
                // 取整到整像素再搬（见 RubberBand.pixelOffset）：半像素会让 13sp 的字闪。
                .drawWithContent {
                    translate(left = band.pixelOffset) { this@drawWithContent.drawContent() }
                },
            content = content,
        )
    }
}

/**
 * 手指一抬就回调该轴的速度（px/s），不等 Pager 的 fling 结束。
 *
 * 挂在父节点上只是「旁观」：不消费任何 change，Pager 该怎么拖还怎么拖。
 * 速度用 [VelocityTracker] 从原始触点采样，和 `onPostFling` 给的 available 速度同一量纲，
 * 所以橡皮筋能顺着甩出去的方向再带一下，而不是从静止开始弹。
 *
 * 纵向的 [RubberBandScrollBox] 也走这条，两个方向因此是同一个松手时机。
 */
internal fun Modifier.releaseOnPointerUp(onRelease: (Velocity) -> Unit): Modifier =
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
                        onRelease(velocity)
                    }
                }
            }
        }
    }
