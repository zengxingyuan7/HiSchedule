package com.hischedule.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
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
            // 绳子越拉越紧：震感跟着拉伸深度走，松手回弹不震。
            onTension = { glassHaptics.tension(it) },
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
 *
 * 纵横两轴共用这一份：纵向给 [RubberBandScrollBox]（课表上下滚），
 * 横向给 `RubberBandPagerBox`（左右翻周到头），手感与阻尼完全一致。
 */
internal class RubberBand(
    private val maxOffset: Float,
    private val scope: CoroutineScope,
    /** true 表示读 `Offset.x`、写 `translationX`；false 走 y。 */
    private val horizontal: Boolean = false,
    /** 拉伸深度 0~1 变化时报告，用来驱动「越拉越紧」的震感。 */
    private val onTension: (Float) -> Unit = {},
    /** 回弹用哪条曲线。横向翻周只弹几十 dp，用纵向这条会晃太久，另给一条更紧的。 */
    private val spec: SpringSpec<Float> = RubberBandSpec,
) {
    private var offsetState by mutableFloatStateOf(0f)
    private var job: Job? = null

    val offset: Float get() = offsetState

    private fun Offset.axis(): Float = if (horizontal) x else y

    private fun Velocity.axis(): Float = if (horizontal) x else y

    private fun axisOffset(value: Float): Offset =
        if (horizontal) Offset(value, 0f) else Offset(0f, value)

    /** 手指继续往外拉。[delta] 是这一帧滚不动、没被消化的位移。 */
    private fun drag(delta: Float) {
        job?.cancel()
        val current = offsetState
        // 离上限越近，同样的手指位移换来的偏移越小：拉到头就基本不动了。
        val room = 1f - (abs(current) / maxOffset).coerceIn(0f, 1f)
        val next = (current + delta * DRAG_RESISTANCE * room).coerceIn(-maxOffset, maxOffset)
        offsetState = next
        // 震感跟深度走：刚碰到尽头是松绳的轻脉冲，拉到底变成密而重的绷紧感。
        onTension(abs(next) / maxOffset)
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
        // 已经在弹了就别打断重来：Pager 的 settle 跑完还会再喊一次 release（postFling / snapshot），
        // 从半路重启弹簧等于把回弹时长翻倍，看起来就是「松手后过了一会儿才弹」。
        if (job?.isActive == true) return
        if (offsetState == 0f) return
        job?.cancel()
        val start = offsetState
        val initialVelocity = (velocity * VELOCITY_TO_SPRING)
            .coerceIn(-MAX_SPRING_VELOCITY, MAX_SPRING_VELOCITY)
        job = scope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spec,
            ) { value, _ -> offsetState = value }
        }
    }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || offsetState == 0f) return Offset.Zero
            val delta = available.axis()
            // 同向说明还在往外拉，交给 onPostScroll 继续累加。
            if (delta == 0f || (offsetState > 0f) == (delta > 0f)) return Offset.Zero
            return axisOffset(dragBack(delta))
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val delta = available.axis()
            if (source != NestedScrollSource.UserInput || delta == 0f) return Offset.Zero
            drag(delta)
            // 全吃掉：已经拉到头了，再往外拖不该有别的控件跟着动。
            return axisOffset(delta)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            release(available.axis())
            return available
        }
    }
}
