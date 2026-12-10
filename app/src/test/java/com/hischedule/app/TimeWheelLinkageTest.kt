package com.hischedule.app

import com.hischedule.app.ui.components.elasticRange
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 起止滚轮的让路规则：正在滚的一侧说了算，另一侧让开；让开只是临时位移，
 * 滚回来就跟着回来（2026-12-10 反馈：滚过头再滚回来，另一侧会一路往上叠）。
 *
 * 节数允许单节（minGap = 0），所以「让开一格」只用时段（minGap = 45）来验。
 */
class TimeWheelLinkageTest {

    // 课程节数：1..12，允许单节——结束可以和开始是同一节。
    private fun periods(startBase: Int, endBase: Int, changedStart: Boolean) =
        elasticRange(startBase, endBase, minGap = 0, lo = 1, hi = 12, changedStart = changedStart)

    // 一天内的分钟数：0..1439，结束至少比开始晚一个上课时长（45 分钟）。
    private fun times(startBase: Int, endBase: Int, changedStart: Boolean) =
        elasticRange(startBase, endBase, minGap = 45, lo = 0, hi = 1439, changedStart = changedStart)

    @Test
    fun `single period is a legal range`() {
        // 只上第 2 节 / 只上第 3 节
        assertEquals(2 to 2, periods(2, 2, changedStart = true))
        assertEquals(3 to 3, periods(3, 3, changedStart = false))
    }

    @Test
    fun `start period past end collapses to that one period`() {
        // 结束定在 2，开始滚到 6 → 结束跟到 6（不再硬推成 7）
        assertEquals(6 to 6, periods(6, 2, changedStart = true))
        // 已经合法就不动
        assertEquals(3 to 5, periods(3, 5, changedStart = true))
    }

    @Test
    fun `end period before start pulls start down to it`() {
        assertEquals(6 to 6, periods(8, 6, changedStart = false))
        // 结束滚到 2、开始还停在 3 → 开始退到 2
        assertEquals(2 to 2, periods(3, 2, changedStart = false))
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
    fun `pushed end comes back when start retreats`() {
        // 结束定在 08:00(480)，开始滚到 10:00(600) → 结束临时到 10:45(645)
        assertEquals(600 to 645, times(600, 480, changedStart = true))
        // 发现滚错，开始退回 07:00(420)——在结束之前 → 结束回到 08:00，不会停在 10:45
        assertEquals(420 to 480, times(420, 480, changedStart = true))
    }

    @Test
    fun `late night range never wraps past midnight`() {
        // 23:54(1434) 起，加 45 分钟会越过零点；收敛到当天 23:59，不绕回次日
        assertEquals(1434 to 1439, times(1434, 100, changedStart = true))
    }
}
