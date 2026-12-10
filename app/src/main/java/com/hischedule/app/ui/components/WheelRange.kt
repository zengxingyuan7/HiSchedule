package com.hischedule.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 区间滚轮的让路规则：正在滚的一侧说了算，另一侧至少让开 [minGap]。
 *
 * [startBase] / [endBase] 传的是**两列各自记住的值**，不是屏幕上正在显示的值——两者的
 * 区别全在 [WheelRangeState] 里，这里只是把那条规则算出来。
 *
 * [minGap] 是「两侧之间至少隔多少」：时段起止传一节课的长度（45 分钟），课程节数传 0
 * ——允许单节（第 2 节 = 2–2），所以开始滚过结束时结束跟到同一节，而不是被硬推一格。
 *
 * 顶到上界时没有下一格可让，边界上允许相等（第 12 节、23:59），和以前一致。
 */
internal fun elasticRange(
    startBase: Int,
    endBase: Int,
    minGap: Int,
    lo: Int,
    hi: Int,
    changedStart: Boolean,
): Pair<Int, Int> {
    val s0 = startBase.coerceIn(lo, hi)
    val e0 = endBase.coerceIn(lo, hi)
    return if (changedStart) {
        s0 to maxOf(e0, minOf(s0 + minGap, hi))
    } else {
        minOf(s0, maxOf(e0 - minGap, lo)) to e0
    }
}

/**
 * 起止两列滚轮的联动状态（课程节数、时段起止共用）。
 *
 * 每一侧记住的是**用户自己定下的值**，屏幕上显示的 [start] / [end] 是「两侧各记的值 +
 * 让路规则」当场算出来的。于是「顶开」只是一次临时位移：
 *
 * ```
 * 结束 5，开始滚到 7   → 结束显示 8（minGap = 1 的场合；节数传 0 时显示 7。记住的仍是 5）
 * 发现滚错，开始回 3   → 结束自己回到 5
 * ```
 *
 * 以前不是这样：一被顶开就把 5 覆盖成 8，滚过头再滚回来，结束节就永远停在 8 了。
 * 来回滚几次，谁也没选过的位移一层层叠上去，最后漂到第 12 节（2026-12-10 反馈）。
 *
 * 还有一个细节：[WheelColumn] 在联动动画结束时会把自己停下的位置报回来。那种回声必须
 * 丢掉，否则「顶开一次」就被当成用户的选择写进基线，等于又回到老行为。判据是
 * 「报上来的值 == 当前显示值」——用户真滚到的位置一定和显示值不同（相同就是没动）。
 */
@Stable
class WheelRangeState(
    start: Int,
    end: Int,
    private val minGap: Int,
    private val lo: Int,
    private val hi: Int,
) {
    private var startBase by mutableIntStateOf(start.coerceIn(lo, hi))
    private var endBase by mutableIntStateOf(end.coerceIn(lo, hi))
    // 最后被用户动的是哪一侧：两边都顶住时，由它决定谁让路。
    private var changedStart by mutableStateOf(true)

    private val resolved: Pair<Int, Int>
        get() = elasticRange(startBase, endBase, minGap, lo, hi, changedStart)

    /** 开始节 / 开始时刻当前该显示的值。 */
    val start: Int get() = resolved.first

    /** 结束节 / 结束时刻当前该显示的值。 */
    val end: Int get() = resolved.second

    /** 开始那一列报值：滚轮回调、以及联动动画停稳后的回声都从这里进来。 */
    fun onStartPicked(value: Int) {
        if (value == start) return
        startBase = value
        changedStart = true
    }

    /** 结束那一列报值。 */
    fun onEndPicked(value: Int) {
        if (value == end) return
        endBase = value
        changedStart = false
    }
}

/**
 * 记住一份 [WheelRangeState]。面板是一次性的，所以只在第一次组合时取初始值；
 * 之后用户滚到哪就是哪。
 */
@Composable
fun rememberWheelRangeState(
    start: Int,
    end: Int,
    minGap: Int,
    lo: Int,
    hi: Int,
): WheelRangeState = remember(lo, hi, minGap) {
    WheelRangeState(start = start, end = end, minGap = minGap, lo = lo, hi = hi)
}
