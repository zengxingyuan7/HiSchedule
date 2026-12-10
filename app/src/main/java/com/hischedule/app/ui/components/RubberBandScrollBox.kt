package com.hischedule.app.ui.components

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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 手指位移里有多少变成橡皮筋的位移。余下的被吃掉，所以拖到头会「越拖越沉」。 */
private const val DRAG_RESISTANCE = 0.45f

/** 甩动的速度折算成回弹初速度的比例：太小了看不出来，太大了会弹飞一屏。 */
private const val VELOCITY_TO_SPRING = 0.1f
private const val MAX_SPRING_VELOCITY = 1500f

/** 一支轴要「赢」另一支多少倍才算这一下手势的方向。1.5 是防抖，不是物理。 */
private const val AXIS_DOMINANCE = 1.5f

/**
 * 这一下手势算「横滑」还是「竖滑」。
 *
 * 课表是两层套着的：横向 Pager 翻周、纵向滚动滚格子。嵌套滚动只按**轴**分发、不认手势方向，
 * 于是格子停在顶上时横着划一下，手指只要带一点往下，那点纵向位移就没有容器肯收
 * （纵向滚不动、Pager 也不吃 y），全落进纵向橡皮筋里 —— 整页往下沉几像素、松手再弹回来。
 * 背景的网格线是长直线，动两像素看不出来；压在上面的 13sp 小字一动就非常扎眼，
 * 用户描述成「『没』字在晃」，其实晃的是整页，只是只有字看得见。
 *
 * 所以手指落下后先看它往哪边走：累计位移（不是单帧增量，否则斜着划会来回翻）超过
 * touchSlop 且明显压过另一支，就把方向定死，整个手势不再改主意 —— 与 iOS 的
 * `directionalLockEnabled` 是同一件事。定死之前两支都不收位移。
 */
internal class DragAxisLock {
    private var sumX = 0f
    private var sumY = 0f

    /** true = 横向手势；null = 还没定（手指刚落下、或位移还压在中间）。 */
    var horizontal: Boolean? = null
        private set

    fun reset() {
        sumX = 0f
        sumY = 0f
        horizontal = null
    }

    fun track(dx: Float, dy: Float, slop: Float) {
        if (horizontal != null) return
        sumX += dx
        sumY += dy
        val ax = abs(sumX)
        val ay = abs(sumY)
        when {
            ax > slop && ax > ay * AXIS_DOMINANCE -> horizontal = true
            ay > slop && ay > ax * AXIS_DOMINANCE -> horizontal = false
        }
    }

    /** 这一次事件该不该由这一支收。方向未定时两支都不收（此时手指还没走出手感范围）。 */
    fun allows(horizontally: Boolean): Boolean = horizontal == horizontally
}

/**
 * 让 [lock] 跟着手指更新。
 *
 * 走 **Initial** 通道：父节点在同一次事件里先被通知，所以下面嵌套滚动读到的方向就是
 * 这一下手指的方向，不会慢一帧（Main 通道是子先父后，第一段位移会白丢）。
 */
internal fun Modifier.trackDragAxis(lock: DragAxisLock): Modifier =
    pointerInput(lock) {
        val slop = viewConfiguration.touchSlop
        awaitPointerEventScope {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()
                    ?: continue
                when {
                    change.pressed && !change.previousPressed -> lock.reset()
                    change.pressed -> {
                        val delta = change.positionChange()
                        lock.track(delta.x, delta.y, slop)
                    }

                    else -> lock.reset()
                }
            }
        }
    }


/**
 * 课表两个方向共用的一条回弹曲线：阻尼 0.72 / 刚度 900。
 *
 * 之前纵向是 0.45 / 400：松手后先冲过原位 20dp（位移的 21%），再晃半秒才停。
 * 课表网格是整块自绘的 Canvas，这么晃等于所有行线和节次一起甩出去，读起来是「布在抖」
 * 而不是「内容到头了」。0.72 只剩约 4% 过冲、210ms 收住——「Q」还在，但只回弹一次就落定。
 *
 * 横向原本是 0.7 / 1500（更硬一档），现在并到同一条：**形状和时长完全一致，只差行程**
 * （纵向 64dp / 横向 48dp）。行程不该统一——滚到底和翻到头是两种动作，位移量级本来就不同；
 * 但「一次到位、只弹一点点」这个性格必须一样，否则同一个手势换个方向就换了脾气。
 */
internal val BandSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = 900f,
)

/**
 * 可以整屏上下滑的容器，滚到尽头继续拖时是一段橡皮筋位移，松手弹回。
 *
 * 系统在 Android 12+ 给的是「拉伸」过卷：它要把内容重新栅格化，而课表网格是一整块
 * 自绘的 Canvas，每帧重画就是划到尽头时那种顿感。这里改成只改一层 layer 的 translationY，
 * 位移全部在合成阶段完成，绘制一次都不用重做。
 *
 * 松手时机与横向翻周一致：手指一抬就起弹（[releaseOnPointerUp]），不等滚动状态停。
 * 之前这里靠 `isScrollInProgress` / `onPostFling` 兜底，同样是「到头松手」，
 * 纵向会比横向晚一截才动，两个方向摸起来不是同一个东西。
 */
@Composable
fun RubberBandScrollBox(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    /** 行程上限：纵向比横向长，因为「滚到底」比「翻到头」需要更明确的到底感。 */
    maxOverScroll: Dp = 64.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val maxOffset = with(LocalDensity.current) { maxOverScroll.toPx() }
    val scope = rememberCoroutineScope()
    val axisLock = remember { DragAxisLock() }
    val band = remember(maxOffset, axisLock) {
        RubberBand(maxOffset, scope, axisLock = axisLock)
    }

    // 兜底：手指抬起后如果没有任何 fling（速度为零的路径）、或者拖到一半被系统取消，
    // 也能自己弹回去。正常路径由上面的 pointer-up 触发。
    LaunchedEffect(band, scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collect { scrolling -> if (!scrolling) band.release() }
    }

    // 关掉系统的拉伸过卷，换成下面这一套；不关会和我们的位移叠在一起。
    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(
            modifier = modifier
                .nestedScroll(band.connection)
                .trackDragAxis(axisLock)
                .releaseOnPointerUp { velocity -> band.release(velocity) }
                .verticalScroll(scrollState),
        ) {
            Column(Modifier.graphicsLayer { translationY = band.pixelOffset }) {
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
 * 横向给 `RubberBandPagerBox`（左右翻周到头），曲线与时长完全一致，只有行程不同。
 */
internal class RubberBand(
    private val maxOffset: Float,
    private val scope: CoroutineScope,
    /** true 表示读 `Offset.x`、写 `translationX`；false 走 y。 */
    private val horizontal: Boolean = false,
    /** 回弹曲线，默认两轴共用的 [BandSpring]。 */
    private val spec: SpringSpec<Float> = BandSpring,
    /** 手势主方向锁：不是这一支轴的手势，一个像素都不收。 */
    private val axisLock: DragAxisLock,
) {
    private var offsetState by mutableFloatStateOf(0f)
    private var job: Job? = null

    /**
     * 画到屏幕上的位移：**对齐到整像素**。
     *
     * Pager 排页用的是整数像素偏移，所以正常翻周时每一页里的字都落在整像素上；橡皮筋却是
     * 手指的连续值。停在半个像素上时 Skia 只能按 1/4 像素分桶重算字模，13sp 的灰字于是
     * 一帧一个样（看起来在「闪」）。取整之后字模缓存直接命中，画面与正常翻周完全一样，
     * 顺带省掉每帧重新光栅化的开销 —— 拉到头那一下的顿感也来自这里。
     *
     * 只取整**绘制值**：累加仍走 `offsetState` 的浮点，否则慢慢拖会一直卡在 0 上（丢步）。
     */
    val pixelOffset: Float get() = offsetState.roundToInt().toFloat()

    private fun Offset.axis(): Float = if (horizontal) x else y

    private fun Velocity.axis(): Float = if (horizontal) x else y

    private fun axisOffset(value: Float): Offset =
        if (horizontal) Offset(value, 0f) else Offset(0f, value)

    /** 手指继续往外拉。[delta] 是这一帧滚不动、没被消化的位移。 */    private fun drag(delta: Float) {
        job?.cancel()
        val current = offsetState
        // 离上限越近，同样的手指位移换来的偏移越小：拉到头就基本不动了。
        val room = 1f - (abs(current) / maxOffset).coerceIn(0f, 1f)
        val next = (current + delta * DRAG_RESISTANCE * room).coerceIn(-maxOffset, maxOffset)
        offsetState = next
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

    /**
     * 手势监听拿到的是整条速度，这里按轴取。
     *
     * 两轴挂的是同一个 [releaseOnPointerUp]，回调里不该各自记得该读 x 还是 y ——
     * 记错了横向会拿纵向的速度去弹，方向一开始就是歪的。
     */
    fun release(velocity: Velocity) = release(velocity.axis())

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
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            // 横向手势里纵向一个像素都不动：这一下是翻周，不是滚格子。
            // 手里有位移时这条尤其要紧 —— 手指斜着划一下，网格会跟着上下漂几像素再弹回来。
            if (axisLock.horizontal == true && !horizontal) return Offset(0f, available.y)
            if (!axisLock.allows(horizontal)) return Offset.Zero
            if (offsetState == 0f) return Offset.Zero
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
            // 不是这一支轴的手势：不吃也不动，交给别人（多半是谁都不要，就停在那儿）。
            if (!axisLock.allows(horizontal)) return Offset.Zero
            drag(delta)
            // 全吃掉：已经拉到头了，再往外拖不该有别的控件跟着动。
            return axisOffset(delta)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            // 位移还在，说明刚从边界拉出来。还往外推的那份速度在我们这儿已经用掉了
            // （转成弹簧初速），不能再交给 Pager：它那边没有位置可走，只会空跑一段
            // 180ms 的 settle，和回弹弹簧抢同一批帧——拉过头松手时那一下顿就是它。
            // 往回收的速度照常交出去，手指一抬就能顺着翻页 / 继续滚。
            val v = available.axis()
            return if (offsetState != 0f && (offsetState > 0f) == (v > 0f)) available else Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            release(available.axis())
            return available
        }
    }
}
