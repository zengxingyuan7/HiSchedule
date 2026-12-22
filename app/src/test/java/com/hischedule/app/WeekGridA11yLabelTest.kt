package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.ui.week.describeGridBlock
import com.hischedule.app.ui.week.gridSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** C1：周课表逐课读屏文案与根摘要（纯函数，不依赖 Compose / 读屏服务）。 */
class WeekGridA11yLabelTest {

    private val periodTimes = listOf(
        PeriodTime(1, LocalTime.of(8, 10), LocalTime.of(8, 55)),
        PeriodTime(2, LocalTime.of(9, 0), LocalTime.of(9, 45)),
        PeriodTime(3, LocalTime.of(10, 15), LocalTime.of(11, 0)),
        PeriodTime(4, LocalTime.of(11, 5), LocalTime.of(11, 50)),
    )

    private fun course(
        name: String = "计算机网络实验",
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        location: String = "明德楼A1201",
        teacher: String = "郑苑丹",
    ) = Course(
        semesterId = "2026-1",
        name = name,
        teacher = teacher,
        location = location,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
    )

    @Test
    fun `full block reads name day periods clock location teacher`() {
        assertEquals(
            "计算机网络实验，周一第1至2节，08:10至09:45，明德楼A1201，教师郑苑丹",
            describeGridBlock(course(), day = 1, periodTimes = periodTimes, dimmed = false, stackCount = 1),
        )
    }

    @Test
    fun `single period uses singular wording`() {
        assertEquals(
            "编译原理，周日第3节，10:15至11:00，明德楼A1201，教师郑苑丹",
            describeGridBlock(
                course(name = "编译原理", day = 7, start = 3, end = 3),
                day = 7,
                periodTimes = periodTimes,
                dimmed = false,
                stackCount = 1,
            ),
        )
    }

    @Test
    fun `missing location and teacher are omitted not read as blanks`() {
        assertEquals(
            "软件构造，周二第1至2节，08:10至09:45",
            describeGridBlock(
                course(name = "软件构造", day = 2, location = "", teacher = ""),
                day = 2,
                periodTimes = periodTimes,
                dimmed = false,
                stackCount = 1,
            ),
        )
        assertFalse(
            describeGridBlock(course(location = "  ", teacher = ""), 1, periodTimes, false, 1).contains("教师"),
        )
    }

    @Test
    fun `missing period times drops the clock segment`() {
        assertEquals(
            "计算机网络实验，周一第1至2节，明德楼A1201，教师郑苑丹",
            describeGridBlock(course(), day = 1, periodTimes = emptyList(), dimmed = false, stackCount = 1),
        )
        // 只有起点或只有终点也不读半截钟点。
        assertEquals(
            "计算机网络实验，周一第1至2节，明德楼A1201，教师郑苑丹",
            describeGridBlock(
                course(),
                day = 1,
                periodTimes = listOf(PeriodTime(1, LocalTime.of(8, 10), LocalTime.of(8, 55))),
                dimmed = false,
                stackCount = 1,
            ),
        )
    }

    @Test
    fun `dimmed block says non current week right after name`() {
        assertEquals(
            "编译原理，非本周，周二第3至4节，10:15至11:50，明德楼A1201，教师郑苑丹",
            describeGridBlock(
                course(name = "编译原理", day = 2, start = 3, end = 4),
                day = 2,
                periodTimes = periodTimes,
                dimmed = true,
                stackCount = 1,
            ),
        )
    }

    @Test
    fun `stacked block announces how many other courses share the slot`() {
        val label = describeGridBlock(
            course(name = "软件构造与体系结构", day = 3, start = 1, end = 2),
            day = 3,
            periodTimes = periodTimes,
            dimmed = false,
            stackCount = 3,
        )
        assertEquals(
            "软件构造与体系结构，周三第1至2节，08:10至09:45，明德楼A1201，教师郑苑丹，同格还有 2 门课",
            label,
        )
    }

    @Test
    fun `root summary counts blocks and falls back to empty wording`() {
        assertEquals("第3周课表，共8门课", gridSummary(week = 3, blockCount = 8, emptyLabel = "本周没有课"))
        assertEquals("本周没有课", gridSummary(week = 3, blockCount = 0, emptyLabel = "本周没有课"))
        assertEquals("这一周没有课", gridSummary(week = 3, blockCount = 0, emptyLabel = "这一周没有课"))
        assertTrue(gridSummary(week = 14, blockCount = 1, emptyLabel = "本周没有课").startsWith("第14周"))
    }
}
