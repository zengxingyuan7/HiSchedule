package com.hischedule.app

import com.hischedule.app.ui.components.elasticRange
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 起止滚轮的让路规则：正在滚的一侧说了算，另一侧让开；让开只是临时位移，
 * 滚回来就跟着回来（2026-12-10 反馈：滚过头再滚回来，另一侧会一路往上叠）。
 */
class TimeWheelLinkageTest {

    // 课程节数：1..12，结束至少比开始晚一节。
    private fun periods(startBase: Int, endBase: Int, changedStart: Boolean) =
        elasticRange(startBase, endBase, minGap = 1, lo = 1, hi = 12, changedStart = changedStart)

    // 一天内的分钟数：0..1439，结束至少比开始晚一个上课时长（45 分钟）。
    private fun times(startBase: Int, endBase: Int, changedStart: Boolean) =
        elasticRange(startBase, endBase, minGap = 45, lo = 0, hi = 1439, changedStart = changedStart)

    @Test
    fun `start period beyond end pushes end forward`() {
        // 开始滚到 6、结束还停在 2 → 结束到 7
        assertEquals(6 to 7, periods(6, 2, changedStart = true))
        // 滚到跟结束同一节也要让开
        assertEquals(2 to 3, periods(2, 2, changedStart = true))
        // 已经合法就不动
        assertEquals(3 to 5, periods(3, 5, changedStart = true))
    }

    @Test
    fun `end period before start pushes start back`() {
        assertEquals(5 to 6, periods(8, 6, changedStart = false))
        assertEquals(1 to 2, periods(3, 2, changedStart = false))
    }

    @Test
    fun `pushed side comes back when the dragging side retreats`() {
        // 结束定在 5，开始被滚到 7 → 结束临时到 8
        assertEquals(7 to 8, periods(7, 5, changedStart = true))
        // 但在顶开前后，两边各自记住的值不变：开始退回 3，结束就回到 5（不是停在 8）
        assertEquals(3 to 5, periods(3, 5, changedStart = true))
        // 反过来同理：开始定在 3，结束被滚到 1 → 开始临时退到 1；结束回到 5，开始回 3
        assertEquals(1 to 1, periods(3, 1, changedStart = false))
        assertEquals(3 to 5, periods(3, 5, changedStart = false))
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
    fun `late night range never wraps past midnight`() {
        // 23:54(1434) 起，加 45 分钟会越过零点；收敛到当天 23:59，不绕回次日
        assertEquals(1434 to 1439, times(1434, 100, changedStart = true))
    }
}
