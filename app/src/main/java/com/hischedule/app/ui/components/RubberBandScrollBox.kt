package com.hischedule.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 手指位移里有多少变成橡皮筋的位移。余下的被吃掉，所以拖到头会「越拖越沉」。 */
private const val DRAG_RESISTANCE = 0.45f

/** 甩动的速度折算成回弹初速度的比例：太小了看不出来，太大了会弹飞一屏。 */
private const val VELOCITY_TO_SPRING = 0.1f
private const val MAX_SPRING_VELOCITY = 1500f

/** 阻尼比小于 1，回弹时会多晃一下再停住 —— 这就是「Q弹」。 */
private val RubberBandSpec = spring<Float>(
    dampingRatio = 0.45f,
    stiffness = Spring.StiffnessMediumLow,
)

/**
 * 可以整屏上下滑的容器，滚到尽头继续拖时是一段橡皮筋位移，松手弹回。
 *
 * 系统在 Android 12+ 给的是「拉伸」过卷：它要把内容重新栅格化，而课表网格是一整块
 * 自绘的 Canvas，每帧重画就是划到尽头时那种顿感。这里改成只改一层 layer 的 translationY，
 * 位移全部在合成阶段完成，绘制一次都不用重做。
 */
@Composable
fun RubberBandScrollBox(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    maxOverScroll: Dp = 96.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val maxOffset = with(LocalDensity.current) { maxOverScroll.toPx() }
    val scope = rememberCoroutineScope()
    val glassHaptics = rememberGlassHaptics()
    val band = remember(maxOffset, glassHaptics) {
        RubberBand(
            maxOffset,
            scope,
            // 首次把橡皮筋拉出来（碰到尽头）：一档明确可感的轻触，强度线性可调。
            onEdgePulled = { glassHaptics.tick(0.6f) },
            // 弹回稳住（Q 弹结束）：厂商预置的「咔哒」，干脆的落定感。
            onSettled = { glassHaptics.confirm() },
        )
    }

    // 兜底：手指抬起后如果没有任何 fling（速度为零的路径），也能自己弹回去。
    LaunchedEffect(band, scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collect { scrolling -> if (!scrolling) band.release() }
    }

    // 关掉系统的拉伸过卷，换成下面这一套；不关会和我们的位移叠在一起。
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(
            modifier = modifier
                .nestedScroll(band.connection)
                .verticalScroll(scrollState),
        ) {
            Column(Modifier.graphicsLayer { translationY = band.offset }) {
                content()
            }
        }
    }
}

/**
 * 橡皮筋的位移状态。位移只写进一个 Float 状态，被 `graphicsLayer` 读取，
 * 所以拖动和回弹都不会触发组合或重绘，只更新那一层 layer 的偏移。
 */
private class RubberBand(
    private val maxOffset: Float,
    private val scope: CoroutineScope,
    /** 从静止状态第一次被拉出去（碰到尽头）时触发。 */
    private val onEdgePulled: () -> Unit = {},
    /** 回弹动画完整结束、稳在原位时触发（被拉回或拖回则不震）。 */
    private val onSettled: () -> Unit = {},
) {
    private var offsetState by mutableFloatStateOf(0f)
    private var job: Job? = null

    val offset: Float get() = offsetState

    /** 手指继续往外拉。[delta] 是这一帧滚不动、没被消化的位移。 */
    private fun drag(delta: Float) {
        job?.cancel()
        val current = offsetState
        // 从静止被拉出去的瞬间：碰到尽头了。只有「从 0 开始拉」才给，
        // 继续拉到底不重复给，避免一直抵着尽头拖时马达连响。
        if (current == 0f) onEdgePulled()
        // 离上限越近，同样的手指位移换来的偏移越小：拉到头就基本不动了。
        val room = 1f - (abs(current) / maxOffset).coerceIn(0f, 1f)
        offsetState = (current + delta * DRAG_RESISTANCE * room).coerceIn(-maxOffset, maxOffset)
    }

    /** 手指往回拖：先把已经拉出来的这段收回去，剩下的交还给课表滚动。 */
    private fun dragBack(delta: Float): Float {
        job?.cancel()
        val current = offsetState
        val next = if (current > 0f) {
            (current + delta).coerceAtLeast(0f)
        } else {
            (current + delta).coerceAtMost(0f)
        }
        offsetState = next
        return next - current
    }

    /** 松手，或者甩到尽头：带着剩余速度弹回 0。 */
    fun release(velocity: Float = 0f) {
        if (offsetState == 0f && job?.isActive != true) return
        job?.cancel()
        val start = offsetState
        val initialVelocity = (velocity * VELOCITY_TO_SPRING)
            .coerceIn(-MAX_SPRING_VELOCITY, MAX_SPRING_VELOCITY)
        job = scope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = RubberBandSpec,
            ) { value, _ -> offsetState = value }
            // Q 弹完整结束、稳住：一档很轻的落定。中途被再次拉出（cancel）则不震。
            onSettled()
        }
    }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || offsetState == 0f) return Offset.Zero
            val dy = available.y
            // 同向说明还在往外拉，交给 onPostScroll 继续累加。
            if (dy == 0f || (offsetState > 0f) == (dy > 0f)) return Offset.Zero
            return Offset(0f, dragBack(dy))
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
            drag(available.y)
            // 全吃掉：已经拉到头了，再往外拖不该有别的控件跟着动。
            return Offset(0f, available.y)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            release(available.y)
            return available
        }
    }
}
