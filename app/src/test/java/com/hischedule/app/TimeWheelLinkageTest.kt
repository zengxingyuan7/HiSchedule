package com.hischedule.app

import com.hischedule.app.ui.course.normalizePeriodRange
import com.hischedule.app.ui.settings.normalizeTimeRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** 起止滚轮的联动规则：正在滚的一侧为准，另一侧自动让开。 */
class TimeWheelLinkageTest {

    @Test
    fun `start period beyond end pushes end forward`() {
        // 开始滚到 6、结束还停在 2 → 结束自动到 7
        assertEquals(6 to 7, normalizePeriodRange(6, 2, 12, changedStart = true))
        // 滚到跟结束同一节也要让开
        assertEquals(2 to 3, normalizePeriodRange(2, 2, 12, changedStart = true))
        // 已经合法就不动
        assertEquals(3 to 5, normalizePeriodRange(3, 5, 12, changedStart = true))
    }

    @Test
    fun `end period before start pushes start back`() {
        assertEquals(5 to 6, normalizePeriodRange(8, 6, 12, changedStart = false))
        assertEquals(1 to 2, normalizePeriodRange(3, 2, 12, changedStart = false))
    }

    @Test
    fun `start time beyond end pushes end by class length`() {
        // 10:30(630) 起，结束还停在 08:55(535) → 自动到 11:15(675)
        assertEquals(630 to 675, normalizeTimeRange(630, 535, 45, changedStart = true))
    }

    @Test
    fun `end time before start pushes start back by class length`() {
        assertEquals(490 to 535, normalizeTimeRange(600, 535, 45, changedStart = false))
    }

    @Test
    fun `late night range never wraps past midnight`() {
        // 23:54 起，加 45 分钟会越过零点；收敛到当天 23:59，不绕回次日
        assertEquals(1434 to 1439, normalizeTimeRange(1434, 100, 45, changedStart = true))
    }
}
