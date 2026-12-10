package com.hischedule.app

import com.hischedule.app.ui.components.WheelRangeState
import com.hischedule.app.ui.components.elasticRange
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 起止滚轮的让路规则（2026-12-10 两轮反馈）：正在滚的一侧说了算，另一侧让开；让开只是
 * 临时位移，滚回来就跟着回来。第一轮的问题是「滚过头再滚回来，另一侧一路往上叠」；
 * 第二轮是「为了能选单节把间隔放开到 0，结果开始列往右滚时结束列贴着它走，永远只能是一节」。
 *
 * 所以两侧间隔分开：开始列推着结束列走一格（不粘连），结束列可以收到和开始同一格（单节）。
 */
class TimeWheelLinkageTest {

    // 课程节数：开始滚过结束时结束让开一格；结束可以收到和开始同一节（单节）。
    private fun periods(startBase: Int, endBase: Int, changedStart: Boolean?) =
        elasticRange(
            startBase = startBase,
            endBase = endBase,
            gapForStart = 1,
            gapForEnd = 0,
            lo = 1,
            hi = 12,
            changedStart = changedStart,
        )

    // 一天内的分钟数：两端各让一节课（45 分钟），课堂不会短于一节课。
    private fun times(startBase: Int, endBase: Int, changedStart: Boolean?) =
        elasticRange(
            startBase = startBase,
            endBase = endBase,
            gapForStart = 45,
            gapForEnd = 45,
            lo = 0,
            hi = 1439,
            changedStart = changedStart,
        )

    private fun periodsState(start: Int, end: Int) =
        WheelRangeState(start, end, gapForStart = 1, gapForEnd = 0, lo = 1, hi = 12)

    @Test
    fun `start period past end pushes end by one, never sticks to it`() {
        // 结束定在 2，开始滚到 6 → 结束到 7（不是跟着变成 6）
        assertEquals(6 to 7, periods(6, 2, changedStart = true))
        // 滚到跟结束同一节也要让开一格
        assertEquals(2 to 3, periods(2, 2, changedStart = true))
        // 已经合法就不动
        assertEquals(3 to 5, periods(3, 5, changedStart = true))
    }

    @Test
    fun `end period can be pulled onto start to make a single period`() {
        // 结束滚到和开始同一节：只上第 3 节
        assertEquals(3 to 3, periods(3, 3, changedStart = false))
        // 再往前，开始跟着一起走（整块往左挪）
        assertEquals(2 to 2, periods(3, 2, changedStart = false))
    }

    @Test
    fun `an existing single period is not stretched on open`() {
        // 打开一门只上一节的课：还没人动，进去仍是 2–2，不会被撑成 2–3
        assertEquals(2 to 2, periods(2, 2, changedStart = null))
        // 倒置的旧数据（5–2）也在这一趟归一，滚轮一进来就是合法的一对
        assertEquals(2 to 2, periods(5, 2, changedStart = null))
    }

    @Test
    fun `collapsing to a single period and expanding again`() {
        val range = periodsState(start = 3, end = 5)
        range.onEndPicked(3)
        assertEquals(3, range.start)
        assertEquals(3, range.end)
        // 再从单节往外拉：开始不动，结束往后走
        range.onEndPicked(6)
        assertEquals(3, range.start)
        assertEquals(6, range.end)
    }

    @Test
    fun `dragging start of a single period pushes end instead of gluing`() {
        val range = periodsState(start = 3, end = 3)
        range.onStartPicked(4)
        // 结束没有跟着变成 4，而是让到 5——否则两列会一直贴在一起，永远只能一节
        assertEquals(4, range.start)
        assertEquals(5, range.end)
    }

    @Test
    fun `a pushed end comes back when start retreats`() {
        val range = periodsState(start = 3, end = 5)
        range.onStartPicked(7)
        // 结束临时让到 8，但记住的仍是 5
        assertEquals(7, range.start)
        assertEquals(8, range.end)
        // 滚回来，结束跟着回到 5，不会停在 8
        range.onStartPicked(3)
        assertEquals(3, range.start)
        assertEquals(5, range.end)
    }

    @Test
    fun `range never drifts past the last period`() {
        // 12 节顶到上界：没有更晚的节可让，允许相等，且不会算出 13
        assertEquals(12 to 12, periods(12, 5, changedStart = true))
    }

    @Test
    fun `start time beyond end pushes end by class length`() {
        // 10:30(630) 起，结束还停在 08:55(535) → 到 11:15(675)
        assertEquals(630 to 675, times(630, 535, changedStart = true))
    }

    @Test
    fun `end time before start pushes start back by class length`() {
        assertEquals(490 to 535, times(600, 535, changedStart = false))
    }

    @Test
    fun `class can never collapse to zero minutes`() {
        // 结束滚到跟开始同一刻：开始被推回一节课之前，不产生 0 分钟的课
        assertEquals(555 to 600, times(600, 600, changedStart = false))
    }

    @Test
    fun `late night range never wraps past midnight`() {
        // 23:54(1434) 起，加 45 分钟会越过零点；收敛到当天 23:59，不绕回次日
        assertEquals(1434 to 1439, times(1434, 100, changedStart = true))
    }
}
